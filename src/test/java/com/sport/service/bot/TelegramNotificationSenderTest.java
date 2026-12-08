package com.sport.service.bot;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationContext;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.ResponseParameters;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.exceptions.TelegramApiRequestException;

class TelegramNotificationSenderTest {
    private final ApplicationContext context = mock(ApplicationContext.class);
    private final SportGuideBot bot = mock(SportGuideBot.class);
    private final TelegramMessageSender sender = new TelegramMessageSender(context);

    @BeforeEach
    void setup() {
        when(context.getBean(SportGuideBot.class)).thenReturn(bot);
    }

    @Test
    void successfulTextReturnsSent() throws Exception {
        when(bot.execute(any(SendMessage.class)))
                .thenAnswer(
                        call -> {
                            SendMessage request = call.getArgument(0);
                            assertEquals("10", request.getChatId());
                            assertEquals("HTML", request.getParseMode());
                            assertEquals("<b>Сообщение</b>", request.getText());
                            return null;
                        });
        assertEquals(
                NotificationSendResult.Status.SENT,
                sender.sendNotification(10L, "<b>Сообщение</b>", null).status());
        verify(bot).execute(any(SendMessage.class));
    }

    @Test
    void photoStreamRemainsAvailableDuringRequest() throws Exception {
        byte[] photo = {1, 2, 3};
        when(bot.execute(any(SendPhoto.class)))
                .thenAnswer(
                        call -> {
                            SendPhoto request = call.getArgument(0);
                            assertArrayEquals(
                                    photo, request.getPhoto().getNewMediaStream().readAllBytes());
                            assertEquals("10", request.getChatId());
                            assertEquals("HTML", request.getParseMode());
                            assertEquals("Подпись", request.getCaption());
                            return null;
                        });
        assertEquals(
                NotificationSendResult.Status.SENT,
                sender.sendNotification(10L, "Подпись", photo).status());
        verify(bot).execute(any(SendPhoto.class));
    }

    @Test
    void rateLimitUsesTelegramRetryAfterForTextAndPhotos() throws Exception {
        TelegramApiRequestException exception = requestError(429);
        ResponseParameters parameters = new ResponseParameters();
        parameters.setRetryAfter(120);
        when(exception.getParameters()).thenReturn(parameters);
        when(bot.execute(any(SendMessage.class))).thenThrow(exception);
        when(bot.execute(any(SendPhoto.class))).thenThrow(exception);
        assertEquals(
                NotificationSendResult.rateLimited(120),
                sender.sendNotification(10L, "Текст", null));
        assertEquals(
                NotificationSendResult.rateLimited(120),
                sender.sendNotification(10L, "Фото", new byte[] {1}));
    }

    @Test
    void rateLimitWithoutParametersUsesFallbackDelay() throws Exception {
        TelegramApiRequestException exception = requestError(429);
        when(bot.execute(any(SendMessage.class))).thenThrow(exception);
        assertEquals(
                NotificationSendResult.rateLimited(60),
                sender.sendNotification(10L, "Текст", null));
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 403, 404})
    void permanentErrorsAreReportedWithoutClaimingDelivery(int code) throws Exception {
        TelegramApiRequestException exception = requestError(code);
        when(bot.execute(any(SendMessage.class))).thenThrow(exception);
        assertEquals(
                NotificationSendResult.Status.PERMANENT_FAILURE,
                sender.sendNotification(10L, "Текст", null).status());
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 500, 502, 503})
    void serverAndConfigurationFailuresCanBeRetried(int code) throws Exception {
        TelegramApiRequestException exception = requestError(code);
        when(bot.execute(any(SendMessage.class))).thenThrow(exception);
        assertEquals(NotificationSendResult.retry(), sender.sendNotification(10L, "Текст", null));
    }

    @Test
    void transportFailureReturnsRetryButDialogSendingKeepsExistingBehavior() throws Exception {
        when(bot.execute(any(SendMessage.class)))
                .thenThrow(new TelegramApiException("Network unavailable"));
        assertEquals(NotificationSendResult.retry(), sender.sendNotification(10L, "Текст", null));
        assertDoesNotThrow(() -> sender.sendMessageWithoutPhoto(10L, "Текст"));
    }

    private TelegramApiRequestException requestError(int code) {
        TelegramApiRequestException exception = mock(TelegramApiRequestException.class);
        when(exception.getErrorCode()).thenReturn(code);
        return exception;
    }
}
