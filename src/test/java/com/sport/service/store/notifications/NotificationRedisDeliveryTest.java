package com.sport.service.store.notifications;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.matches;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.sport.service.bot.NotificationSendResult;
import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.configurations.RedisConfiguration;
import com.sport.service.configurations.SchedulingConfiguration;
import com.sport.service.repositories.SubscriberRepository;
import com.sport.service.services.NotificationPreferenceService;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.TaskScheduler;

import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@EnabledIfEnvironmentVariable(named = "REDIS_TEST_BINARY", matches = ".+")
class NotificationRedisDeliveryTest {
    @TempDir static Path directory;
    private static Process server;
    private static LettuceConnectionFactory factory;
    private static int port;
    private RedisTemplate<String, Object> redis;
    private StringRedisTemplate strings;
    private NotificationPublisher publisher;
    private NotificationDeliveryState state;
    private TelegramMessageSender sender;
    private NotificationPreferenceService preferences;
    private NotificationListener listener;

    @BeforeAll
    static void startRedis() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        server =
                new ProcessBuilder(
                                System.getenv("REDIS_TEST_BINARY"),
                                "--bind",
                                "127.0.0.1",
                                "--port",
                                Integer.toString(port),
                                "--save",
                                "",
                                "--appendonly",
                                "no",
                                "--dir",
                                directory.toString())
                        .redirectErrorStream(true)
                        .redirectOutput(directory.resolve("redis.log").toFile())
                        .start();
        factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", port));
        factory.afterPropertiesSet();
        factory.start();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (true) {
            try (var connection = factory.getConnection()) {
                if ("PONG".equals(connection.ping())) break;
            } catch (RuntimeException e) {
                if (System.nanoTime() >= deadline) throw e;
                Thread.sleep(25);
            }
        }
    }

    @AfterAll
    static void stopRedis() throws Exception {
        if (factory != null) factory.destroy();
        if (server != null) {
            server.destroy();
            if (!server.waitFor(5, TimeUnit.SECONDS)) server.destroyForcibly();
        }
    }

    @BeforeEach
    void setup() {
        redis = new RedisConfiguration().notificationRedisTemplate(factory);
        redis.execute(
                (RedisCallback<Void>)
                        connection -> {
                            connection.serverCommands().flushDb();
                            return null;
                        });
        strings = new StringRedisTemplate(factory);
        publisher = new NotificationPublisher(redis);
        state = new NotificationDeliveryState(strings);
        sender = mock(TelegramMessageSender.class);
        when(sender.sendNotification(anyLong(), anyString(), any()))
                .thenReturn(NotificationSendResult.sent());
        preferences = new NotificationPreferenceService(mock(SubscriberRepository.class));
        listener = new NotificationListener(redis, sender, preferences, state);
    }

    @Test
    void publicationSetsFiveHourTtlAndRepublicationDoesNotExtendIt() {
        Notification notification = notification();
        publisher.publish(notification);
        String key = key(notification);
        assertTrue(ttl(key) <= Duration.ofHours(5).toMillis());
        assertTrue(ttl(key) > Duration.ofHours(5).minusSeconds(10).toMillis());
        redis.expire(key, Duration.ofMinutes(10));
        publisher.publish(notification);
        assertTrue(ttl(key) <= Duration.ofMinutes(10).toMillis());
        assertNotNull(((Notification) redis.opsForValue().get(key)).getCreatedAtEpochMillis());
    }

    @Test
    void retrySurvivesNewListenerAndDoesNotResetPayloadTtl() {
        Notification notification = notification();
        publisher.publish(notification);
        String key = key(notification);
        when(sender.sendNotification(anyLong(), anyString(), any()))
                .thenReturn(NotificationSendResult.retry(), NotificationSendResult.sent());
        long originalTtl = ttl(key);
        listener.deliver(key);
        assertTrue(Boolean.TRUE.equals(redis.hasKey(key)));
        assertTrue(ttl(key) <= originalTtl);
        NotificationListener restarted =
                new NotificationListener(
                        redis,
                        sender,
                        preferences,
                        new NotificationDeliveryState(new StringRedisTemplate(factory)));
        recovery(restarted).continueToSendInterruptedNotifications();
        verify(sender, times(1)).sendNotification(anyLong(), anyString(), any());
        assertTrue(strings.getExpire(lockKey(key), TimeUnit.SECONDS) > 0);
        strings.delete(
                lockKey(key)); // Simulate expiration of the retry delay without a one-minute test
        // sleep.
        recovery(restarted).continueToSendInterruptedNotifications();
        verify(sender, times(2)).sendNotification(anyLong(), anyString(), any());
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
    }

    @Test
    void rateLimitPersistsCooldownAndSuppressesOtherNotifications() {
        Notification first = notification();
        Notification second = notification();
        publisher.publish(first);
        publisher.publish(second);
        when(sender.sendNotification(anyLong(), anyString(), any()))
                .thenReturn(NotificationSendResult.rateLimited(120));
        listener.deliver(key(first));
        assertTrue(
                strings.getExpire("notification-delivery:telegram-cooldown", TimeUnit.SECONDS)
                        >= 118);
        long before = ttl(key(first));
        new NotificationListener(redis, sender, preferences, new NotificationDeliveryState(strings))
                .deliver(key(second));
        listener.deliver(key(first));
        verify(sender, times(1)).sendNotification(anyLong(), anyString(), any());
        assertTrue(ttl(key(first)) <= before);
        assertTrue(Boolean.TRUE.equals(redis.hasKey(key(second))));
    }

    @Test
    void permanentFailureKeepsRecordUntilExpiryWithoutRepeatedRequests() {
        Notification notification = notification();
        publisher.publish(notification);
        when(sender.sendNotification(anyLong(), anyString(), any()))
                .thenReturn(NotificationSendResult.permanentFailure());
        String key = key(notification);
        listener.deliver(key);
        listener.deliver(key);
        verify(sender, times(1)).sendNotification(anyLong(), anyString(), any());
        assertTrue(Boolean.TRUE.equals(redis.hasKey(key)));
        assertTrue(
                strings.getExpire(lockKey(key), TimeUnit.SECONDS)
                        > Duration.ofHours(4).toSeconds());
    }

    @Test
    void legacyNotificationsOlderThanFiveHoursAreDiscarded() {
        Notification legacy = notification();
        String key = key(legacy);
        redis.opsForValue().set(key, legacy, Duration.ofHours(18));
        listener.deliver(key);
        verifyNoInteractions(sender);
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
    }

    @Test
    void freshLegacyNotificationCanBeRecovered() {
        Notification legacy = notification();
        String key = key(legacy);
        redis.opsForValue().set(key, legacy, Duration.ofHours(23));
        recovery(listener).continueToSendInterruptedNotifications();
        verify(sender).sendNotification(10L, "Текст", null);
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
    }

    @Test
    void expiredMessageIsNotRecreatedAfterFailedSend() {
        Notification notification = notification();
        publisher.publish(notification);
        String key = key(notification);
        when(sender.sendNotification(anyLong(), anyString(), any()))
                .thenAnswer(
                        call -> {
                            redis.delete(key);
                            return NotificationSendResult.retry();
                        });
        listener.deliver(key);
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
        assertFalse(Boolean.TRUE.equals(strings.hasKey(lockKey(key))));
        listener.deliver(key);
        verify(sender, times(1)).sendNotification(anyLong(), anyString(), any());
    }

    @Test
    void oldProducerObjectCannotPublishBeyondFiveHours() {
        Notification notification = notification();
        notification.setCreatedAtEpochMillis(
                System.currentTimeMillis() - Duration.ofHours(6).toMillis());
        publisher.publish(notification);
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key(notification))));
    }

    @Test
    void concurrentWorkersCannotSendTheSameNotification() throws Exception {
        Notification notification = notification();
        publisher.publish(notification);
        String key = key(notification);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(sender.sendNotification(anyLong(), anyString(), any()))
                .thenAnswer(
                        call -> {
                            entered.countDown();
                            assertTrue(release.await(5, TimeUnit.SECONDS));
                            return NotificationSendResult.sent();
                        });
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> listener.deliver(key));
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                var second =
                        workers.submit(
                                () ->
                                        new NotificationListener(
                                                        redis,
                                                        sender,
                                                        preferences,
                                                        new NotificationDeliveryState(strings))
                                                .deliver(key));
                second.get(5, TimeUnit.SECONDS);
            } finally {
                release.countDown();
            }
            first.get(5, TimeUnit.SECONDS);
        }
        verify(sender, times(1)).sendNotification(anyLong(), anyString(), any());
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
    }

    @Test
    void obsoleteWorkerCannotAcknowledgeAReclaimedMessage() {
        Notification notification = notification();
        publisher.publish(notification);
        String key = key(notification);
        assertTrue(state.claim(key, "first"));
        assertFalse(state.claim(key, "second"));
        strings.delete(lockKey(key)); // Simulate expired lease after a crashed worker.
        assertTrue(state.claim(key, "second"));
        state.acknowledge(key, "first");
        assertTrue(Boolean.TRUE.equals(redis.hasKey(key)));
        state.acknowledge(key, "second");
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
    }

    @Test
    void pubSubSignalUsesTheSameDeliveryPath() {
        Notification notification = notification();
        publisher.publish(notification);
        var signal = mock(org.springframework.data.redis.connection.Message.class);
        when(signal.getChannel())
                .thenReturn("notification:admin_to_subscriber".getBytes(StandardCharsets.UTF_8));
        when(signal.getBody()).thenReturn("10".getBytes(StandardCharsets.UTF_8));
        listener.onMessage(signal, null);
        verify(sender).sendNotification(10L, "Текст", null);
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key(notification))));
    }

    @Test
    void storedMessageIsRecoveredEvenIfPubSubSignalFails() {
        RedisTemplate<String, Object> failingPublisher = spy(redis);
        doThrow(new IllegalStateException("Signal unavailable"))
                .when(failingPublisher)
                .convertAndSend(anyString(), any());
        Notification notification = notification();
        assertThrows(
                IllegalStateException.class,
                () -> new NotificationPublisher(failingPublisher).publish(notification));
        assertTrue(Boolean.TRUE.equals(redis.hasKey(key(notification))));
        recovery(listener).continueToSendInterruptedNotifications();
        verify(sender).sendNotification(10L, "Текст", null);
        assertFalse(Boolean.TRUE.equals(redis.hasKey(key(notification))));
    }

    @Test
    void notificationBeansCanStartWithDedicatedSchedulersAndCorrectTemplate() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(
                    LettuceConnectionFactory.class,
                    () ->
                            new LettuceConnectionFactory(
                                    new RedisStandaloneConfiguration("127.0.0.1", port)));
            context.registerBean(
                    StringRedisTemplate.class,
                    () -> new StringRedisTemplate(context.getBean(LettuceConnectionFactory.class)));
            context.registerBean(TelegramMessageSender.class, () -> sender);
            context.registerBean(NotificationPreferenceService.class, () -> preferences);
            context.register(
                    RedisConfiguration.class,
                    SchedulingConfiguration.class,
                    NotificationListener.class,
                    NotificationPublisher.class,
                    NotificationSendingRecovery.class,
                    NotificationDeliveryState.class);
            context.refresh();
            assertNotSame(
                    context.getBean("botCommandSessionRedisTemplate"),
                    context.getBean("notificationRedisTemplate"));
            assertSame(
                    context.getBean("botCommandSessionRedisTemplate"),
                    context.getBean(RedisTemplate.class));
            assertNotSame(
                    context.getBean("taskScheduler"),
                    context.getBean("notificationRetryScheduler"));
            assertNotNull(context.getBean(NotificationSendingRecovery.class));
        }
    }

    private NotificationSendingRecovery recovery(NotificationListener target) {
        return new NotificationSendingRecovery(redis, target, mock(TaskScheduler.class));
    }

    private Notification notification() {
        return Notification.builder()
                .id(UUID.randomUUID())
                .userId(10L)
                .type(Notification.NotificationType.ADMIN_TO_SUBSCRIBER)
                .message("Текст")
                .build();
    }

    private String key(Notification notification) {
        return "notification:"
                + notification.getType().name().toLowerCase(Locale.ROOT)
                + ":10:"
                + notification.getId();
    }

    private String lockKey(String key) {
        return "notification-delivery:" + key;
    }

    private long ttl(String key) {
        return redis.getExpire(key, TimeUnit.MILLISECONDS);
    }
}
