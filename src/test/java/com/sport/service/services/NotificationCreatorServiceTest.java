package com.sport.service.services;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sport.service.entities.Coach;
import com.sport.service.entities.JointTraining;
import com.sport.service.entities.Place;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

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
        var creator = new NotificationCreatorService(engine);
        String title = "Спорт <b>тест</b> & \"зал\"";
        String escapedTitle = "Спорт &lt;b&gt;тест&lt;/b&gt; &amp; &quot;зал&quot;";
        String reason = "Уточните <место> & время\nВторая строка";
        String escapedReason = "Уточните &lt;место&gt; &amp; время\nВторая строка";
        JointTraining training = JointTraining.builder().title(title).build();

        assertAll(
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
