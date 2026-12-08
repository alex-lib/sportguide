package com.sport.service.services.eventimport;

import com.sport.service.repositories.EventImportMessageRepository;
import com.sport.service.services.NotificationPreferenceService;
import com.sport.service.store.notifications.Notification;
import com.sport.service.store.notifications.NotificationPublisher;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EventImportMessageDelivery {
    private final EventImportMessageRepository repository;
    private final NotificationPublisher publisher;
    private final NotificationPreferenceService preferences;

    @Transactional
    public void deliver(UUID id) {
        var pending = repository.findPendingForUpdate(id);
        if (pending.isEmpty()) return;
        var message = pending.get();
        if (preferences.isEnabled(message.getUserId(), Notification.NotificationType.EVENT)) {
            publisher.publish(
                    Notification.builder()
                            .id(message.getId())
                            .userId(message.getUserId())
                            .type(Notification.NotificationType.EVENT)
                            .message(message.getMessage())
                            .build());
        }
        message.setQueuedAt(Instant.now());
    }
}
