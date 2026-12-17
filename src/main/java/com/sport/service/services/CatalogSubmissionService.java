package com.sport.service.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.configurations.LocationProperties;
import com.sport.service.dto.PlaceDto;
import com.sport.service.entities.CatalogSubmission.Kind;
import com.sport.service.entities.CatalogSubmission;
import com.sport.service.entities.Coach;
import com.sport.service.entities.Place;
import com.sport.service.entities.enums.subscriber.RoleType;
import com.sport.service.web.models.coach.CoachReview;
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

    @Transactional(readOnly = true)
    public CoachReview.Status status(Long userId) {
        return new CoachReview.Status(coaches.findBySubscriberId(userId).map(Coach::getId).orElse(null),
                submissions.existsBySubscriberIdAndKind(userId, Kind.COACH));
    }

    private Coach owned(Long userId, Long id) {
        return coaches.findBySubscriberId(userId).filter(c -> id.equals(c.getId()))
                .orElseThrow(() -> new AccessDeniedException("Only the profile owner can edit this coach"));
    }

    @Transactional(readOnly = true)
    public CoachReview.Profile editForm(Long userId, Long id) {
        return CoachReview.Profile.from(owned(userId, id));
    }

    public void submitChanges(Long userId, Long id, Long version, CoachApplication form, byte[] photo) {
        var author = author(userId);
        Coach coach = owned(userId, id);
        checkVersion(coach, version);
        if (submissions.existsBySubscriberIdAndKind(userId, Kind.COACH)) {
            throw new IllegalArgumentException("Ваша анкета уже на проверке.");
        }
        var workPlaces = resolveWorkPlaces(author, form, coach);
        var fields = messages.coachFields(form, workPlaces, months);
        fields.remove("Срок публикации, мес.");
        fields.put("Фото", photo == null ? "Без изменений" : "Новое фото");
        byte[] preview = photo == null ? coachService.getPhoto(coach.getPhotoUrl()) : photo;
        submit(author, Kind.COACH, form, preview, fields, coach, photo != null);
    }

    private void checkVersion(Coach coach, Long version) {
        if (version == null || !version.equals(coach.getVersion())) {
            throw new IllegalArgumentException("Анкета уже изменилась. Отклоните устаревшие правки или заполните форму заново.");
        }
    }

    public Long publishCoach(CoachApplication form, byte[] photo, short duration) {
        if (duration < 1 || duration > 120 || form.workPlaceIds().isEmpty() ||
                (form.otherWorkPlaces() != null && !form.otherWorkPlaces().isBlank())) {
            throw new IllegalArgumentException("Выберите зал из каталога и срок публикации от 1 до 120 месяцев.");
        }
        var matches = subscribers.findAllByUsernameIgnoreCase(form.username().substring(1));
        if (matches.size() != 1) throw new IllegalArgumentException("Проверьте Telegram тренера. Он должен сначала запустить бота.");
        Subscriber owner = author(matches.getFirst().getId());
        if (submissions.existsBySubscriberIdAndKind(owner.getId(), Kind.COACH)) {
            throw new IllegalArgumentException("У тренера уже есть заявка на проверке.");
        }
        return coachService.publishApplication(owner, form, resolveWorkPlaces(owner, form, null), photo, duration);
    }

    public Long publishPlace(PlaceSubmission form, byte[] photo) {
        var place = form.toPlace(photo);
        validatePlace(place);
        return placeService.create(place);
    }

    public void submitCoach(Long userId, CoachApplication form, byte[] photo) {
        Subscriber author = author(userId);
        if (submissions.existsBySubscriberIdAndKind(userId, Kind.COACH)) {
            throw new IllegalArgumentException("Ваша анкета уже на проверке.");
        }
        List<Place> workPlaces = resolveWorkPlaces(author, form, null);
        submit(author, Kind.COACH, form, photo, messages.coachFields(form, workPlaces, months));
    }

    private List<Place> resolveWorkPlaces(Subscriber author, CoachApplication form, Coach existing) {
        if (!form.username().substring(1).equalsIgnoreCase(author.getUsername())) {
            throw new IllegalArgumentException("Укажите свой Telegram @username. Если вы его изменили, войдите в приложение заново.");
        }
        if (existing == null && coaches.findBySubscriberId(author.getId()).isPresent()) {
            throw new IllegalArgumentException("Анкета уже существует. Откройте её для редактирования.");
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
        submit(author, kind, form, photo, fields, null, false);
    }

    private void submit(Subscriber author, Kind kind, Object form, byte[] photo, Map<String, String> fields,
                        Coach coach, boolean replacePhoto) {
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
        var request = new CatalogSubmission(author.getId(), kind, payload, photo);
        if (coach != null) request.editCoach(coach, replacePhoto);
        var pending = submissions.saveAndFlush(request);
        String text = messages.catalogReview(pending, author, fields);
        if (HtmlUtils.htmlUnescape(text).length() > 4096) {
            throw new IllegalArgumentException("Заявка слишком длинная для Telegram. Сократите описание или список мест.");
        }
        sender.sendCatalogReview(moderator, pending.getId(), text, photo);
    }

    public boolean decide(Long moderatorId, Long id, String reason) {
        if (!moderator.equals(moderatorId)) throw new AccessDeniedException("Moderator only");
        return decide(id, reason, false);
    }

    @Transactional(readOnly = true)
    public List<CoachReview> reviews() {
        return submissions.findByKindOrderById(Kind.COACH).stream().map(pending -> {
            try {
                var form = json.readValue(pending.getPayload(), CoachApplication.class);
                var original = pending.getCoachId() == null ? null : coaches.findById(pending.getCoachId())
                        .filter(c -> c.getSubscriber().getId().equals(pending.getSubscriberId()))
                        .map(CoachReview.Profile::from).orElse(null);
                return new CoachReview(pending.getId(), pending.getCoachId(), form,
                        CoachReview.locations(places.findAllById(form.workPlaceIds())), original, pending.isReplacePhoto());
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Cannot read coach submission", e);
            }
        }).toList();
    }

    @Transactional(readOnly = true)
    public byte[] reviewPhoto(Long id) {
        return submissions.findByIdAndKind(id, Kind.COACH).map(CatalogSubmission::getPhoto).orElse(null);
    }

    public boolean decideCoach(Long adminId, Long id, String reason) {
        if (subscribers.findById(adminId).filter(s -> s.getRole() == RoleType.ADMIN).isEmpty()) {
            throw new AccessDeniedException("Administrator only");
        }
        return decide(id, reason, true);
    }

    private boolean decide(Long id, String reason, boolean coachOnly) {
        var pending = submissions.findLockedById(id).orElse(null);
        if (coachOnly && pending != null && pending.getKind() != Kind.COACH) throw new AccessDeniedException("Coach submissions only");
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
                        if (pending.getCoachId() == null) {
                            coachService.publishApplication(author, form, resolveWorkPlaces(author, form, null), pending.getPhoto(), months);
                        } else {
                            Coach coach = owned(author.getId(), pending.getCoachId());
                            checkVersion(coach, pending.getCoachVersion());
                            coachService.applyChanges(coach, form, resolveWorkPlaces(author, form, coach),
                                    pending.isReplacePhoto() ? pending.getPhoto() : null);
                        }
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
