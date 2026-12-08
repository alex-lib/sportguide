package com.sport.service.services.eventimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.sport.service.entities.Event;
import com.sport.service.entities.EventImportMessage;
import com.sport.service.repositories.EventImportMessageRepository;
import com.sport.service.services.NotificationCreatorService;
import com.sport.service.services.NotificationPreferenceService;
import com.sport.service.store.notifications.Notification;
import com.sport.service.store.notifications.NotificationPublisher;

import jakarta.persistence.EntityManagerFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

// Only a disposable local database is accepted; never starts the application or its bot.
@EnabledIfEnvironmentVariable(
        named = "EVENT_IMPORT_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/event_import_test")
class EventImportMessageJpaTest {
    private static final String SCHEMA =
            "message_test_" + UUID.randomUUID().toString().replace("-", "");
    private static JdbcTemplate jdbc;
    private static LocalContainerEntityManagerFactoryBean factoryBean;
    private static EventImportMessageRepository repository;
    private static TransactionTemplate transactions;
    private final NotificationPublisher publisher = mock(NotificationPublisher.class);
    private final NotificationPreferenceService preferences =
            mock(NotificationPreferenceService.class);
    private final NotificationCreatorService creator = mock(NotificationCreatorService.class);
    private EventImportMessageDelivery delivery;

