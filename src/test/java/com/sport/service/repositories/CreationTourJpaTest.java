package com.sport.service.repositories;

import static org.assertj.core.api.Assertions.assertThat;

import com.sport.service.entities.TourRecord;
import com.sport.service.services.TourRecordService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

@EnabledIfEnvironmentVariable(
        named = "EVENT_IMPORT_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/event_import_test")
class CreationTourJpaTest {
    private final String schema = "tour_test_" + UUID.randomUUID().toString().replace("-", "");

    private final LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
    private JdbcTemplate jdbc;
    private TourRecordService records;
    private TransactionTemplate transactions;

    @BeforeEach
    void setup() throws Exception {
        var source = new DriverManagerDataSource(
                System.getenv("EVENT_IMPORT_TEST_JDBC_URL") + "?currentSchema=" + schema + "&stringtype=unspecified", "test_user", "");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE SCHEMA " + schema);
        jdbc.execute(migration("V1.0.3__create_tour_tables.sql"));
        jdbc.execute("""
                INSERT INTO tours(route, name) VALUES ('/events', 'Афиша'), ('/joint-trainings', 'Тренировки');
                INSERT INTO tooltips(tour_id, position, target, content)
                SELECT id, 1, '.filter-toolbar', 'Фильтры' FROM tours;
                INSERT INTO tooltips(tour_id, position, target, content)
                SELECT id, 2, '[data-tour="fab-create"]', 'Старая подсказка' FROM tours WHERE route = '/joint-trainings';
                INSERT INTO tour_records(subscriber_id, route) SELECT 10, route FROM tours;
                """);
        jdbc.execute(migration("V1.0.10__add_creation_tooltips.sql"));
        factory.setDataSource(source);
        factory.setManagedTypes(PersistenceManagedTypes.of(
                TourRecord.class.getName()));
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.afterPropertiesSet();
        var emf = factory.getObject();
        var repos = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf));
        records = new TourRecordService(repos.getRepository(TourRecordRepository.class));
        transactions = new TransactionTemplate(new JpaTransactionManager(emf));
    }

    @AfterEach
    void cleanup() {
        if (factory.getObject() != null) factory.destroy();
        if (jdbc != null) jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
    }

    @Test
    void assistantResetIsScopedToCurrentUserAndDoesNotDeleteLegacyRows() {
        transactions.executeWithoutResult(status -> {
            records.updateAssistant(10L, "welcome");
            records.updateAssistant(10L, "disabled");
            records.updateAssistant(20L, "settings");
        });
        assertThat(records.assistantState(10L)).containsExactlyInAnyOrder("welcome", "disabled");
        transactions.executeWithoutResult(status -> records.updateAssistant(10L, "enabled"));
        assertThat(records.assistantState(10L)).containsExactly("welcome");
        transactions.executeWithoutResult(status -> records.updateAssistant(10L, "reset"));
        assertThat(records.assistantState(10L)).isEmpty();
        assertThat(records.assistantState(20L)).containsExactly("settings");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tour_records WHERE subscriber_id = 10 AND route = '/events'", Integer.class)).isOne();
    }

    @Test
    void restoresLegacyTooltipTextWithoutReplayingCompletedTours() throws Exception {
        String text = "Кнопка «На карте» открывает карту 📍";
        String oid = jdbc.queryForObject("SELECT lo_from_bytea(0, convert_to(?, 'UTF8'))::text", String.class, text);
        try {
            jdbc.update("UPDATE tooltips SET content = ? WHERE revision = 1 AND tour_id = (SELECT id FROM tours WHERE route = '/events')", oid);
            String restore = migration("V1.0.11__restore_tooltip_text.sql");
            assertThat(jdbc.update(restore)).isEqualTo(1);
            assertThat(jdbc.update(restore)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM tooltips WHERE content = ?", Integer.class, text)).isOne();
        } finally {
            jdbc.queryForObject("SELECT lo_unlink(?::oid)", Integer.class, oid);
        }
    }

    @Test
    void concurrentCompletionsSaveOneRecordAndDoNotRefreshTheSameRevision() throws Exception {
        var start = new CyclicBarrier(6);
        try (var pool = Executors.newFixedThreadPool(start.getParties())) {
            var results = new ArrayList<Future<?>>();
            for (int i = 0; i < start.getParties(); i++) {
                results.add(pool.submit(() -> transactions.executeWithoutResult(status -> {
                    try {
                        start.await(10, TimeUnit.SECONDS);
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                    records.updateAssistant(20L, "welcome");
                })));
            }
            for (var result : results) result.get(15, TimeUnit.SECONDS);
        }
        String sql = "SELECT showed_at FROM tour_records WHERE subscriber_id = 20 AND route = '/assistant/welcome'";
        var first = jdbc.queryForObject(sql, LocalDateTime.class);
        assertThat(records.assistantState(20L)).containsExactly("welcome");
        transactions.executeWithoutResult(status -> records.updateAssistant(20L, "welcome"));
        assertThat(jdbc.queryForObject(sql, LocalDateTime.class)).isEqualTo(first);
    }

    private String migration(String file) throws Exception {
        return new ClassPathResource("db/migration/" + file)
                .getContentAsString(StandardCharsets.UTF_8).replace("app_schema.", schema + ".");
    }
}
