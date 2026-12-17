package com.sport.service.services;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.configurations.LocationProperties;
import com.sport.service.entities.CatalogSubmission;
import com.sport.service.entities.Place;
import com.sport.service.entities.Coach;
import com.sport.service.entities.Subscriber;
import com.sport.service.entities.enums.coach.Sex;
import com.sport.service.entities.enums.common.District;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.entities.enums.place.PlaceType;
import com.sport.service.repositories.CatalogSubmissionRepository;
import com.sport.service.repositories.CoachRepository;
import com.sport.service.repositories.PlaceRepository;
import com.sport.service.repositories.SubscriberRepository;
import com.sport.service.web.models.coach.CoachApplication;
import com.sport.service.web.models.event.EventSubmission;
import com.sport.service.web.models.place.PlaceSubmission;

import jakarta.validation.Validation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

class CatalogSubmissionServiceTest {
    private final CatalogSubmissionRepository queue = mock(CatalogSubmissionRepository.class);
    private final SubscriberRepository users = mock(SubscriberRepository.class);
    private final PlaceRepository places = mock(PlaceRepository.class);
    private final CoachRepository profiles = mock(CoachRepository.class);
    private final CoachService coaches = mock(CoachService.class);
    private final PlaceService catalog = mock(PlaceService.class);
    private final EventService calendar = mock(EventService.class);
    private final TelegramMessageSender sender = mock(TelegramMessageSender.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final Subscriber user = Subscriber.builder().id(10L).username("trainer").build();
    private final byte[] photo = {1, 2, 3};
    private CatalogSubmissionService service;
    private CatalogSubmission pending;

    @BeforeEach
    void setup() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setTemplateMode(TemplateMode.TEXT);
        resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        var location = new LocationProperties("Europe/Moscow", 51, 39);
        service = new CatalogSubmissionService(queue, users, places, profiles, coaches,
                catalog, calendar, sender, new NotificationCreatorService(engine, location), events,
                new ObjectMapper().findAndRegisterModules(), Clock.fixed(Instant.parse("2026-01-01T22:00:00Z"), ZoneOffset.UTC), location);
        ReflectionTestUtils.setField(service, "moderator", 20L);
        ReflectionTestUtils.setField(service, "months", (short) 120);
        when(users.findLockedById(10L)).thenReturn(Optional.of(user));
        when(queue.saveAndFlush(any(CatalogSubmission.class))).thenAnswer(call -> {
            pending = call.getArgument(0);
            ReflectionTestUtils.setField(pending, "id", 1L);
            return pending;
        });
        when(queue.findLockedById(1L)).thenAnswer(call -> Optional.ofNullable(pending));
    }

    private CoachApplication form(String username, int age, String phone) {
        return new CoachApplication("Анна", username, List.of(SportType.YOGA, SportType.FITNESS), age,
                Sex.FEMALE, 7, "Институт", phone, "Йога <b>&</b>", List.of(5L), "Зал, Мира 2");
    }

    @Test
    void coachOnlyPublishedOnceAfterAuthorizedDecision() {
        var gym = Place.builder().id(5L).name("Клуб").address("Мира 1").build();
        when(places.findAllById(List.of(5L))).thenReturn(List.of(gym));
        var form = form("@Trainer", 28, "+79991234567");
        service.submitCoach(10L, form, photo);
        verify(sender).sendCatalogReview(eq(20L), eq(1L), argThat(text ->
                text.contains("Клуб — Мира 1") && text.contains("Зал, Мира 2") && text.contains("Йога, Фитнес")
                && text.contains("&lt;b&gt;&amp;&lt;/b&gt;") && text.contains("+79991234567")), eq(photo));
        assertThrows(AccessDeniedException.class, () -> service.decide(10L, 1L, null));
        verifyNoInteractions(coaches, catalog, calendar, events);
        assertTrue(service.decide(20L, 1L, null));
        verify(coaches).publishApplication(user, form, List.of(gym), photo, (short) 120);
        verify(queue).delete(pending);
        pending = null;
        assertFalse(service.decide(20L, 1L, null));
    }

