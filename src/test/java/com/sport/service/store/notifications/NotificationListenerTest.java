package com.sport.service.store.notifications;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.sport.service.bot.NotificationSendResult;
import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.entities.Subscriber;
import com.sport.service.repositories.SubscriberRepository;
import com.sport.service.services.NotificationPreferenceService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

class NotificationListenerTest {
    @SuppressWarnings("unchecked")
    private final RedisTemplate<String, Object> redis = mock(RedisTemplate.class);

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, Object> values = mock(ValueOperations.class);

    private final TelegramMessageSender sender = mock(TelegramMessageSender.class);
    private final SubscriberRepository subscribers = mock(SubscriberRepository.class);
    private final NotificationDeliveryState state = mock(NotificationDeliveryState.class);
    private final NotificationListener listener =
            new NotificationListener(
                    redis, sender, new NotificationPreferenceService(subscribers), state);

    @BeforeEach
    void setup() {
        when(redis.opsForValue()).thenReturn(values);
        when(state.claim(eq("queued"), anyString())).thenReturn(true);
        when(redis.getExpire("queued", TimeUnit.MILLISECONDS))
                .thenReturn(NotificationPublisher.LIFETIME.toMillis());
        when(sender.sendNotification(eq(10L), anyString(), any()))
                .thenReturn(NotificationSendResult.sent());
    }

    @ParameterizedTest
    @EnumSource(
            value = Notification.NotificationType.class,
            names = {"WEATHER", "EVENT", "PLACE", "COACH", "JOINT_TRAINING"})
    void optingOutAlsoStopsAlreadyQueuedNotifications(Notification.NotificationType type) {
        Subscriber subscriber =
                Subscriber.builder()
                        .getEvents(false)
                        .getWeather(false)
                        .getPlaces(false)
                        .getCoaches(false)
                        .build();
        when(subscribers.findById(10L)).thenReturn(Optional.of(subscriber));
        deliver(type, null);
        verifyNoInteractions(sender);
        verify(state).acknowledge(eq("queued"), anyString());
    }

    @Test
    void adminTextAndPhotoArriveRegardlessOfPreferences() {
        deliver(Notification.NotificationType.ADMIN_TO_SUBSCRIBER, null);
        verify(sender).sendNotification(10L, "Сообщение", null);
        byte[] photo = {1};
        deliver(Notification.NotificationType.ADMIN_TO_SUBSCRIBER, photo);
        verify(sender).sendNotification(10L, "Сообщение", photo);
        verify(state, times(2)).acknowledge(eq("queued"), anyString());
        verifyNoInteractions(subscribers);
    }

    @Test
    void temporaryFailureIsDeferredWithoutDeletingPayload() {
        when(sender.sendNotification(eq(10L), anyString(), any()))
                .thenReturn(NotificationSendResult.retry());
        deliver(Notification.NotificationType.ADMIN_TO_SUBSCRIBER, null);
        verify(state)
                .defer(
                        eq("queued"),
                        anyString(),
                        eq(NotificationSendResult.DEFAULT_RETRY_DELAY),
                        eq(false));
        verify(state, never()).acknowledge(anyString(), anyString());
        verify(redis, never()).delete(anyString());
    }

    @Test
    void unexpectedFailureAlsoKeepsNotificationForRetry() {
        when(sender.sendNotification(eq(10L), anyString(), any()))
                .thenThrow(new IllegalStateException("Unavailable"));
        deliver(Notification.NotificationType.ADMIN_TO_SUBSCRIBER, null);
        verify(state)
                .defer(
                        eq("queued"),
                        anyString(),
                        eq(NotificationSendResult.DEFAULT_RETRY_DELAY),
                        eq(false));
        verify(state, never()).acknowledge(anyString(), anyString());
    }

    private void deliver(Notification.NotificationType type, byte[] photo) {
        when(values.get("queued"))
                .thenReturn(
                        Notification.builder()
                                .userId(10L)
                                .type(type)
                                .createdAtEpochMillis(System.currentTimeMillis())
                                .message("Сообщение")
                                .photo(photo)
                                .build());
        listener.deliver("queued");
    }
}
