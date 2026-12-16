package com.sport.service.repositories;

import static org.assertj.core.api.Assertions.assertThat;

import com.sport.service.entities.Tooltip;
import com.sport.service.entities.Tour;
import com.sport.service.entities.TourRecord;
import com.sport.service.services.TourRecordService;
import com.sport.service.services.TourService;
import com.sport.service.web.controllers.TourController;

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
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@EnabledIfEnvironmentVariable(
        named = "EVENT_IMPORT_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/event_import_test")
class CreationTourJpaTest {
    private final String schema = "tour_test_" + UUID.randomUUID().toString().replace("-", "");

    @Test
    void existingSubscribersOnlySeeNewStepsAndCompletionIsPerAccountAndRoute() throws Exception {
        var source = new DriverManagerDataSource(
                System.getenv("EVENT_IMPORT_TEST_JDBC_URL") + "?currentSchema=" + schema, "test_user", "");
        var jdbc = new JdbcTemplate(source);
        var factory = new LocalContainerEntityManagerFactoryBean();
        jdbc.execute("CREATE SCHEMA " + schema);
        try {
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
            var records = new TourRecordService(repos.getRepository(TourRecordRepository.class), tips);
            var service = new TourService(repos.getRepository(TourRepository.class), tips, records);
            var controller = new TourController(service, records);
            var transactions = new TransactionTemplate(new JpaTransactionManager(emf));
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
        } finally {
            if (factory.getObject() != null) factory.destroy();
            jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private String migration(String file) throws Exception {
        return new ClassPathResource("db/migration/" + file)
                .getContentAsString(StandardCharsets.UTF_8).replace("app_schema.", schema + ".");
    }
}
