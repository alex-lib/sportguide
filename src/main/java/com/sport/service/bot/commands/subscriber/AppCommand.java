package com.sport.service.bot.commands.subscriber;

import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.bot.constants.CommandsConstants;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.telegram.telegrambots.extensions.bots.commandbot.commands.IBotCommand;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.bots.AbsSender;

@Service
@RequiredArgsConstructor
@Slf4j
public class AppCommand implements IBotCommand {
    private final TelegramMessageSender sender;

    @Override
    public String getCommandIdentifier() {
        return CommandsConstants.APP;
    }

    @Override
    public String getDescription() {
        return CommandsConstants.APP_DESCRIPTION;
    }

    @Override
    public void processMessage(AbsSender absSender, Message message, String[] arguments) {
        if (!message.isUserMessage()) return;
        Long userId = message.getFrom().getId();
        log.info("Call command app by userId={}", userId);
        sender.sendMiniAppMessage(message.getChatId(), CommandsConstants.APP_MESSAGE);
    }
}
