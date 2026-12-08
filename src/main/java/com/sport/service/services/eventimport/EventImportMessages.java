package com.sport.service.services.eventimport;

import com.sport.service.entities.Event;
import com.sport.service.entities.EventImportMessage;
import com.sport.service.repositories.EventImportMessageRepository;
import com.sport.service.services.NotificationCreatorService;
import com.sport.service.services.NotificationPreferenceService;
import com.sport.service.store.notifications.Notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EventImportMessages {
    private final EventImportMessageRepository repository;
    private final NotificationCreatorService creator;
    private final NotificationPreferenceService preferences;
    private final EventImportMessageDelivery delivery;

    @Transactional
    public void queue(Event event, String prefix) {
        String message = prefix + creator.createEventNotification(event);
        var pending =
                preferences.recipients(Notification.NotificationType.EVENT).stream()
                        .map(userId -> new EventImportMessage(event.getId(), userId, message))
                        .toList();
        repository.saveAll(pending);
    }

    @Transactional
    public void replacePending(Event event, String prefix) {
        repository.deletePendingByEventId(event.getId());
        queue(event, prefix);
    }

    public void sendPending() {
        var ids = repository.findPendingIds(PageRequest.of(0, 500));
        for (UUID id : ids) {
            try {
                delivery.deliver(id);
            } catch (RuntimeException e) {
                log.error("Cannot queue event notification {}; will retry", id, e);
            }
        }
    }
}