    @BeforeAll
    static void startJpa() throws Exception {
        String url = System.getenv("EVENT_IMPORT_TEST_JDBC_URL");
        var dataSource =
                new DriverManagerDataSource(url + "?currentSchema=" + SCHEMA, "test_user", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE SCHEMA " + SCHEMA);
        // Use the existing production migration, including its UUID and timestamptz columns.
        String migration =
                new ClassPathResource("db/migration/V1.0.5__event_import_and_editing.sql")
                        .getContentAsString(StandardCharsets.UTF_8);
        String table =
                migration.substring(
                        migration.indexOf("CREATE TABLE app_schema.event_import_messages"),
                        migration.indexOf("CREATE TABLE app_schema.event_import_source_checks"));
        jdbc.execute(table.replace("app_schema.", SCHEMA + "."));
        factoryBean = new LocalContainerEntityManagerFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setManagedTypes(PersistenceManagedTypes.of(EventImportMessage.class.getName()));
        factoryBean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factoryBean.setJpaPropertyMap(
                Map.of("hibernate.default_schema", SCHEMA, "hibernate.hbm2ddl.auto", "validate"));
        factoryBean.afterPropertiesSet();
        EntityManagerFactory factory = factoryBean.getObject();
        repository =
                new JpaRepositoryFactory(
                                SharedEntityManagerCreator.createSharedEntityManager(factory))
                        .getRepository(EventImportMessageRepository.class);
        transactions = new TransactionTemplate(new JpaTransactionManager(factory));
    }

    @AfterAll
    static void stopJpa() {
        if (factoryBean != null) factoryBean.destroy();
        if (jdbc != null) jdbc.execute("DROP SCHEMA " + SCHEMA + " CASCADE");
    }

    @BeforeEach
    void clearMessages() {
        jdbc.execute("TRUNCATE event_import_messages");
        delivery = new EventImportMessageDelivery(repository, publisher, preferences);
        when(preferences.isEnabled(10L, Notification.NotificationType.EVENT)).thenReturn(true);
    }

    @Test
    void keepsDatabaseTimestampAndLimitsOrderedSelectionTo500PendingIds() {
        List<EventImportMessage> batch = new ArrayList<>();
        for (int i = 0; i < 501; i++) batch.add(new EventImportMessage(3L, 10L, "Матч " + i));
        transactions.executeWithoutResult(status -> repository.saveAll(batch));
        UUID first = batch.getFirst().getId();
        assertThat(first).isNotNull();
        jdbc.update(
                "UPDATE event_import_messages SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.parse("2020-01-01T00:00:00Z")),
                first);
        var ids = transactions.execute(status -> repository.findPendingIds(PageRequest.of(0, 500)));
        assertThat(ids).hasSize(500).startsWith(first);
        var stored = transactions.execute(status -> repository.findById(first).orElseThrow());
        assertThat(stored.getCreatedAt()).isEqualTo(Instant.parse("2020-01-01T00:00:00Z"));
        assertThat(stored.getMessage()).isEqualTo("Матч 0");
    }

    @Test
    void failedRedisPublishRemainsPendingAndSuccessfulRetryKeepsSameNotificationId() {
        UUID id = insert(3L, "Матч");
        doThrow(new IllegalStateException("Redis unavailable"))
                .when(publisher)
                .publish(any(Notification.class));
        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> delivery.deliver(id)))
                .hasMessage("Redis unavailable");
        assertThat(queuedAt(id)).isNull();
        reset(publisher);
        transactions.executeWithoutResult(status -> delivery.deliver(id));
        assertThat(queuedAt(id)).isNotNull();
        transactions.executeWithoutResult(status -> delivery.deliver(id));
        ArgumentCaptor<Notification> notification = ArgumentCaptor.forClass(Notification.class);
        verify(publisher).publish(notification.capture());
        assertThat(notification.getValue().getId()).isEqualTo(id);
        assertThat(notification.getValue().getUserId()).isEqualTo(10L);
        assertThat(notification.getValue().getMessage()).isEqualTo("Матч");
    }

    @Test
    void concurrentWorkerSkipsLockedMessageWithoutPublishing() {
        UUID id = insert(3L, "Матч");
        try (var executor = Executors.newSingleThreadExecutor()) {
            transactions.executeWithoutResult(
                    status -> {
                        assertThat(repository.findPendingForUpdate(id)).isPresent();
                        var attempt =
                                executor.submit(
                                        () ->
                                                transactions.executeWithoutResult(
                                                        other -> delivery.deliver(id)));
                        try {
                            attempt.get(5, TimeUnit.SECONDS);
                        } catch (Exception e) {
                            throw new AssertionError(
                                    "SKIP LOCKED must return without waiting for the first"
                                        + " transaction",
                                    e);
                        }
                        verifyNoInteractions(publisher);
                    });
        }
        assertThat(queuedAt(id)).isNull();
        transactions.executeWithoutResult(status -> delivery.deliver(id));
        verify(publisher).publish(any(Notification.class));
    }

    @Test
    void replacingPendingMessagesPreservesQueuedMessagesAndOtherEvents() {
        UUID oldPending = insert(3L, "Старое");
        UUID alreadyQueued = insert(3L, "Отправленное");
        UUID otherEvent = insert(4L, "Другое событие");
        when(preferences.isEnabled(10L, Notification.NotificationType.EVENT)).thenReturn(false);
        transactions.executeWithoutResult(status -> delivery.deliver(alreadyQueued));
        assertThat(queuedAt(alreadyQueued)).isNotNull();
        verifyNoInteractions(publisher);
        Event event = Event.builder().id(3L).build();
        when(preferences.recipients(Notification.NotificationType.EVENT)).thenReturn(List.of(10L));
        when(creator.createEventNotification(event)).thenReturn("Новое");
        var messages = new EventImportMessages(repository, creator, preferences, delivery);
        transactions.executeWithoutResult(status -> messages.replacePending(event, ""));
        transactions.executeWithoutResult(
                status -> {
                    assertThat(repository.findById(oldPending)).isEmpty();
                    assertThat(repository.findById(alreadyQueued)).isPresent();
                    assertThat(repository.findById(otherEvent)).isPresent();
                    assertThat(repository.findAll())
                            .extracting(EventImportMessage::getMessage)
                            .containsExactlyInAnyOrder("Отправленное", "Другое событие", "Новое");
                });
    }

    private UUID insert(Long eventId, String message) {
        return transactions.execute(
                status -> repository.save(new EventImportMessage(eventId, 10L, message)).getId());
    }

    private Instant queuedAt(UUID id) {
        return transactions.execute(status -> repository.findById(id).orElseThrow().getQueuedAt());
    }
}
