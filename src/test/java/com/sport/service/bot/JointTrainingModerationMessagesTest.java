package com.sport.service.bot;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sport.service.dto.JointTrainingRejectingDto;
import com.sport.service.services.CatalogSubmissionService;
import com.sport.service.services.JointTrainingService;
import com.sport.service.services.NotificationCreatorService;
import com.sport.service.store.commands.CommandStateStore;
import com.sport.service.store.commands.sessions.JointTrainingRejectingSession;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;

import java.util.List;

class JointTrainingModerationMessagesTest {
    @Test
    void sendsTemplatePromptAndConfirmationToModerator() {
        var trainingService = mock(JointTrainingService.class);
        var sessions = mock(JointTrainingRejectingSession.class);
        var sender = mock(TelegramMessageSender.class);
        var creator = mock(NotificationCreatorService.class);
        var bot =
                new SportGuideBot(
                        "test",
                        "test",
                        List.of(),
                        mock(CommandStateStore.class),
                        trainingService,
                        sessions,
                        sender,
                        creator, mock(CatalogSubmissionService.class));
        ReflectionTestUtils.setField(bot, "secondAdminId", "20");
        when(creator.createJointTrainingRejectionPrompt(42L)).thenReturn("Введите причину");
        User moderator = new User();
        moderator.setId(20L);
        moderator.setIsBot(false);
        CallbackQuery callback = new CallbackQuery();
        callback.setFrom(moderator);
        callback.setMessage(new Message());
        callback.setData("REJECT_JT:42");
        Update update = new Update();
        update.setCallbackQuery(callback);
        bot.processNonCommandUpdate(update);
        verify(sessions).start(20L, 42L);
        verify(sender).sendMessageWithoutPhoto(20L, "Введите причину");

        when(sessions.isWaiting(20L)).thenReturn(true);
        when(sessions.get(20L)).thenReturn(new JointTrainingRejectingDto(20L, 42L, 0L));
        when(creator.createJointTrainingRejectionConfirmation(42L, "Уточните место"))
                .thenReturn("Подтверждение отказа");
        Message reply = new Message();
        reply.setFrom(moderator);
        reply.setText("Уточните место");
        Update replyUpdate = new Update();
        replyUpdate.setMessage(reply);
        bot.processNonCommandUpdate(replyUpdate);
        verify(trainingService).rejectJointTraining(42L, "Уточните место");
        verify(sender).sendMessageWithoutPhoto(20L, "Подтверждение отказа");
        verify(sessions).clear(20L);
    }
}
