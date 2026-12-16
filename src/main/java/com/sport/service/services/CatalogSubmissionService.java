package com.sport.service.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.configurations.LocationProperties;
import com.sport.service.dto.PlaceDto;
import com.sport.service.entities.CatalogSubmission.Kind;
import com.sport.service.entities.CatalogSubmission;
import com.sport.service.entities.Place;
import com.sport.service.entities.Subscriber;
import com.sport.service.repositories.CatalogSubmissionRepository;
import com.sport.service.repositories.CoachRepository;
import com.sport.service.repositories.PlaceRepository;
import com.sport.service.repositories.SubscriberRepository;
import com.sport.service.web.models.coach.CoachApplication;
import com.sport.service.web.models.event.EventSubmission;
import com.sport.service.web.models.place.PlaceSubmission;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import java.time.Clock;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional
public class CatalogSubmissionService {
    private final CatalogSubmissionRepository submissions;
    private final SubscriberRepository subscribers;
    private final PlaceRepository places;
    private final CoachRepository coaches;
    private final CoachService coachService;
    private final PlaceService placeService;
    private final EventService eventService;
    private final TelegramMessageSender sender;
    private final NotificationCreatorService messages;
    private final ApplicationEventPublisher events;
    private final ObjectMapper json;
    private final Clock clock;
    private final LocationProperties location;

    @Value("${telegram.secondAdminId}")
    private Long moderator;

    @Value("${app.coach-publication-months:120}")
    private short months;

    public void submitCoach(Long userId, CoachApplication form, byte[] photo) {
        Subscriber author = author(userId);
        if (submissions.existsBySubscriberIdAndKind(userId, Kind.COACH)) {
            throw new IllegalArgumentException("Ваша анкета уже на проверке.");
        }
        List<Place> workPlaces = resolveWorkPlaces(author, form);
        submit(author, Kind.COACH, form, photo, messages.coachFields(form, workPlaces, months));
    }

    private List<Place> resolveWorkPlaces(Subscriber author, CoachApplication form) {
        if (!form.username().substring(1).equalsIgnoreCase(author.getUsername())) {
            throw new IllegalArgumentException("Укажите свой Telegram @username. Если вы его изменили, войдите в приложение заново.");
        }
        if (coaches.findBySubscriberId(author.getId()).isPresent()) {
            throw new IllegalArgumentException("Анкета уже существует. Для изменения свяжитесь с администратором.");
        }
        List<Place> result = places.findAllById(form.workPlaceIds());
        if (result.size() != form.workPlaceIds().size()) {
            throw new IllegalArgumentException("Одно из мест работы удалено. Укажите его вручную.");
        }
        return result;
    }

    public void submitPlace(Long userId, PlaceSubmission form, byte[] photo) {
        validatePlace(form.toPlace(photo));
        submit(author(userId), Kind.PLACE, form, photo, messages.placeFields(form));
    }

    private void validatePlace(PlaceDto place) {
        if (!place.isDistrictValid() || !place.isLocationValid()) {
            throw new IllegalArgumentException("Проверьте район, ссылку и координаты места.");
        }
    }

    public void submitEvent(Long userId, EventSubmission form) {
        validateSchedule(form);
        submit(author(userId), Kind.EVENT, form, null, messages.eventFields(form));
    }

    private void validateSchedule(EventSubmission form) {
        if (form.time() == null) throw new IllegalArgumentException("Укажите время события.");
        var now = LocalDateTime.now(clock.withZone(ZoneId.of(location.timeZone())));
        if (form.date().atTime(form.time()).isBefore(now)) {
            throw new IllegalArgumentException("Дата или время события уже прошли.");
        }
    }

    private Subscriber author(Long id) {
        return subscribers.findLockedById(id)
                .orElseThrow(() -> new IllegalArgumentException("Откройте приложение через Telegram."));
    }

    private void submit(Subscriber author, Kind kind, Object form, byte[] photo, Map<String, String> fields) {
        if (kind != Kind.EVENT && (photo == null || photo.length == 0)) {
            throw new IllegalArgumentException("Добавьте фото.");
        }
        String payload;
        try {
            payload = json.writeValueAsString(form);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize catalog submission", e);
        }
        if (submissions.existsBySubscriberIdAndKindAndPayload(author.getId(), kind, payload)) {
            throw new IllegalArgumentException("Такая заявка уже на проверке.");
        }
        var pending = submissions.saveAndFlush(new CatalogSubmission(author.getId(), kind, payload, photo));
        String text = messages.catalogReview(pending, author, fields);
        if (HtmlUtils.htmlUnescape(text).length() > 4096) {
            throw new IllegalArgumentException("Заявка слишком длинная для Telegram. Сократите описание или список мест.");
        }
        sender.sendCatalogReview(moderator, pending.getId(), text, photo);
    }

    public boolean decide(Long moderatorId, Long id, String reason) {
        if (!moderator.equals(moderatorId)) throw new AccessDeniedException("Moderator only");
        var pending = submissions.findLockedById(id).orElse(null);
        if (pending == null) return false;
        if (reason != null && (reason.isBlank() || reason.length() > 1000)) {
            throw new IllegalArgumentException("Укажите причину отказа до 1000 символов.");
        }
        String name;
        try {
            String payload = pending.getPayload();
            switch (pending.getKind()) {
                case COACH -> {
                    var form = json.readValue(payload, CoachApplication.class);
                    name = form.name();
                    if (reason == null) {
                        Subscriber author = author(pending.getSubscriberId());
                        coachService.publishApplication(author, form, resolveWorkPlaces(author, form), pending.getPhoto(), months);
                    }
                }
                case PLACE -> {
                    var form = json.readValue(payload, PlaceSubmission.class);
                    name = form.name();
                    if (reason == null) {
                        var place = form.toPlace(pending.getPhoto());
                        validatePlace(place);
                        placeService.create(place);
                    }
                }
                case EVENT -> {
                    var form = json.readValue(payload, EventSubmission.class);
                    name = form.name();
                    if (reason == null) {
                        validateSchedule(form);
                        eventService.publishSubmission(form);
                    }
                }
                default -> throw new IllegalStateException("Unsupported submission");
            }
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read catalog submission", e);
        }
        submissions.delete(pending);
        events.publishEvent(new Decision(pending.getSubscriberId(), messages.catalogDecision(id, name, reason)));
        return true;
    }

    public record Decision(Long author, String text) {}
}
