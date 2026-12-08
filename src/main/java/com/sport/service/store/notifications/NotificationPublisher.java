package com.sport.service.store.notifications;

import com.sport.service.constants.Constants;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class NotificationPublisher {
    public static final Duration LIFETIME = Duration.ofHours(5);
    private final RedisTemplate<String, Object> notificationRedisTemplate;

    public NotificationPublisher(
            @Qualifier("notificationRedisTemplate")
                    RedisTemplate<String, Object> notificationRedisTemplate) {
        this.notificationRedisTemplate = notificationRedisTemplate;
    }

    public void publish(Notification notification) {
        String topic = getTopic(notification.getType());
        if (notification.getId() == null) notification.setId(UUID.randomUUID());
        String key = buildKey(notification);
        if (notification.getCreatedAtEpochMillis() == null) {
            notification.setCreatedAtEpochMillis(System.currentTimeMillis());
        }
        Duration remaining =
                Duration.ofMillis(
                        notification.getCreatedAtEpochMillis()
                                + LIFETIME.toMillis()
                                - System.currentTimeMillis());
        if (remaining.isZero() || remaining.isNegative()) return;
        // An existing queued copy keeps its original expiry when a producer retries publication.
        notificationRedisTemplate.opsForValue().setIfAbsent(key, notification, remaining);
        notificationRedisTemplate.convertAndSend(topic, notification.getUserId());
    }

    public void publishToUsers(List<Long> userIds, Notification template) {
        for (Long userId : userIds) {
            Notification userNotification =
                    Notification.builder()
                            .id(UUID.randomUUID())
                            .userId(userId)
                            .type(template.getType())
                            .message(template.getMessage())
                            .photo(template.getPhoto())
                            .build();
            publish(userNotification);
        }
    }

    private String getTopic(Notification.NotificationType type) {
        return switch (type) {
            case EVENT -> Constants.EVENT_CHANNEL_NAME;
            case WEATHER -> Constants.WEATHER_CHANNEL_NAME;
            case PLACE -> Constants.PLACE_CHANNEL_NAME;
            case COACH -> Constants.COACH_CHANNEL_NAME;
            case JOINT_TRAINING -> Constants.JOINT_TRAINING_CHANNEL_NAME;
            case ADMIN_TO_SUBSCRIBER -> Constants.ADMIN_TO_SUBSCRIBER_CHANNEL_NAME;
            case SUBSCRIBER_TO_ADMIN -> Constants.SUBSCRIBER_TO_ADMIN_CHANNEL_NAME;
            case ADMIN_ALERT -> Constants.ADMIN_ALERT_CHANNEL_NAME;
        };
    }

    private String buildKey(Notification notification) {
        return String.format(
                Constants.KEY_OF_CHANNEL_NAME + "%s:%d:%s",
                notification.getType().name().toLowerCase(Locale.ROOT),
                notification.getUserId(),
                notification.getId());
    }
}
