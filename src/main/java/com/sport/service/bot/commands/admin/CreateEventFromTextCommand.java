package com.sport.service.bot.commands.admin;

import com.sport.service.annotations.AdminOnly;
import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.bot.commands.interfaces.TextProcessable;
import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.exceptions.IncompleteEventTextException;
import com.sport.service.services.EventService;
import com.sport.service.services.NotificationCreatorService;
import com.sport.service.services.SubscriberService;
import com.sport.service.services.ai.EventFromTextService;
import com.sport.service.store.commands.CommandStateStore;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.telegram.telegrambots.extensions.bots.commandbot.commands.IBotCommand;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.bots.AbsSender;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
@RequiredArgsConstructor
public class CreateEventFromTextCommand implements IBotCommand, TextProcessable {
    private static final long SESSION_TTL_SECONDS = 600;
    private final CommandStateStore state;
    private final TelegramMessageSender sender;
    private final SubscriberService subscribers;
    private final EventFromTextService extraction;
    private final EventService events;
    private final NotificationCreatorService notifications;
    private final Set<Long> processing = ConcurrentHashMap.newKeySet();

    @Override
    public String getCommandIdentifier() {
        return CommandsConstants.CREATE_EVENT_FROM_TEXT;
    }

    @Override
    public String getDescription() {
        return CommandsConstants.CREATE_EVENT_FROM_TEXT_DESCRIPTION;
    }

    @AdminOnly
    @Override
    public void processMessage(AbsSender absSender, Message message, String[] arguments) {
        if (!allowed(message)) return;
        Long userId = message.getFrom().getId();
        if (processing.contains(userId)) {
            sender.sendMessageWithoutPhoto(
                    message.getChatId(), CommandsConstants.EVENT_FROM_TEXT_BUSY);
            return;
        }
        state.setCurrentCommand(userId, getCommandIdentifier(), SESSION_TTL_SECONDS);
        sender.sendMessageWithoutPhoto(
                message.getChatId(), CommandsConstants.EVENT_FROM_TEXT_START);
    }

    @AdminOnly
    @Override
    public void processTextInput(AbsSender absSender, Message message) {
        if (!allowed(message)) return;
        Long userId = message.getFrom().getId();
        Long chatId = message.getChatId();
        if (!getCommandIdentifier().equals(state.getCurrentCommand(userId))) return;
        String text = message.getText() == null ? "" : message.getText().strip();
        if (CommandsConstants.CANCEL_COMMAND.equals(text)) {
            state.clearCurrentCommand(userId);
            sender.sendMessageWithoutPhoto(chatId, CommandsConstants.EVENT_FROM_TEXT_CANCELLED);
            return;
        }
        if (!EventFromTextService.hasDate(text)) {
            sender.sendMessageWithoutPhoto(chatId, CommandsConstants.EVENT_FROM_TEXT_DATE_REQUIRED);
            return;
        }
        if (!processing.add(userId)) {
            sender.sendMessageWithoutPhoto(chatId, CommandsConstants.EVENT_FROM_TEXT_BUSY);
            return;
        }
        try {
            state.setCurrentCommand(userId, getCommandIdentifier(), SESSION_TTL_SECONDS);
            sender.sendMessageWithoutPhoto(chatId, CommandsConstants.EVENT_FROM_TEXT_PROCESSING);
            var drafts = extraction.extract(text);
            if (!getCommandIdentifier().equals(state.getCurrentCommand(userId))
                    || !subscribers.checkIfAdmin(userId)) return;
            int created = events.createEventsFromText(drafts);
            state.clearCurrentCommand(userId);
            sender.sendMessageWithoutPhoto(
                    chatId,
                    notifications.createEventsFromTextResult(created, drafts.size() - created));
        } catch (IncompleteEventTextException e) {
            sender.sendMessageWithoutPhoto(
                    chatId, notifications.createEventsFromTextMissingFields(e.getMissingFields()));
        } catch (IllegalArgumentException e) {
            log.warn(
                    "Cannot structure event text for admin {} ({})",
                    userId,
                    e.getClass().getSimpleName());
            sender.sendMessageWithoutPhoto(chatId, CommandsConstants.EVENT_FROM_TEXT_INVALID);
        } catch (RuntimeException e) {
            log.error(
                    "Event creation from text failed for admin {} ({})",
                    userId,
                    e.getClass().getSimpleName());
            sender.sendMessageWithoutPhoto(chatId, CommandsConstants.EVENT_FROM_TEXT_FAILED);
        } finally {
            processing.remove(userId);
        }
    }

    private boolean allowed(Message message) {
        if (!subscribers.checkIfAdmin(message.getFrom().getId())) {
            sender.sendMessageWithoutPhoto(
                    message.getChatId(), CommandsConstants.EVENT_FROM_TEXT_ADMIN_ONLY);
            return false;
        }
        if (!message.getFrom().getId().equals(message.getChatId())) {
            sender.sendMessageWithoutPhoto(
                    message.getChatId(), CommandsConstants.EVENT_FROM_TEXT_PRIVATE_CHAT);
            return false;
        }
        return true;
    }
}
