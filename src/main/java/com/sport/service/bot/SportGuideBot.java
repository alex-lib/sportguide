package com.sport.service.bot;

import com.sport.service.bot.commands.interfaces.CallbackProcessable;
import com.sport.service.bot.commands.interfaces.PhotoProcessable;
import com.sport.service.bot.commands.interfaces.TextProcessable;
import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.bot.constants.KeyboardConstants;
import com.sport.service.mappers.ButtonToCommandMapper;
import com.sport.service.services.CatalogSubmissionService;
import com.sport.service.services.JointTrainingService;
import com.sport.service.services.NotificationCreatorService;
import com.sport.service.store.commands.CommandStateStore;
import com.sport.service.store.commands.sessions.JointTrainingRejectingSession;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.extensions.bots.commandbot.TelegramLongPollingCommandBot;
import org.telegram.telegrambots.extensions.bots.commandbot.commands.IBotCommand;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageReplyMarkup;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ForceReplyKeyboard;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class SportGuideBot extends TelegramLongPollingCommandBot {
    private final Map<String, IBotCommand> commands = new HashMap<>();
    private final CommandStateStore commandStateStore;
    private final String botUsername;

    private final CatalogSubmissionService submissions;
    private final JointTrainingService jointTrainingService;
    private final JointTrainingRejectingSession jointTrainingRejectingSession;
    private final TelegramMessageSender sender;
    private final NotificationCreatorService notificationCreatorService;

    @Value("${telegram.mainAdminId}")
    private String adminId;

    @Value("${telegram.secondAdminId}")
    private String secondAdminId;

    private final ScheduledExecutorService messageDeletionScheduler =
            Executors.newSingleThreadScheduledExecutor(
                    runnable -> {
                        Thread thread = new Thread(runnable, "message-deletion-scheduler");
                        thread.setDaemon(true);
                        return thread;
                    });

    public SportGuideBot(
            @Value("${telegram.bot.token}") String botToken,
            @Value("${telegram.bot.username}") String botUsername,
            List<IBotCommand> commandList,
            CommandStateStore commandStateStore,
            JointTrainingService jointTrainingService,
            JointTrainingRejectingSession jointTrainingRejectingSession,
            TelegramMessageSender sender,
            NotificationCreatorService notificationCreatorService,
            CatalogSubmissionService submissions) {
        super(botToken);
        this.botUsername = botUsername;
        this.submissions = submissions;
        this.commandStateStore = commandStateStore;
        this.jointTrainingService = jointTrainingService;
        this.jointTrainingRejectingSession = jointTrainingRejectingSession;
        this.sender = sender;
        this.notificationCreatorService = notificationCreatorService;
        commandList.forEach(this::registerCommand);
    }

    private void registerCommand(IBotCommand command) {
        commands.put("/" + command.getCommandIdentifier(), command);
    }

    @Override
    public String getBotUsername() {
        return botUsername;
    }

    @Override
    public void processNonCommandUpdate(Update update) {
        if (update.hasCallbackQuery()) {
            CallbackQuery callback = update.getCallbackQuery();
            if (callback == null || callback.getFrom() == null) return;
            if (callback.getFrom().getIsBot()) return;
            if (!(callback.getMessage() instanceof Message)) return;

            long userId = callback.getFrom().getId();
            String data = callback.getData();

            if (data == null) return;
            if (data.startsWith(CommandsConstants.APPROVE_SUBMISSION) || data.startsWith(CommandsConstants.REJECT_SUBMISSION)) {
                reviewSubmission(callback, userId, data);
                return;
            }

            log.info("Callback from user: {}, data: {}", userId, data);

            if (data.startsWith("APPROVE_JT:")) {
                Long id = Long.valueOf(data.replace("APPROVE_JT:", ""));
                jointTrainingService.approveJointTraining(id);
                sender.sendMessageWithoutPhoto(Long.valueOf(secondAdminId), "✔️ Одобрено");
                return;
            }

            if (data.startsWith("REJECT_JT:")) {
                Long jtId = Long.valueOf(data.replace("REJECT_JT:", ""));
                jointTrainingRejectingSession.start(userId, jtId);
                sender.sendMessageWithoutPhoto(userId, notificationCreatorService.createJointTrainingRejectionPrompt(jtId));
                return;
            }

            deleteMenuAndMessage((Message) callback.getMessage());

            String currentCommand = commandStateStore.getCurrentCommand(userId);
            IBotCommand command = commands.get("/" + currentCommand);

            if (command instanceof CallbackProcessable callbackProcessor) {
                callbackProcessor.processCallback(this, update.getCallbackQuery());
                return;
            }
            return;
        }

        if (update.hasMessage() && update.getMessage().hasText()) {
            Message message = update.getMessage();
            long userId = message.getFrom().getId();
            String text = message.getText();

            if (handleSubmissionReply(message, userId)) return;

            String mappedCommand = ButtonToCommandMapper.mapButtonToCommand(text);
            if (mappedCommand != null) {
                commandStateStore.clearCurrentCommand(userId);
                dispatchCommand(mappedCommand, update);
                return;
            }

            if (Long.toString(userId).equals(secondAdminId) && jointTrainingRejectingSession.isWaiting(userId)) {
                var session = jointTrainingRejectingSession.get(userId);
                Long jtId = session.getJointTrainingId();
                jointTrainingService.rejectJointTraining(jtId, text);
                sender.sendMessageWithoutPhoto(
                        userId,
                        notificationCreatorService.createJointTrainingRejectionConfirmation(
                                jtId, text));
                jointTrainingRejectingSession.clear(userId);
                return;
            }

            String currentCommand = commandStateStore.getCurrentCommand(userId);
            IBotCommand command = commands.get("/" + currentCommand);

            if (command instanceof TextProcessable textProcessor) {
                textProcessor.processTextInput(this, update.getMessage());
                return;
            }
        }

        if (update.hasMessage() && update.getMessage().hasPhoto()) {
            Message message = update.getMessage();
            long userId = message.getFrom().getId();
            String currentCommand = commandStateStore.getCurrentCommand(userId);
            IBotCommand command = commands.get("/" + currentCommand);

            if (command instanceof PhotoProcessable photoProcessor) {
                photoProcessor.processPhotoInput(this, update.getMessage());
            }
        }
    }

    private void reviewSubmission(CallbackQuery callback, long userId, String data) {
        if (!Long.toString(userId).equals(secondAdminId) || !Long.valueOf(userId).equals(callback.getMessage().getChatId())) return;
        try {
            execute(AnswerCallbackQuery.builder().callbackQueryId(callback.getId()).build());
        } catch (TelegramApiException e) {
            log.warn("Cannot acknowledge moderator callback");
        }
        String number = data.substring(data.indexOf(':') + 1);
        if (!number.matches("[1-9][0-9]{0,17}")) return;
        if (data.startsWith(CommandsConstants.REJECT_SUBMISSION)) {
            sender.sendMessageWithoutPhoto(SendMessage.builder()
                    .chatId(userId)
                    .text(CommandsConstants.REJECTION_PROMPT + number)
                    .replyMarkup(ForceReplyKeyboard.builder().forceReply(true).build())
                    .build());
        } else {
            decideSubmission(userId, Long.valueOf(number), null);
        }
    }

    private boolean handleSubmissionReply(Message message, long userId) {
        Message prompt = message.getReplyToMessage();
        if (prompt == null || !Long.toString(userId).equals(secondAdminId)
                || !Long.valueOf(userId).equals(message.getChatId()) || prompt.getFrom() == null
                || !Boolean.TRUE.equals(prompt.getFrom().getIsBot())
                || !botUsername.replaceFirst("^@", "").equalsIgnoreCase(prompt.getFrom().getUserName())
                || !prompt.hasText() || !prompt.getText().startsWith(CommandsConstants.REJECTION_PROMPT)) return false;
        String number = prompt.getText().substring(CommandsConstants.REJECTION_PROMPT.length());
        if (!number.matches("[1-9][0-9]{0,17}")) return false;
        decideSubmission(userId, Long.valueOf(number), message.getText().strip());
        return true;
    }

    private void decideSubmission(long userId, Long id, String reason) {
        try {
            boolean processed = submissions.decide(userId, id, reason);
            String result = !processed ? CommandsConstants.REVIEW_PROCESSED
                    : reason == null ? CommandsConstants.REVIEW_APPROVED : CommandsConstants.REVIEW_REJECTED;
            sender.sendMessageWithoutPhoto(userId, result + " · №" + id);
        } catch (IllegalArgumentException e) {
            sender.sendMessageWithoutPhoto(userId, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Failed to process submission {}", id, e);
            sender.sendMessageWithoutPhoto(userId, CommandsConstants.REVIEW_FAILURE);
        }
    }

    private void deleteMenuAndMessage(Message message) {
        try {
            InlineKeyboardMarkup loadingKeyboard =
                    InlineKeyboardMarkup.builder()
                            .keyboard(
                                    List.of(
                                            List.of(
                                                    InlineKeyboardButton.builder()
                                                            .text(KeyboardConstants.DELETING_MENU)
                                                            .callbackData("IGNORE")
                                                            .build())))
                            .build();

            EditMessageReplyMarkup loadingMarkup = new EditMessageReplyMarkup();
            loadingMarkup.setChatId(message.getChatId());
            loadingMarkup.setMessageId(message.getMessageId());
            loadingMarkup.setReplyMarkup(loadingKeyboard);
            execute(loadingMarkup);

            messageDeletionScheduler.schedule(
                    () -> {
                        try {
                            DeleteMessage deleteMessage = new DeleteMessage();
                            deleteMessage.setChatId(message.getChatId());
                            deleteMessage.setMessageId(message.getMessageId());
                            execute(deleteMessage);
                        } catch (TelegramApiException e) {
                            log.error(
                                    "The message @{}@ hasn't been deleted from chat with id - {}:"
                                        + " {}",
                                    message.getText(),
                                    message.getChatId(),
                                    e.getMessage());
                        }
                    },
                    30,
                    TimeUnit.SECONDS);
        } catch (TelegramApiException e) {
            log.error("Error occurred while deleting the message", e);
        }
    }

    private void dispatchCommand(String commandText, Update update) {
        IBotCommand command = commands.get(commandText);
        if (command != null) {
            command.processMessage(this, update.getMessage(), new String[0]);
        } else {
            log.warn("Unknown command: {}", commandText);
        }
    }
}
