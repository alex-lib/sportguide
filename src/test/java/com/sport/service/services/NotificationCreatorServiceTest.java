package com.sport.service.services;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sport.service.configurations.LocationProperties;
import com.sport.service.entities.Coach;
import com.sport.service.entities.Event;
import com.sport.service.entities.JointTraining;
import com.sport.service.entities.Place;
import com.sport.service.entities.enums.common.District;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.Instant;
import java.util.List;
import java.util.Map;

class NotificationCreatorServiceTest {
    @ParameterizedTest
    @EnumSource(
            value = TemplateMode.class,
            names = {"TEXT", "HTML"})
    void rendersCatalogAndModerationMessagesWithEscapedUserText(TemplateMode mode) {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setCharacterEncoding("UTF-8");
        resolver.setTemplateMode(mode);
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        var creator =
                new NotificationCreatorService(
                        engine, new LocationProperties("Europe/Moscow", 51.694235, 39.227656));
        String title = "Спорт <b>тест</b> & \"зал\"";
        String escapedTitle = "Спорт &lt;b&gt;тест&lt;/b&gt; &amp; &quot;зал&quot;";
        String reason = "Уточните <место> & время\nВторая строка";
        String escapedReason = "Уточните &lt;место&gt; &amp; время\nВторая строка";
        JointTraining training = JointTraining.builder().title(title).build();
        String eventNotification =
                creator.createEventNotification(
                        Event.builder()
                                .name(title)
                                .description(reason)
                                .district(District.CENTRALNYY)
                                .placeName(title)
                                .address(reason)
                                .build());
        assertTrue(eventNotification.contains(escapedTitle));
        assertTrue(eventNotification.contains("Район:</b> Центральный 🏙"));
        assertFalse(eventNotification.contains("CENTRALNYY"));
        assertTrue(creator.createEventNotification(Event.builder().build()).contains("Район:</b> не указан"));
        assertFalse(eventNotification.contains("<b>тест</b>"));
        assertEquals(
                "✅ Создано событий: 3.\nПропущено уже существующих: 0.\n"
                        + "Уведомления о новых событиях получают только подписчики на события.",
                creator.createEventsFromTextResult(3, 0));

        String missing =
                creator.createEventsFromTextMissingFields(
                        Map.of(1, List.of("address", "district")));
        assertTrue(missing.contains("• Событие 1: адрес, район."));
        assertTrue(missing.contains("Ни одно событие не сохранено."));
        assertFalse(missing.contains("description"));

        assertAll(
                () ->
                        assertEquals(
                                "Вы уже использовали ИИ-тренера. Следующая тренировка доступна "
                                        + "02.01 в 01:30 (МСК).",
                                creator.createTrainingProgramQuotaExceededNotification(
                                        Instant.parse("2030-01-01T22:30:00Z"))),
                () ->
                        assertEquals(
                                "📍 Новое место: <b>"
                                        + escapedTitle
                                        + "</b>\n"
                                        + "Посмотрите подробности в разделе «Места» приложения.",
                                creator.createNewPlaceNotification(
                                        Place.builder().name(title).build())),
                () ->
                        assertEquals(
                                "🏅 Новый тренер: <b>"
                                        + escapedTitle
                                        + "</b>\nПосмотрите анкету в разделе «Тренеры» приложения.",
                                creator.createNewCoachNotification(
                                        Coach.builder().name(title).build())),
                () ->
                        assertEquals(
                                "🤝 Новая совместная тренировка: <b>"
                                        + escapedTitle
                                        + "</b>\n"
                                        + "Посмотрите подробности в разделе «Тренировки»"
                                        + " приложения.",
                                creator.createNewJointTrainingNotification(training)),
                () ->
                        assertEquals(
                                "❌ Вы собираетесь отклонить тренировку #42\n"
                                        + "Введите причину отказа текстом:",
                                creator.createJointTrainingRejectionPrompt(42L)),
                () ->
                        assertEquals(
                                "❌ Заявка #42 отклонена.\nПричина отправлена пользователю:\n"
                                        + escapedReason,
                                creator.createJointTrainingRejectionConfirmation(42L, reason)),
                () ->
                        assertEquals(
                                "🎉 Ваша тренировка одобрена!\nНазвание: " + escapedTitle,
                                creator.createJointTrainingApprovedNotification(training)),
                () ->
                        assertEquals(
                                "❌ Ваша тренировка отклонена\nПричина: " + escapedReason,
                                creator.createJointTrainingRejectedNotification(reason)));
    }
}
