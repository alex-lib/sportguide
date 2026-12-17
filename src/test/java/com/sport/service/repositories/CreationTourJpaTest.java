package com.sport.service.repositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sport.service.entities.Tooltip;
import com.sport.service.entities.Tour;
import com.sport.service.entities.TourRecord;
import com.sport.service.services.TourRecordService;
import com.sport.service.services.TourService;
import com.sport.service.web.controllers.TourController;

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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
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
    private TourService service;
    private TourController controller;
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
                Tour.class.getName(), Tooltip.class.getName(), TourRecord.class.getName()));
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.afterPropertiesSet();
        var emf = factory.getObject();
        var repos = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf));
        var tips = repos.getRepository(TooltipRepository.class);
        records = new TourRecordService(repos.getRepository(TourRecordRepository.class), tips);
        service = new TourService(repos.getRepository(TourRepository.class), tips, records);
        controller = new TourController(service, records);
        transactions = new TransactionTemplate(new JpaTransactionManager(emf));
    }

    @AfterEach
    void cleanup() {
        if (factory.getObject() != null) factory.destroy();
        if (jdbc != null) jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
    }

    @Test
    void existingSubscribersOnlySeeNewStepsAndCompletionIsPerAccountAndRoute() {
        var user = new JwtAuthenticationToken(Jwt.withTokenValue("test").header("alg", "HS256").subject("10").build());
        for (String route : List.of("events", "places", "coaches", "joint-trainings")) {
            assertThat(controller.isTourShown(user, route)).isFalse();
            assertThat(controller.getTourSteps(user, route)).singleElement().satisfies(step -> {
                assertThat(step.getTarget()).isEqualTo("[data-tour=\"fab-create\"]");
                assertThat(step.getPlacement()).isEqualTo("top");
                assertThat(step.getContent()).contains("«+»");
            });
            transactions.executeWithoutResult(status -> controller.recordTourShown(user, route));
            assertThat(controller.isTourShown(user, route)).isTrue();
            assertThat(controller.getTourSteps(user, route)).isEmpty();
        }
        assertThat(service.getStepsByRoute(20L, "/events")).extracting("content")
                .hasSize(2).endsWith("Фильтры");
        assertThat(service.getStepsByRoute(20L, "/joint-trainings")).hasSize(2);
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
                    records.recordTourShown(20L, "/events");
                })));
            }
            for (var result : results) result.get(15, TimeUnit.SECONDS);
        }
        String sql = "SELECT showed_at FROM tour_records WHERE subscriber_id = 20 AND route = '/events'";
        var first = jdbc.queryForObject(sql, LocalDateTime.class);
        assertThat(records.shownRevision(20L, "/events")).isEqualTo(2);
        transactions.executeWithoutResult(status -> records.recordTourShown(20L, "/events"));
        assertThat(jdbc.queryForObject(sql, LocalDateTime.class)).isEqualTo(first);
    }

    @Test
    void coachProfileWithoutTooltipsIsCompleteAndLeavesNoRecord() throws Exception {
        var user = new JwtAuthenticationToken(Jwt.withTokenValue("test").header("alg", "HS256").subject("20").build());
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        mvc.perform(get("/api/tours/coaches/2/shown").principal(user))
                .andExpect(status().isOk()).andExpect(content().string("true"));
        mvc.perform(get("/api/tours/coaches/2/steps").principal(user))
                .andExpect(status().isOk()).andExpect(content().string("[]"));
        transactions.executeWithoutResult(status -> records.recordTourShown(20L, "/coaches/2"));
        assertThat(records.shownRevision(20L, "/coaches/2")).isZero();
        assertThat(service.isTourShown(20L, "/coaches")).isFalse();
    }

    private String migration(String file) throws Exception {
        return new ClassPathResource("db/migration/" + file)
                .getContentAsString(StandardCharsets.UTF_8).replace("app_schema.", schema + ".");
    }
}
