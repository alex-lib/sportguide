package com.sport.service.services;

import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.configurations.LocationProperties;
import com.sport.service.dto.WeatherDataAtSpecificHourDto;
import com.sport.service.entities.Coach;
import com.sport.service.entities.Event;
import com.sport.service.entities.JointTraining;
import com.sport.service.entities.Place;
import com.sport.service.entities.Subscriber;
import com.sport.service.entities.TodayWeather;
import com.sport.service.mappers.string.DistrictStringMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import org.telegram.telegrambots.meta.api.objects.User;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NotificationCreatorService {
    private final TemplateEngine templateEngine;
    private final LocationProperties locationProperties;

    public String createTrainingProgramQuotaExceededNotification(Instant availableAt) {
        Context context = new Context();
        String nextTime =
                DateTimeFormatter.ofPattern("dd.MM в HH:mm")
                        .withZone(ZoneId.of(locationProperties.timeZone()))
                        .format(availableAt);
        context.setVariable("nextTime", nextTime);
        return templateEngine.process("training_program_quota_exceeded_notification.txt", context);
    }

    public String createWeatherNotification(TodayWeather weather) {
        Context context = new Context();

        context.setVariable("date", weather.getDate());
        context.setVariable("currentDescription", weather.getCurrent().getDescription());
        context.setVariable(
                "currentTemperature", String.format("%.1f", weather.getCurrent().getTemperature()));
        context.setVariable(
                "maxTemperature", String.format("%.1f", weather.getDaily().getMaxTemperature()));
        context.setVariable(
                "minTemperature", String.format("%.1f", weather.getDaily().getMinTemperature()));

        List<WeatherDataAtSpecificHourDto> weatherHourlyInfo = new ArrayList<>();
        for (int i = 9; i <= 21; i = i + 3) {
            WeatherDataAtSpecificHourDto weatherDataAtSpecificHourDto =
                    WeatherDataAtSpecificHourDto.builder()
                            .time(i + ":00")
                            .description(weather.getHourlyForecast().get(i).getDescription())
                            .temperature(
                                    String.format(
                                            "%.1f",
                                            weather.getHourlyForecast().get(i).getTemperature()))
                            .precipitationProbability(
                                    weather.getHourlyForecast()
                                            .get(i)
                                            .getPrecipitationProbability())
                            .build();
            weatherHourlyInfo.add(weatherDataAtSpecificHourDto);
        }

        context.setVariable("weatherHourlyInfo", weatherHourlyInfo);
        return templateEngine.process("weather_notification.txt", context);
    }

    public String createEventNotification(Event event) {
        Context context = new Context();

        context.setVariable("eventName", escapeEventText(event.getName()));
        context.setVariable("eventDescription", escapeEventText(event.getDescription()));
        context.setVariable("eventDate", event.getDate());
        context.setVariable("eventTime", event.getTime());
        context.setVariable("eventDistrict", event.getDistrict() == null ? null : DistrictStringMapper.districtEnumToDistrictString(event.getDistrict()));
        context.setVariable("eventAddress", escapeEventText(event.getAddress()));
        context.setVariable("eventPlaceName", escapeEventText(event.getPlaceName()));
        context.setVariable("eventLink", escapeEventText(event.getLink()));

        return templateEngine.process("event_notification.txt", context);
    }

    private String escapeEventText(String text) {
        return text == null ? null : HtmlUtils.htmlEscape(text, "UTF-8");
    }

    public String createEventsFromTextResult(int created, int skipped) {
        Context context = new Context();
        context.setVariable("created", created);
        context.setVariable("skipped", skipped);
        return templateEngine.process("events_from_text_result.txt", context);
    }

    public String createEventsFromTextMissingFields(Map<Integer, List<String>> missingFields) {
        String details =
                missingFields.entrySet().stream()
                        .map(
                                entry ->
                                        CommandsConstants.EVENT_FROM_TEXT_MISSING_ITEM.formatted(
                                                entry.getKey(),
                                                entry.getValue().stream()
                                                        .map(
                                                                CommandsConstants
                                                                                .EVENT_FROM_TEXT_FIELD_LABELS
                                                                        ::get)
                                                        .collect(Collectors.joining(", "))))
                        .collect(Collectors.joining("\n"));
        Context context = new Context();
        context.setVariable("missingFields", HtmlUtils.htmlEscape(details, "UTF-8"));
        context.setVariable("cancelCommand", CommandsConstants.CANCEL_COMMAND);
        return templateEngine.process("events_from_text_missing_fields.txt", context);
    }

    public String createSubscriberSentMessageToAdminNotification(String text, User user) {
        Context context = new Context();

        context.setVariable("username", user.getUserName());
        context.setVariable("userId", user.getId());
        context.setVariable("message", text);
        return templateEngine.process("subscriber_sent_message_to_admin_notification.txt", context);
    }

    public String createPlaceMessage(Place place, String mapLink) {
        Context context = new Context();

        context.setVariable("place", place);
        context.setVariable("mapLink", mapLink);

        if (place.getWebSite() == null || place.getWebSite().equals("-")) {
            return templateEngine.process("place_without_link_message.txt", context);
        }

        return templateEngine.process("place_with_link_message.txt", context);
    }

    public String createRequestToApproveJointTraining(JointTraining jointTraining) {
        Context context = new Context();

        context.setVariable("jointTraining", jointTraining);
        return templateEngine.process("request_to_approve_joint_training.txt", context);
    }

    public String createNewPlaceNotification(Place place) {
        Context context = new Context();
        context.setVariable("placeName", HtmlUtils.htmlEscape(place.getName()));
        return templateEngine.process("new_place_notification.txt", context);
    }

    public String createNewCoachNotification(Coach coach) {
        Context context = new Context();
        context.setVariable("coachName", HtmlUtils.htmlEscape(coach.getName()));
        return templateEngine.process("new_coach_notification.txt", context);
    }

    public String createNewJointTrainingNotification(JointTraining jointTraining) {
        Context context = new Context();
        context.setVariable("title", HtmlUtils.htmlEscape(jointTraining.getTitle()));
        return templateEngine.process("new_joint_training_notification.txt", context);
    }

    public String createJointTrainingRejectionPrompt(Long jointTrainingId) {
        Context context = new Context();
        context.setVariable("jointTrainingId", jointTrainingId);
        return templateEngine.process("joint_training_rejection_prompt.txt", context);
    }

    public String createJointTrainingRejectionConfirmation(Long jointTrainingId, String reason) {
        Context context = new Context();
        context.setVariable("jointTrainingId", jointTrainingId);
        context.setVariable("reason", HtmlUtils.htmlEscape(reason));
        return templateEngine.process("joint_training_rejection_confirmation.txt", context);
    }

    public String createJointTrainingApprovedNotification(JointTraining jointTraining) {
        Context context = new Context();
        context.setVariable("title", HtmlUtils.htmlEscape(jointTraining.getTitle()));
        return templateEngine.process("joint_training_approved_notification.txt", context);
    }

    public String createJointTrainingRejectedNotification(String reason) {
        Context context = new Context();
        context.setVariable("reason", HtmlUtils.htmlEscape(reason));
        return templateEngine.process("joint_training_rejected_notification.txt", context);
    }

    public String createNewUserAlert(Subscriber subscriber) {
        Context context = new Context();

        context.setVariable("id", subscriber.id);
        context.setVariable("username", subscriber.username);
        context.setVariable("firstName", subscriber.firstName);
        context.setVariable("lastName", subscriber.lastName);
        context.setVariable("getEvents", subscriber.getEvents);
        context.setVariable("registrationDate", java.time.LocalDateTime.now());
        return templateEngine.process("new_user.txt", context);
    }

    public String createRedisDownAlert(java.time.LocalDateTime timestamp) {
        Context context = new Context();
        context.setVariable("timestamp", timestamp);
        return templateEngine.process("redis_down_alert.txt", context);
    }

    public String createRedisDownReminderAlert(long minutesSinceLastAlert) {
        Context context = new Context();
        context.setVariable("minutesSinceLastAlert", minutesSinceLastAlert);
        context.setVariable("timestamp", java.time.LocalDateTime.now());
        return templateEngine.process("redis_down_reminder_alert.txt", context);
    }

    public String createRedisUpAlert(java.time.LocalDateTime timestamp) {
        Context context = new Context();
        context.setVariable("timestamp", timestamp);
        return templateEngine.process("redis_up_alert.txt", context);
    }
}
