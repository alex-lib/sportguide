package com.sport.service.bot.commands.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.bot.commands.menu.AdminMenu;
import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.bot.constants.MenuConstants;
import com.sport.service.dto.EventDto;
import com.sport.service.exceptions.IncompleteEventTextException;
import com.sport.service.mappers.ButtonToCommandMapper;
import com.sport.service.services.EventService;
import com.sport.service.services.NotificationCreatorService;
import com.sport.service.services.SubscriberService;
import com.sport.service.services.ai.EventFromTextService;
import com.sport.service.store.commands.CommandStateStore;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Chat;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;

import java.util.List;
import java.util.Map;

class CreateEventFromTextCommandTest {
    private static final String TEXT = "Событие с 8 по 10 декабря, парк Танаис, 11:00";
    private final CommandStateStore state = mock(CommandStateStore.class);
    private final TelegramMessageSender sender = mock(TelegramMessageSender.class);
    private final SubscriberService subscribers = mock(SubscriberService.class);
    private final EventFromTextService extraction = mock(EventFromTextService.class);
    private final EventService events = mock(EventService.class);
    private final NotificationCreatorService notifications = mock(NotificationCreatorService.class);
    private final CreateEventFromTextCommand command =
            new CreateEventFromTextCommand(
                    state, sender, subscribers, extraction, events, notifications);

    @BeforeEach
    void setUp() {
        when(subscribers.checkIfAdmin(10L)).thenReturn(true);
        when(state.getCurrentCommand(10L)).thenReturn(CommandsConstants.CREATE_EVENT_FROM_TEXT);
    }

    @Test
    void adminMenuButtonStartsCommand() {
        var answer = new SendMessage();
        new AdminMenu(answer).getAdminMenu();
        assertThat(
                        ((ReplyKeyboardMarkup) answer.getReplyMarkup())
                                .getKeyboard().stream()
                                        .flatMap(List::stream)
                                        .map(button -> button.getText()))
                .contains(MenuConstants.CREATE_EVENT_FROM_TEXT);
        assertThat(ButtonToCommandMapper.mapButtonToCommand(MenuConstants.CREATE_EVENT_FROM_TEXT))
                .isEqualTo("/" + CommandsConstants.CREATE_EVENT_FROM_TEXT);
        command.processMessage(null, message(TEXT), new String[0]);
        verify(state).setCurrentCommand(10L, CommandsConstants.CREATE_EVENT_FROM_TEXT, 600);
        verify(sender).sendMessageWithoutPhoto(10L, CommandsConstants.EVENT_FROM_TEXT_START);
    }

    @Test
    void validTextSavesEntireBatchAndReportsCounts() {
        var drafts = List.of(new EventDto(), new EventDto(), new EventDto());
        when(extraction.extract(TEXT)).thenReturn(drafts);
        when(events.createEventsFromText(drafts)).thenReturn(2);
        when(notifications.createEventsFromTextResult(2, 1)).thenReturn("Создано 2, пропущено 1");
        command.processTextInput(null, message(TEXT));
        var order = inOrder(extraction, events, state, sender);
        order.verify(sender)
                .sendMessageWithoutPhoto(10L, CommandsConstants.EVENT_FROM_TEXT_PROCESSING);
        order.verify(extraction).extract(TEXT);
        order.verify(events).createEventsFromText(drafts);
        order.verify(state).clearCurrentCommand(10L);
        order.verify(sender).sendMessageWithoutPhoto(10L, "Создано 2, пропущено 1");
    }

    @Test
    void textWithoutDateNeverCallsAiOrSaves() {
        command.processTextInput(
                null, message("Чертовицы: 10:30-16:00, пн 18:00-22:00, 2000 рублей"));
        verify(sender)
                .sendMessageWithoutPhoto(10L, CommandsConstants.EVENT_FROM_TEXT_DATE_REQUIRED);
        verifyNoInteractions(extraction, events);
    }

    @Test
    void invalidAiDataDoesNotSave() {
        when(extraction.extract(TEXT)).thenThrow(new IllegalArgumentException("Missing address"));
        command.processTextInput(null, message(TEXT));
        verifyNoInteractions(events);
        verify(sender).sendMessageWithoutPhoto(10L, CommandsConstants.EVENT_FROM_TEXT_INVALID);
    }

    @Test
    void missingFieldsAreReportedAndSessionStaysOpenWithoutSaving() {
        var missing = Map.of(1, List.of("address", "district"));
        when(extraction.extract(TEXT)).thenThrow(new IncompleteEventTextException(missing));
        when(notifications.createEventsFromTextMissingFields(missing))
                .thenReturn("Не хватает: адрес, район");
        command.processTextInput(null, message(TEXT));
        verify(sender).sendMessageWithoutPhoto(10L, "Не хватает: адрес, район");
        verifyNoInteractions(events);
        verify(state, never()).clearCurrentCommand(10L);
    }

    @Test
    void providerFailureDoesNotSave() {
        when(extraction.extract(TEXT)).thenThrow(new IllegalStateException("Unavailable"));
        command.processTextInput(null, message(TEXT));
        verifyNoInteractions(events);
        verify(sender).sendMessageWithoutPhoto(10L, CommandsConstants.EVENT_FROM_TEXT_FAILED);
    }

    @Test
    void cancelClearsSessionWithoutCallingAi() {
        command.processTextInput(null, message(CommandsConstants.CANCEL_COMMAND));
        verify(state).clearCurrentCommand(10L);
        verifyNoInteractions(extraction, events);
    }

    @Test
    void commandSwitchDuringGenerationPreventsSaving() {
        when(extraction.extract(TEXT))
                .thenAnswer(
                        call -> {
                            when(state.getCurrentCommand(10L)).thenReturn(CommandsConstants.MENU);
                            return List.of(new EventDto());
                        });
        command.processTextInput(null, message(TEXT));
        verifyNoInteractions(events);
    }

    @Test
    void nonAdminCannotStartOrContinueEvenWithoutAop() {
        when(subscribers.checkIfAdmin(10L)).thenReturn(false);
        command.processMessage(null, message(TEXT), new String[0]);
        command.processTextInput(null, message(TEXT));
        verifyNoInteractions(extraction, events, state);
    }

    @Test
    void staleSessionAndGroupChatCannotCreateEvents() {
        when(state.getCurrentCommand(10L)).thenReturn(null);
        command.processTextInput(null, message(TEXT));
        Message group = message(TEXT);
        group.getChat().setId(-100L);
        command.processMessage(null, group, new String[0]);
        verifyNoInteractions(extraction, events);
    }

    private Message message(String text) {
        var message = new Message();
        var user = new User();
        user.setId(10L);
        message.setFrom(user);
        var chat = new Chat();
        chat.setId(10L);
        message.setChat(chat);
        message.setText(text);
        return message;
    }
}
