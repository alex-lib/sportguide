package com.sport.service.bot.commands.menu;

import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.bot.constants.MenuConstants;

import lombok.RequiredArgsConstructor;

import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

import java.util.ArrayList;
import java.util.List;

@RequiredArgsConstructor
public class AdminMenu {
    private final SendMessage answer;

    public void getAdminMenu() {
        KeyboardRow row8 = new KeyboardRow();
        row8.add(CommandsConstants.APP_BUTTON_TEXT);

        KeyboardRow row1 = new KeyboardRow();
        row1.add(MenuConstants.CHOOSE_PLACE);
        row1.add(MenuConstants.UPCOMING_EVENTS);

        KeyboardRow row2 = new KeyboardRow();
        row2.add(MenuConstants.SUBSCRIBE_TO_NOTIFICATIONS);
        row2.add(MenuConstants.UNSUBSCRIBE_TO_NOTIFICATIONS);

        KeyboardRow row3 = new KeyboardRow();
        row3.add(MenuConstants.CREATE_PLACE);
        row3.add(MenuConstants.DELETE_PLACE);

        KeyboardRow row4 = new KeyboardRow();
        row4.add(MenuConstants.CREATE_EVENT);
        row4.add(MenuConstants.DELETE_EVENT);

        KeyboardRow row5 = new KeyboardRow();
        row5.add(MenuConstants.SEND_MESSAGE_TO_ALL_USERS);
        row5.add(MenuConstants.CREATE_TRAINING_PROGRAM);

        KeyboardRow row6 = new KeyboardRow();
        row6.add(MenuConstants.CREATE_COACH);
        row6.add(MenuConstants.DELETE_COACH);

        KeyboardRow row7 = new KeyboardRow();
        row7.add(MenuConstants.CREATE_EVENT_FROM_TEXT);

        List<KeyboardRow> keyboard = new ArrayList<>();
        keyboard.add(row8);
        keyboard.add(row1);
        keyboard.add(row2);
        keyboard.add(row3);
        keyboard.add(row6);
        keyboard.add(row4);
        keyboard.add(row5);
        keyboard.add(row7);

        ReplyKeyboardMarkup keyboardMarkup = new ReplyKeyboardMarkup();
        keyboardMarkup.setResizeKeyboard(true);
        keyboardMarkup.setOneTimeKeyboard(true);
        keyboardMarkup.setIsPersistent(false);
        keyboardMarkup.setKeyboard(keyboard);
        answer.setReplyMarkup(keyboardMarkup);
    }
}
