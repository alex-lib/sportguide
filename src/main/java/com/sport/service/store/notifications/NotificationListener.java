package com.sport.service.store.notifications;

import com.sport.service.bot.NotificationSendResult;
import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.services.NotificationPreferenceService;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class NotificationListener implements MessageListener {
    private final RedisTemplate<String, Object> notificationRedisTemplate;
    private final TelegramMessageSender telegramMessageSender;
    private final NotificationPreferenceService preferences;
    private final NotificationDeliveryState deliveryState;

    public NotificationListener(
            @Qualifier("notificationRedisTemplate")
                    RedisTemplate<String, Object> notificationRedisTemplate,
            TelegramMessageSender telegramMessageSender,
            NotificationPreferenceService preferences,
            NotificationDeliveryState deliveryState) {
        this.notificationRedisTemplate = notificationRedisTemplate;
        this.telegramMessageSender = telegramMessageSender;
        this.preferences = preferences;
        this.deliveryState = deliveryState;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
            Long userId = Long.valueOf(new String(message.getBody(), StandardCharsets.UTF_8));
            String keyPattern = String.format("%s:%d:*", channel, userId);
            try (var keys =
                    notificationRedisTemplate.scan(
                            ScanOptions.scanOptions().match(keyPattern).count(100).build())) {
                keys.forEachRemaining(this::deliver);
            }
        } catch (RuntimeException e) {
            log.error("Cannot process notification signal; scheduled recovery will retry", e);
        }
    }

    public void deliver(String key) {
        String owner = UUID.randomUUID().toString();
        try {
            if (!deliveryState.claim(key, owner)) return;
            try {
                Notification notification =
                        (Notification) notificationRedisTemplate.opsForValue().get(key);
                if (notification == null) {
                    deliveryState.acknowledge(key, owner);
                    return;
                }
                long remaining = remainingLifetime(key, notification);
                if (remaining <= 0
                        || !preferences.isEnabled(
                                notification.getUserId(), notification.getType())) {
                    deliveryState.acknowledge(key, owner);
                    return;
                }
                NotificationSendResult result =
                        telegramMessageSender.sendNotification(
                                notification.getUserId(),
                                notification.getMessage(),
                                notification.getPhoto());
                switch (result.status()) {
                    case SENT -> deliveryState.acknowledge(key, owner);
                    case RETRY, RATE_LIMITED ->
                            deliveryState.defer(
                                    key,
                                    owner,
                                    result.retryAfter(),
                                    result.status() == NotificationSendResult.Status.RATE_LIMITED);
                    case PERMANENT_FAILURE ->
                            deliveryState.defer(key, owner, Duration.ofMillis(remaining), false);
                }
            } catch (RuntimeException e) {
                deliveryState.defer(key, owner, NotificationSendResult.DEFAULT_RETRY_DELAY, false);
                log.error("Cannot deliver notification {}; keeping it until expiry", key, e);
            }
        } catch (RuntimeException e) {
            log.error(
                    "Cannot access notification state for {}; scheduled recovery will retry",
                    key,
                    e);
        }
    }

    private long remainingLifetime(String key, Notification notification) {
        Long ttl = notificationRedisTemplate.getExpire(key, TimeUnit.MILLISECONDS);
        if (ttl == null || ttl <= 0) return 0;
        if (notification.getCreatedAtEpochMillis() == null) {
            return ttl - Duration.ofHours(24).minus(NotificationPublisher.LIFETIME).toMillis();
        }
        return Math.min(
                ttl,
                notification.getCreatedAtEpochMillis()
                        + NotificationPublisher.LIFETIME.toMillis()
                        - System.currentTimeMillis());
    }
}