    @Test
    void rejectsSpoofingAndInvalidPersonalDetails() {
        assertThrows(IllegalArgumentException.class, () -> service.submitCoach(10L, form("@other", 28, "+79991234567"), photo));
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(form("@trainer", 18, "+79991234567")).isEmpty());
            assertFalse(validator.validate(form("@trainer", 17, "+79991234567")).isEmpty());
            assertFalse(validator.validate(form("@trainer", 20, "+7 9991234567")).isEmpty());
        }
        verifyNoInteractions(sender, coaches);
    }

    @Test
    void placeRequiresPhotoAndUsesExistingPublicationPath() {
        var form = new PlaceSubmission("Зал", "Спорт", District.CENTRALNYY, null, PlaceType.GYM,
                false, "Мира 1", null, "51.65, 39.12");
        assertThrows(IllegalArgumentException.class, () -> service.submitPlace(10L, form, null));
        service.submitPlace(10L, form, photo);
        verify(sender).sendCatalogReview(eq(20L), eq(1L), contains("Мира 1"), eq(photo));
        verifyNoInteractions(catalog);
        assertTrue(service.decide(20L, 1L, null));
        verify(catalog).create(form.toPlace(photo));
    }

    @Test
    void invalidCoordinatesNeverReachModerator() {
        for (String coordinates : List.of("", " ", "51.65", "NaN, 39", "91, 39", "51, -181", "51,39,12")) {
            var form = new PlaceSubmission("Зал", "Спорт", District.CENTRALNYY, null, PlaceType.GYM,
                    false, "Мира 1", null, coordinates);
            assertThrows(IllegalArgumentException.class, () -> service.submitPlace(10L, form, photo));
        }
        verifyNoInteractions(sender, catalog, queue);
    }

    private EventSubmission event(int day) {
        return new EventSubmission("Забег", "Старт", LocalDate.of(2026, 1, day), LocalTime.of(18, 30),
                District.CENTRALNYY, "Мира 1", "Парк", null);
    }

    @Test
    void missingTimeNeverReachesModerator() {
        var form = new EventSubmission("Забег", "Старт", LocalDate.of(2026, 1, 3), null,
                District.CENTRALNYY, "Мира 1", "Парк", null);
        assertThrows(IllegalArgumentException.class, () -> service.submitEvent(10L, form));
        verifyNoInteractions(sender, calendar, queue);
    }

    @Test
    void eventIsTextOnlyAndPastDatesAreRejectedInMoscowTime() {
        assertThrows(IllegalArgumentException.class, () -> service.submitEvent(10L, event(1)));
        service.submitEvent(10L, event(2));
        assertFalse(pending.getPayload().contains("coordinates"));
        verify(sender).sendCatalogReview(eq(20L), eq(1L),
                argThat(text -> text.contains("18:30") && !text.contains("Координаты")), isNull());
        verifyNoInteractions(calendar);
        service.decide(20L, 1L, null);
        verify(calendar).publishSubmission(event(2));
    }

    @Test
    void canApprovePendingEventFromOlderClientWithoutUsingCoordinates() {
        service.submitEvent(10L, event(3));
        String oldPayload = "{\"coordinates\":\"51.65, 39.15\"," + pending.getPayload().substring(1);
        ReflectionTestUtils.setField(pending, "payload", oldPayload);
        assertTrue(service.decide(20L, 1L, null));
        verify(calendar).publishSubmission(event(3));
    }

    @Test
    void rejectionSendsPrivateReasonAndDoesNotPublish() {
        service.submitEvent(10L, event(3));
        assertTrue(service.decide(20L, 1L, "Укажите <адрес>"));
        verifyNoInteractions(coaches, catalog, calendar);
        verify(queue).delete(pending);
        verify(events).publishEvent(argThat((CatalogSubmissionService.Decision d) ->
                d.author().equals(10L) && d.text().contains("Укажите &lt;адрес&gt;") && !d.text().contains("одобрена")));
    }

    @Test
    void editNeedsOwnershipAndApprovalAndKeepsExistingPhoto() {
        var gym = Place.builder().id(5L).name("Клуб").address("Мира 1").build();
        var coach = Coach.builder().id(7L).version(2L).subscriber(user).photoUrl("coaches/7/photo.jpg").build();
        var form = form("@trainer", 28, "+79991234567");
        when(profiles.findBySubscriberId(10L)).thenReturn(Optional.of(coach));
        when(places.findAllById(List.of(5L))).thenReturn(List.of(gym));
        when(coaches.getPhoto(coach.getPhotoUrl())).thenReturn(photo);
        assertThrows(AccessDeniedException.class, () -> service.submitChanges(10L, 8L, 2L, form, photo));
        assertThrows(IllegalArgumentException.class, () -> service.submitChanges(10L, 7L, 1L, form, photo));
        service.submitChanges(10L, 7L, 2L, form, null);
        verify(sender).sendCatalogReview(eq(20L), eq(1L), contains("Изменения анкеты"), eq(photo));
        verify(coaches, org.mockito.Mockito.never()).applyChanges(any(), any(), any(), any());
        assertTrue(service.decide(20L, 1L, null));
        verify(coaches).applyChanges(coach, form, List.of(gym), null);
    }

    @Test
    void staleEditCannotOverwriteAdminChangesAndRejectionLeavesProfileAlone() {
        var coach = Coach.builder().id(7L).version(2L).subscriber(user).build();
        when(profiles.findBySubscriberId(10L)).thenReturn(Optional.of(coach));
        when(places.findAllById(List.of(5L))).thenReturn(List.of(Place.builder().id(5L).build()));
        service.submitChanges(10L, 7L, 2L, form("@trainer", 28, "+79991234567"), photo);
        coach.setVersion(3L);
        assertThrows(IllegalArgumentException.class, () -> service.decide(20L, 1L, null));
        assertTrue(service.decide(20L, 1L, "Обновите данные"));
        verifyNoInteractions(coaches);
    }
}
