package com.sport.service.bot.commands.admin;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.bot.commands.UtilMethods;
import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.dto.MessageDto;
import com.sport.service.repositories.PlaceRepository;
import com.sport.service.repositories.SubscriberRepository;
import com.sport.service.services.NotificationCreatorService;
import com.sport.service.services.NotificationSenderService;
import com.sport.service.services.SubscriberService;
import com.sport.service.store.commands.CommandStateStore;
import com.sport.service.store.commands.sessions.MessageSession;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.telegram.telegrambots.meta.api.objects.Chat;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.PhotoSize;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.bots.AbsSender;

import java.util.List;

class SendMessageToAllUsersCommandTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void loadsOnlyRecipientIdsWhenBroadcastIsReady(boolean withPhoto) {
        SubscriberRepository repository = mock(SubscriberRepository.class);
        TelegramMessageSender sender = mock(TelegramMessageSender.class);
        NotificationSenderService notifications = mock(NotificationSenderService.class);
        SubscriberService subscribers =
                new SubscriberService(
                        repository, sender, notifications, mock(NotificationCreatorService.class),
                        mock(PlaceRepository.class));
        CommandStateStore state = mock(CommandStateStore.class);
        MessageSession sessions = mock(MessageSession.class);
        AbsSender telegram = mock(AbsSender.class);
        SendMessageToAllUsersCommand command =
                new SendMessageToAllUsersCommand(
                        state, sessions, subscribers, notifications, sender);
        MessageDto dto = new MessageDto();
        dto.setStep(1);
        when(sessions.getIfExists(10L)).thenReturn(dto);
        when(state.getCurrentCommand(10L)).thenReturn(CommandsConstants.SEND_MESSAGE_TO_ALL_USERS);
        List<Long> recipientIds = List.of(10L, 5_000_000_000L);
        when(repository.findAllIds()).thenReturn(recipientIds);

        Message message = new Message();
        Chat chat = new Chat();
        chat.setId(10L);
        message.setChat(chat);
        User user = new User();
        user.setId(10L);
        message.setFrom(user);
        message.setText("Новое сообщение");
        command.processTextInput(telegram, message);
        verifyNoInteractions(repository, notifications);

        byte[] photo = withPhoto ? new byte[] {1, 2, 3} : null;
        if (withPhoto) {
            message.setPhoto(List.of(new PhotoSize()));
            try (var download = mockStatic(UtilMethods.class)) {
                download.when(() -> UtilMethods.downloadPhoto(telegram, message.getPhoto(), null))
                        .thenReturn(photo);
                command.processPhotoInput(telegram, message);
            }
        } else {
            message.setText(CommandsConstants.NO_PHOTO);
            command.processTextInput(telegram, message);
        }

        verify(repository).findAllIds();
        verifyNoMoreInteractions(repository);
        verify(notifications)
                .sendAdminToSubscriberNotification("Новое сообщение", photo, recipientIds);
        verify(sessions).clear(10L);
        verify(state).clearCurrentCommand(10L);
    }
}
