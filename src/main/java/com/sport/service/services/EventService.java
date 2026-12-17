package com.sport.service.services;

import com.sport.service.configurations.LocationProperties;
import com.sport.service.dto.EventDto;
import com.sport.service.entities.Event;
import com.sport.service.entities.enums.common.District;
import com.sport.service.mappers.event.EventMapper;
import com.sport.service.repositories.EventRepository;
import com.sport.service.store.notifications.Notification;
import com.sport.service.web.models.event.EventSubmission;
import com.sport.service.web.models.event.EventUpdateRequest;
import com.sport.service.web.models.event.EventUpdateResponse;
import com.sport.service.web.models.event.ListEventResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;

@Service
@EnableScheduling
@RequiredArgsConstructor
public class EventService {
    private final EventRepository eventRepository;
    private final NotificationCreatorService notificationCreatorService;
    private final ApplicationEventPublisher events;
    private final EventMapper eventMapper;
    private final Clock clock;
    private final LocationProperties locationProperties;

    @Transactional(readOnly = true)
    public EventUpdateResponse getForEditing(Long id) {
        return EventUpdateResponse.from(requiredEvent(id));
    }

    @Transactional
    public EventUpdateResponse updateEvent(Long id, EventUpdateRequest request) {
        Event event = requiredEvent(id);
        if (!Objects.equals(event.getVersion(), request.version())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Событие уже изменилось. Обновите данные и повторите сохранение.");
        }
        event.setName(request.name().strip());
        event.setDescription(request.description().strip());
        event.setDate(request.date());
        event.setTime(request.time());
        event.setDistrict(request.district());
        event.setAddress(request.address().strip());
        event.setPlaceName(request.placeName().strip());
        event.setLink(
                request.link() == null || request.link().isBlank() ? null : request.link().strip());
        eventRepository.flush();
        return EventUpdateResponse.from(event);
    }

    private Event requiredEvent(Long id) {
        return eventRepository
                .findById(id)
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "Событие не найдено"));
    }

    public List<Event> findAllEvents() {
        return eventRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Event> findUpcomingEvents(int limit) {
        var now =
                ZonedDateTime.now(clock.withZone(ZoneId.of(locationProperties.timeZone())))
                        .toLocalDateTime();
        return eventRepository.findUpcoming(
                now.toLocalDate(), now.toLocalTime(), PageRequest.of(0, limit));
    }

    public ListEventResponse findAllEventsWithFilter(
            String districtStr, String dateStr, String search) {
        return findAllEventsWithFilter(districtStr, dateStr, search, Pageable.unpaged());
    }

    @Transactional(readOnly = true)
    public ListEventResponse findAllEventsWithFilter(String districtStr, String dateStr, String search, Pageable pageable) {
        LocalDate date = null;

        District district;
        if (districtStr == null || districtStr.isEmpty() || districtStr.equals("ALL_DISTRICTS")) {
            district = null;
        } else {
            district = District.valueOf(districtStr);
        }

        if (dateStr != null && !dateStr.isEmpty()) {
            date = LocalDate.parse(dateStr);
        }

        var now = ZonedDateTime.now(clock.withZone(ZoneId.of(locationProperties.timeZone())));
        var result = eventRepository.findWithFilters(district, date, search, pageable.isPaged() ? now.toLocalDate() : null,
                now.toLocalTime(), pageable);
        var response = eventMapper.listEventToListEventResponse(result.getContent());
        if (pageable.isPaged()) response.setPagination(result);
        return response;
    }

    @Transactional
    public void createEvent(EventDto dto) {
        Event event = eventMapper.eventDtoToEvent(dto);
        saveAndAnnounce(event);
    }

    @Transactional
    public int createEventsFromText(List<EventDto> drafts) {
        List<Event> candidates = drafts.stream().map(eventMapper::eventDtoToEvent).toList();
        int created = 0;
        for (Event event : candidates) {
            if (eventRepository.existsByNameIgnoreCaseAndDateAndTimeAndPlaceNameIgnoreCase(
                    event.getName(), event.getDate(), event.getTime(), event.getPlaceName()))
                continue;
            saveAndAnnounce(event);
            created++;
        }
        return created;
    }

    @Transactional
    public void deleteEvent(Long id) {
        eventRepository.delete(requiredEvent(id));
    }

    @Transactional
    public Long publishSubmission(EventSubmission request) {
        var now = ZonedDateTime.now(clock.withZone(ZoneId.of(locationProperties.timeZone())));
        if (request.date().atTime(request.time()).isBefore(now.toLocalDateTime())) {
            throw new IllegalArgumentException("Дата или время события уже прошли.");
        }
        Event event = Event.builder()
                .name(request.name().strip())
                .description(request.description().strip())
                .date(request.date())
                .time(request.time())
                .placeName(request.placeName().strip())
                .district(request.district())
                .address(request.address().strip())
                .link(request.link() == null || request.link().isBlank() ? null : request.link().strip())
                .build();
        if (eventRepository.existsByNameIgnoreCaseAndDateAndTimeAndPlaceNameIgnoreCase(
                event.getName(), event.getDate(), event.getTime(), event.getPlaceName())) {
            throw new IllegalArgumentException("Это событие уже есть в афише.");
        }
        saveAndAnnounce(event);
        return event.getId();
    }

    private void saveAndAnnounce(Event event) {
        eventRepository.save(event);
        String notification = notificationCreatorService.createEventNotification(event);
        events.publishEvent(
                Notification.builder()
                        .type(Notification.NotificationType.EVENT)
                        .message(notification)
                        .build());
    }

    @Transactional
    public void deleteEventByName(String eventName) {
        List<Event> events = eventRepository.findAllByName(eventName);
        if (!events.isEmpty()) {
            eventRepository.deleteAll(events);
        }
    }

    @Transactional
    @Scheduled(cron = "${app.scheduling.event-cleanup-cron}", zone = "${app.location.time-zone}")
    public void deleteEventByExpiredDate() {
        ZonedDateTime now = ZonedDateTime.now(ZoneId.of(locationProperties.timeZone()));
        eventRepository.deleteByDateAndTimeBefore(now.toLocalDate(), now.toLocalTime());
    }

    public boolean existsEventByName(String name) {
        return eventRepository.existsByName(name);
    }
}
