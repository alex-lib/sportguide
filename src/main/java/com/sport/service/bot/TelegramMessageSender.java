package com.sport.service.bot;

import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.services.CatalogSubmissionService.Decision;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.webapp.WebAppInfo;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.exceptions.TelegramApiRequestException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class TelegramMessageSender {
    private final ApplicationContext context;

    @Value("${webapp.url}")
    private String webappUrl;

    private SportGuideBot getBot() {
        return context.getBean(SportGuideBot.class);
    }

    public NotificationSendResult sendNotification(Long userId, String message, byte[] photo) {
        try {
            if (photo == null) {
                getBot().execute(
                                SendMessage.builder()
                                        .chatId(userId)
                                        .text(message)
                                        .parseMode("HTML")
                                        .build());
            } else {
                try (InputStream stream = new ByteArrayInputStream(photo)) {
                    SendPhoto request = new SendPhoto();
                    request.setChatId(userId);
                    request.setCaption(message);
                    request.setParseMode("HTML");
                    request.setPhoto(new InputFile(stream, "notification.jpg"));
                    getBot().execute(request);
                }
            }
            return NotificationSendResult.sent();
        } catch (TelegramApiRequestException e) {
            Integer code = e.getErrorCode();
            log.warn("Telegram rejected notification for user {}, code {}", userId, code);
            if (Integer.valueOf(429).equals(code)) {
                Integer retryAfter =
                        e.getParameters() == null ? null : e.getParameters().getRetryAfter();
                return NotificationSendResult.rateLimited(retryAfter == null ? 60 : retryAfter);
            }
            if (Integer.valueOf(400).equals(code)
                    || Integer.valueOf(403).equals(code)
                    || Integer.valueOf(404).equals(code)) {
                return NotificationSendResult.permanentFailure();
            }
            return NotificationSendResult.retry();
        } catch (TelegramApiException | IOException e) {
            log.warn(
                    "Temporary notification delivery failure for user {}: {}",
                    userId,
                    e.getClass().getSimpleName());
            return NotificationSendResult.retry();
        }
    }

    @TransactionalEventListener
    public void sendDecision(Decision decision) {
        sendMessageWithoutPhoto(decision.author(), decision.text());
    }

    public void sendCatalogReview(Long moderator, Long id, String text, byte[] photo) {
        var approve = InlineKeyboardButton.builder().text(CommandsConstants.APPROVE_LABEL)
                .callbackData(CommandsConstants.APPROVE_SUBMISSION + id).build();
        var reject = InlineKeyboardButton.builder().text(CommandsConstants.REJECT_LABEL)
                .callbackData(CommandsConstants.REJECT_SUBMISSION + id).build();
        var review = SendMessage.builder().chatId(moderator).parseMode("HTML").text(text)
                .disableWebPagePreview(true).replyMarkup(new InlineKeyboardMarkup(List.of(List.of(approve, reject)))).build();
        try {
            // Telegram captions are shorter than the form. Attach the controls to the full text.
            if (photo != null) {
                var image = new SendPhoto();
                image.setChatId(moderator);
                image.setCaption(CommandsConstants.REVIEW_PHOTO + id);
                image.setPhoto(new InputFile(new ByteArrayInputStream(photo), "submission.jpg"));
                review.setReplyToMessageId(getBot().execute(image).getMessageId());
            }
            getBot().execute(review);
        } catch (TelegramApiException e) {
            log.warn("Cannot deliver submission {} to moderator: {}", id, e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Telegram delivery failed");
        }
    }

    public void sendMiniAppMessage(Long chatId, String text) {
        InlineKeyboardButton appButton = InlineKeyboardButton.builder()
                .text(CommandsConstants.APP_BUTTON_TEXT)
                .webApp(new WebAppInfo(webappUrl))
                .build();
        InlineKeyboardButton stickersButton = InlineKeyboardButton.builder()
                .text(CommandsConstants.STICKERS_BUTTON_TEXT)
                .url(CommandsConstants.STICKERS_URL)
                .build();
        InlineKeyboardMarkup keyboard = new InlineKeyboardMarkup(List.of(List.of(appButton), List.of(stickersButton)));
        sendMessageWithoutPhoto(SendMessage.builder().chatId(chatId).text(text).replyMarkup(keyboard).build());
    }

    public void sendMessageWithoutPhoto(Long userId, String message) {
        SendMessage sendMessage = SendMessage.builder().chatId(userId).text(message).parseMode("HTML").build();
        try {
            getBot().execute(sendMessage);
        } catch (TelegramApiException e) {
            log.error(
                    "Failed to send message without photo: {} to subscriber with id: {}",
                    message,
                    userId);
        }
    }

    public void sendMessageWithoutPhoto(SendMessage sendMessage) {
        try {
            sendMessage.setParseMode("HTML");
            getBot().execute(sendMessage);
        } catch (TelegramApiException e) {
            log.error(
                    "Failed to send message without photo: {} to subscriber with id: {}",
                    sendMessage.getText(),
                    sendMessage.getChatId());
        }
    }

    public void sendMessageWithPhoto(Long userId, byte[] photo, String message) {
        SendPhoto photoMessage = new SendPhoto();
        try (InputStream photoStream = new ByteArrayInputStream(photo)) {
            photoMessage.setPhoto(new InputFile(photoStream, "place.jpg"));
            photoMessage.setCaption(message);
            photoMessage.setParseMode("HTML");
            photoMessage.setChatId(userId);
        } catch (IOException e) {
            log.error("Failed to process photo {}", message);
        }
        try {
            getBot().execute(photoMessage);
        } catch (TelegramApiException e) {
            log.error(
                    "Failed to send message with photo: {} to subscriber with id: {}",
                    message,
                    userId);
        }
    }
}
