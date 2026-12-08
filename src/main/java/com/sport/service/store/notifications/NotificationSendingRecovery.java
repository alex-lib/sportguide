package com.sport.service.store.notifications;

import com.sport.service.constants.Constants;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@Slf4j
public class NotificationSendingRecovery {
    private final RedisTemplate<String, Object> notificationRedisTemplate;
    private final NotificationListener listener;
    private final TaskScheduler scheduler;

    public NotificationSendingRecovery(
            @Qualifier("notificationRedisTemplate")
                    RedisTemplate<String, Object> notificationRedisTemplate,
            NotificationListener listener,
            @Qualifier("notificationRetryScheduler") TaskScheduler scheduler) {
        this.notificationRedisTemplate = notificationRedisTemplate;
        this.listener = listener;
        this.scheduler = scheduler;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverAfterStartup() {
        scheduler.schedule(this::continueToSendInterruptedNotifications, Instant.now());
    }

    @Scheduled(
            fixedDelayString = "${app.scheduling.notification-retry-delay-ms}",
            initialDelayString = "${app.scheduling.notification-retry-initial-delay-ms}",
            scheduler = "notificationRetryScheduler")
    public void continueToSendInterruptedNotifications() {
        try (var keys =
                notificationRedisTemplate.scan(
                        ScanOptions.scanOptions()
                                .match(Constants.KEY_OF_CHANNEL_NAME + "*:*:*")
                                .count(100)
                                .build())) {
            keys.forEachRemaining(listener::deliver);
        } catch (RuntimeException e) {
            log.error("Notification recovery failed; next scheduled pass will retry", e);
        }
    }
}
