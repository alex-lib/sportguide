package com.sport.service.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.services.CatalogSubmissionService;
import com.sport.service.services.JointTrainingService;
import com.sport.service.services.NotificationCreatorService;
import com.sport.service.store.commands.CommandStateStore;
import com.sport.service.store.commands.sessions.JointTrainingRejectingSession;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Chat;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.List;

class CatalogReviewTest {
    @Test
    void fullReviewRepliesToPhotoAndDeliveryFailureIsPropagated() throws Exception {
        var context = mock(ApplicationContext.class);
        var bot = mock(SportGuideBot.class);
        when(context.getBean(SportGuideBot.class)).thenReturn(bot);
        var sender = new TelegramMessageSender(context);
        var photo = new Message();
        photo.setMessageId(88);
        when(bot.execute(any(SendPhoto.class))).thenReturn(photo);
        String full = "т".repeat(1500);
        sender.sendCatalogReview(20L, 3L, full, new byte[]{1, 2});
        var request = ArgumentCaptor.forClass(SendMessage.class);
        verify(bot).execute(request.capture());
        assertEquals(88, request.getValue().getReplyToMessageId());
        assertEquals(full, request.getValue().getText());
        var buttons = ((InlineKeyboardMarkup) request.getValue().getReplyMarkup()).getKeyboard().getFirst();
        assertEquals("CATALOG_OK:3", buttons.getFirst().getCallbackData());
        assertEquals("CATALOG_NO:3", buttons.getLast().getCallbackData());
        when(bot.execute(any(SendMessage.class))).thenThrow(new TelegramApiException("offline"));
        assertThrows(ResponseStatusException.class, () -> sender.sendCatalogReview(20L, 4L, "Событие", null));
    }

    @Test
    void onlyModeratorInOwnChatCanApproveAndRejectByReply() throws Exception {
        var sender = mock(TelegramMessageSender.class);
        var submissions = mock(CatalogSubmissionService.class);
        var bot = spy(new SportGuideBot("token", "test_bot", List.of(), mock(CommandStateStore.class),
                mock(JointTrainingService.class), mock(JointTrainingRejectingSession.class), sender,
                mock(NotificationCreatorService.class), submissions));
        ReflectionTestUtils.setField(bot, "secondAdminId", "20");
        doReturn(true).when(bot).execute(any(AnswerCallbackQuery.class));
        User moderator = new User(20L, "Admin", false);
        var message = new Message();
        message.setChat(new Chat(20L, "private"));
        var callback = new CallbackQuery();
        callback.setId("callback");
        callback.setFrom(new User(30L, "User", false));
        callback.setMessage(message);
        callback.setData("CATALOG_OK:7");
        var update = new Update();
        update.setCallbackQuery(callback);
        bot.processNonCommandUpdate(update);
        verifyNoInteractions(sender, submissions);
        callback.setFrom(moderator);
        bot.processNonCommandUpdate(update);
        verify(submissions).decide(20L, 7L, null);
        callback.setData("CATALOG_NO:8");
        bot.processNonCommandUpdate(update);
        verify(sender).sendMessageWithoutPhoto(any(SendMessage.class));
        var prompt = new Message();
        var botUser = new User(1L, "SportGuide", true);
        botUser.setUserName("test_bot");
        prompt.setFrom(botUser);
        prompt.setText(CommandsConstants.REJECTION_PROMPT + "8");
        var reply = new Message();
        reply.setChat(new Chat(20L, "private"));
        reply.setFrom(moderator);
        reply.setReplyToMessage(prompt);
        reply.setText("Уточните место");
        var response = new Update();
        response.setMessage(reply);
        bot.processNonCommandUpdate(response);
        verify(submissions).decide(20L, 8L, "Уточните место");
    }
}
