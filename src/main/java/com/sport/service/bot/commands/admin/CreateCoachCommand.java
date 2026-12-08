package com.sport.service.bot.commands.admin;

import com.sport.service.annotations.AdminOnly;
import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.bot.commands.UtilMethods;
import com.sport.service.bot.commands.interfaces.CallbackProcessable;
import com.sport.service.bot.commands.interfaces.PhotoProcessable;
import com.sport.service.bot.commands.interfaces.TextProcessable;
import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.bot.constants.ErrorConstants;
import com.sport.service.dto.CoachDto;
import com.sport.service.dto.CoachDto.Step;
import com.sport.service.entities.enums.coach.Sex;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.mappers.string.SportTypeStringMapper;
import com.sport.service.services.CoachService;
import com.sport.service.services.PlaceService;
import com.sport.service.services.SubscriberService;
import com.sport.service.store.commands.CommandStateStore;
import com.sport.service.store.commands.sessions.CoachSession;
import com.sport.service.validators.PhoneNumberValidator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.extensions.bots.commandbot.commands.IBotCommand;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.bots.AbsSender;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class CreateCoachCommand implements IBotCommand, TextProcessable, CallbackProcessable, PhotoProcessable {
    private final CoachSession coachSession;
    private final CoachService coachService;
    private final SubscriberService subscriberService;
    private final PlaceService placeService;
    private final CommandStateStore commandStateStore;
    private final TelegramMessageSender sender;

    @Value("${telegram.bot.token}")
    private String botToken;

    @Override
    public String getCommandIdentifier() {
        return CommandsConstants.CREATE_COACH;
    }

    @Override
    public String getDescription() {
        return CommandsConstants.CREATE_COACH_DESCRIPTION;
    }

    @Override
    @AdminOnly
    public void processMessage(AbsSender absSender, Message message, String[] arguments) {
        Long userId = message.getFrom().getId();
        try {
            CoachDto dto = coachSession.createSession(userId, message.getChatId());
            commandStateStore.setCurrentCommand(userId, getCommandIdentifier());
            prompt(dto);
        } catch (Exception e) {
            fail(message.getChatId(), userId, e);
        }
    }

    @Override
    public void processTextInput(AbsSender absSender, Message message) {
        Long userId = message.getFrom().getId();
        CoachDto dto = getSession(userId, message.getChatId());
        if (dto == null) return;

        String text = message.getText().trim();
        if (CommandsConstants.CANCEL_COMMAND.equals(text)) {
            clear(userId);
            sender.sendMessageWithoutPhoto(
                    message.getChatId(), CommandsConstants.CREATE_COACH_CANCELLED);
            return;
        }

        try {
            acceptText(dto, text);
            saveAndPrompt(userId, dto);
        } catch (IllegalArgumentException e) {
            sender.sendMessageWithoutPhoto(message.getChatId(), e.getMessage());
            saveAndPrompt(userId, dto);
        } catch (Exception e) {
            fail(message.getChatId(), userId, e);
        }
    }

    private void acceptText(CoachDto dto, String text) {
        switch (dto.getStep()) {
            case SUBSCRIBER -> {
                var subscriber =
                        subscriberService
                                .findByUsername(text)
                                .orElseThrow(
                                        () ->
                                                new IllegalArgumentException(
                                                        CommandsConstants
                                                                .COACH_SUBSCRIBER_NOT_FOUND));
                dto.setSubscriberId(subscriber.getId());
                dto.setStep(Step.NAME);
            }
            case NAME -> {
                dto.setName(required(text));
                dto.setStep(Step.SPORTS);
            }
            case DESCRIPTION -> {
                dto.setDescription(required(text));
                dto.setStep(Step.AGE);
            }
            case AGE -> {
                dto.setAge(number(text, 18, 120));
                dto.setStep(Step.SEX);
            }
            case EXPERIENCE -> {
                dto.setYearsOfExperience(number(text, 0, dto.getAge()));
                dto.setStep(Step.EDUCATION);
            }
            case EDUCATION -> {
                dto.setEducation(required(text));
                dto.setStep(Step.PHONE);
            }
            case PHONE -> {
                String phone = "-".equals(text) ? null : text;
                if (text.isBlank() || !new PhoneNumberValidator().isValid(phone, null)) {
                    throw new IllegalArgumentException(CommandsConstants.PHONE_INVALID);
                }
                dto.setPhoneNumber(phone);
                dto.setStep(Step.WORK_PLACES);
            }
            case WORK_PLACES -> {
                List<String> names =
                        "-".equals(text)
                                ? new ArrayList<>()
                                : new ArrayList<>(
                                        Arrays.stream(required(text).split("\\R"))
                                                .map(String::trim)
                                                .filter(name -> !name.isEmpty())
                                                .distinct()
                                                .toList());
                if (names.stream().anyMatch(name -> !placeService.existsByName(name))) {
                    throw new IllegalArgumentException(
                            CommandsConstants.COACH_WORK_PLACE_NOT_FOUND);
                }
                dto.setWorkPlacesNames(names);
                dto.setStep(Step.MONTHS);
            }
            case MONTHS -> {
                dto.setMonthsForSubscriptionToBeCoach((short) number(text, 1, Short.MAX_VALUE));
                dto.setStep(Step.VISIBILITY);
            }
            default -> { }
        }
    }

    @Override
    public void processCallback(AbsSender absSender, CallbackQuery callback) {
        Long userId = callback.getFrom().getId();
        CoachDto dto = getSession(userId, callback.getMessage().getChatId());
        if (dto == null) return;

        String data = callback.getData();
        try {
            if (dto.getStep() == Step.SPORTS && CommandsConstants.CALLBACK_DONE.equals(data)) {
                if (dto.getSportTypes().isEmpty()) {
                    sender.sendMessageWithoutPhoto(
                            dto.getChatId(), CommandsConstants.COACH_SPORT_REQUIRED);
                } else {
                    dto.setStep(Step.DESCRIPTION);
                }
            } else if (dto.getStep() == Step.SPORTS && data != null) {
                SportType sport = SportType.valueOf(data);
                if (!dto.getSportTypes().remove(sport)) dto.getSportTypes().add(sport);
            } else if (dto.getStep() == Step.SEX
                    && (CommandsConstants.CALLBACK_MALE.equals(data)
                            || CommandsConstants.CALLBACK_FEMALE.equals(data))) {
                dto.setSex(Sex.valueOf(data));
                dto.setStep(Step.EXPERIENCE);
            } else if (dto.getStep() == Step.VISIBILITY
                    && (CommandsConstants.CALLBACK_TRUE.equals(data)
                            || CommandsConstants.CALLBACK_FALSE.equals(data))) {
                dto.setShowInWeb(CommandsConstants.CALLBACK_TRUE.equals(data));
                dto.setStep(Step.PHOTO);
            }
            saveAndPrompt(userId, dto);
        } catch (IllegalArgumentException e) {
            prompt(dto);
        } catch (Exception e) {
            fail(dto.getChatId(), userId, e);
        }
    }

    @Override
    public void processPhotoInput(AbsSender absSender, Message message) {
        Long userId = message.getFrom().getId();
        CoachDto dto = getSession(userId, message.getChatId());
        if (dto == null) return;
        if (dto.getStep() != Step.PHOTO || !message.hasPhoto()) {
            prompt(dto);
            return;
        }

        try {
            byte[] photo = UtilMethods.downloadPhoto(absSender, message.getPhoto(), botToken);
            if (photo.length == 0)
                throw new IllegalArgumentException(CommandsConstants.COACH_EMPTY_PHOTO);
            coachService.createCoachFromBot(dto, photo);
        } catch (Exception e) {
            log.error("Failed to save coach for user {}", userId, e);
            sender.sendMessageWithoutPhoto(message.getChatId(), CommandsConstants.COACH_SAVE_RETRY);
            saveAndPrompt(userId, dto);
            return;
        }
        clear(userId);
        sender.sendMessageWithoutPhoto(message.getChatId(), CommandsConstants.COACH_CREATED);
    }

    private CoachDto getSession(Long userId, Long chatId) {
        if (!subscriberService.checkIfAdmin(userId)) return null;
        if (!getCommandIdentifier().equals(commandStateStore.getCurrentCommand(userId)))
            return null;
        CoachDto dto = coachSession.getIfExists(userId);
        if (dto == null) {
            commandStateStore.clearCurrentCommand(userId);
            sender.sendMessageWithoutPhoto(chatId, ErrorConstants.SESSION_EXPIRED);
            return null;
        }
        return chatId.equals(dto.getChatId()) ? dto : null;
    }

    private void saveAndPrompt(Long userId, CoachDto dto) {
        coachSession.save(userId, dto);
        commandStateStore.setCurrentCommand(userId, getCommandIdentifier());
        prompt(dto);
    }

    private void clear(Long userId) {
        coachSession.clear(userId);
        commandStateStore.clearCurrentCommand(userId);
    }

    private void fail(Long chatId, Long userId, Exception e) {
        log.error("Error in create_coach for user {}", userId, e);
        clear(userId);
        sender.sendMessageWithoutPhoto(chatId, ErrorConstants.ENTERING_ERROR);
    }

    private String required(String text) {
        if (text.isBlank() || "-".equals(text))
            throw new IllegalArgumentException(CommandsConstants.COACH_REQUIRED_FIELD);
        return text;
    }

    private int number(String text, int min, int max) {
        try {
            int value = Integer.parseInt(text);
            if (value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException(
                CommandsConstants.COACH_NUMBER_OUT_OF_RANGE.formatted(min, max));
    }

    private void prompt(CoachDto dto) {
        String text =
                switch (dto.getStep()) {
                    case SUBSCRIBER -> CommandsConstants.ENTER_COACH_SUBSCRIBER;
                    case NAME -> CommandsConstants.ENTER_COACH_NAME;
                    case SPORTS -> CommandsConstants.ENTER_COACH_SPORTS;
                    case DESCRIPTION -> CommandsConstants.ENTER_COACH_DESCRIPTION;
                    case AGE -> CommandsConstants.ENTER_COACH_AGE;
                    case SEX -> CommandsConstants.ENTER_COACH_SEX;
                    case EXPERIENCE -> CommandsConstants.ENTER_COACH_EXPERIENCE;
                    case EDUCATION -> CommandsConstants.ENTER_COACH_EDUCATION;
                    case PHONE -> CommandsConstants.ENTER_COACH_PHONE;
                    case WORK_PLACES -> CommandsConstants.ENTER_COACH_WORK_PLACES;
                    case MONTHS -> CommandsConstants.ENTER_COACH_MONTHS;
                    case VISIBILITY -> CommandsConstants.ENTER_COACH_VISIBILITY;
                    case PHOTO -> CommandsConstants.ENTER_COACH_PHOTO;
                };
        SendMessage answer = new SendMessage();
        answer.setChatId(dto.getChatId());
        answer.setText(text + CommandsConstants.CREATE_COACH_CANCEL_HINT);
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        if (dto.getStep() == Step.SPORTS) {
            List<InlineKeyboardButton> row = new ArrayList<>();
            for (SportType sport : SportType.values()) {
                String name =
                        SportTypeStringMapper.listSportTypeEnumToListSportTypeString(List.of(sport))
                                .getFirst();
                row.add(
                        button(
                                (dto.getSportTypes().contains(sport)
                                                ? CommandsConstants.COACH_SPORT_SELECTED_MARK
                                                : "")
                                        + name,
                                sport.name()));
                if (row.size() == 2) {
                    rows.add(row);
                    row = new ArrayList<>();
                }
            }
            if (!row.isEmpty()) rows.add(row);
            rows.add(
                    List.of(
                            button(
                                    CommandsConstants.COACH_DONE_BUTTON,
                                    CommandsConstants.CALLBACK_DONE)));
        } else if (dto.getStep() == Step.SEX) {
            rows.add(
                    List.of(
                            button(
                                    CommandsConstants.COACH_MALE_BUTTON,
                                    CommandsConstants.CALLBACK_MALE),
                            button(
                                    CommandsConstants.COACH_FEMALE_BUTTON,
                                    CommandsConstants.CALLBACK_FEMALE)));
        } else if (dto.getStep() == Step.VISIBILITY) {
            rows.add(
                    List.of(
                            button(
                                    CommandsConstants.COACH_SHOW_BUTTON,
                                    CommandsConstants.CALLBACK_TRUE),
                            button(
                                    CommandsConstants.COACH_HIDE_BUTTON,
                                    CommandsConstants.CALLBACK_FALSE)));
        }
        if (!rows.isEmpty()) answer.setReplyMarkup(new InlineKeyboardMarkup(rows));
        sender.sendMessageWithoutPhoto(answer);
    }

    private InlineKeyboardButton button(String text, String data) {
        return InlineKeyboardButton.builder().text(text).callbackData(data).build();
    }
}
