package com.sport.service.repositories;

import static org.assertj.core.api.Assertions.assertThat;

import com.sport.service.entities.JointTraining;
import com.sport.service.entities.Event;
import com.sport.service.entities.Coach;
import com.sport.service.entities.Place;
import com.sport.service.entities.enums.coach.Sex;
import com.sport.service.web.models.CatalogPagination;
import com.sport.service.entities.enums.place.PlaceType;
import com.sport.service.entities.Subscriber;
import com.sport.service.entities.enums.common.District;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.entities.enums.jointtraining.ApprovalStatus;

import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.boot.model.naming.PhysicalNamingStrategyStandardImpl;
import org.hibernate.engine.jdbc.env.spi.JdbcEnvironment;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@EnabledIfEnvironmentVariable(
        named = "EVENT_IMPORT_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/event_import_test")
class JointTrainingFiltersJpaTest {
    private static final String SCHEMA = "training_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    private static final LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
    private static JdbcTemplate jdbc;
    private static JointTrainingRepository repository;
    private static CoachRepository coaches;
    private static EventRepository events;
    private static PlaceRepository places;

    @BeforeAll
    static void setup() {
        var source = new DriverManagerDataSource(
                System.getenv("EVENT_IMPORT_TEST_JDBC_URL") + "?currentSchema=" + SCHEMA + "&stringtype=unspecified", "test_user", "");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE SCHEMA " + SCHEMA);
        factory.setDataSource(source);
        factory.setManagedTypes(PersistenceManagedTypes.of(JointTraining.class.getName(), Subscriber.class.getName(),
                Coach.class.getName(), Place.class.getName(), Event.class.getName()));
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.default_schema", SCHEMA, "hibernate.hbm2ddl.auto", "create-drop",
                "hibernate.physical_naming_strategy", new PhysicalNamingStrategyStandardImpl() {
                    @Override
                    public Identifier toPhysicalSchemaName(Identifier name, JdbcEnvironment environment) {
                        return Identifier.toIdentifier(SCHEMA);
                    }
                }));
        factory.afterPropertiesSet();
        var emf = factory.getObject();
        repository = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf))
                .getRepository(JointTrainingRepository.class);
        var catalog = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf));
        coaches = catalog.getRepository(CoachRepository.class);
        events = catalog.getRepository(EventRepository.class);
        places = catalog.getRepository(PlaceRepository.class);
        var transactions = new TransactionTemplate(new JpaTransactionManager(emf));
        transactions.executeWithoutResult(status -> repository.saveAll(List.of(
                training("Run", TODAY, SportType.RUNNING, ApprovalStatus.APPROVED),
                training("Yoga", TODAY.plusDays(1), SportType.YOGA, ApprovalStatus.APPROVED),
                training("Pending", TODAY, SportType.RUNNING, ApprovalStatus.PENDING),
                training("Rejected", TODAY, SportType.RUNNING, ApprovalStatus.REJECTED))));
    }

    private static JointTraining training(String title, LocalDate date, SportType sport, ApprovalStatus status) {
        return JointTraining.builder().title(title).date(date).sportType(sport).approvalStatus(status)
                .district(District.CENTRALNYY).placeName("Park").creatorName("Alex").build();
    }

    @Test
    void pagesFilterBeforeLimitingAndSortByTimeAndId() {
        var transaction = new TransactionTemplate(new JpaTransactionManager(factory.getObject()));
        transaction.executeWithoutResult(status -> {
            for (int i = 0; i < 5; i++) {
                coaches.save(Coach.builder().name("Coach " + i).age(30).sex(Sex.FEMALE).yearsOfExperience(6)
                        .description("Gym").showInWeb(i != 1).sportTypes(List.of(SportType.YOGA))
                        .expiredDateForSubscriptionToBeCoach(i == 2 ? TODAY.minusDays(1) : TODAY).build());
                events.save(Event.builder().date(TODAY).time(LocalTime.of(15 - i, 0)).name("Sport " + i)
                        .district(District.CENTRALNYY).build());
            }
        });
        var page = CatalogPagination.request(1, 2);
        var people = coaches.findPage(new String[]{"YOGA", "RUNNING"}, "FEMALE", null, null, "Gym", 18, 40,
                5, null, false, TODAY, page);
        assertThat(people.getTotalElements()).isEqualTo(3);
        assertThat(people.getContent()).extracting(Coach::getName).containsExactly("Coach 4");
        assertThat(coaches.findPage(null, null, null, null, null, null, null, null, null, true, TODAY, page)
                .getTotalElements()).isEqualTo(5);
        var agenda = events.findWithFilters(null, null, null, TODAY, LocalTime.NOON, page);
        assertThat(agenda.getContent()).extracting(Event::getTime).containsExactly(LocalTime.of(14, 0), LocalTime.of(15, 0));
        assertThat(events.findWithFilters(District.CENTRALNYY, TODAY, "Sport", TODAY, LocalTime.NOON, page)
                .getTotalElements()).isEqualTo(4);
        var training = repository.findWithFilters(null, null, null, null, CatalogPagination.request(1, 1, "date", "time", "id"),
                TODAY.atStartOfDay());
        assertThat(training.getContent()).extracting(JointTraining::getTitle).containsExactly("Yoga");
    }

    @Test
    void placesSupportEmptyFiltersAndSearchWithUnspecifiedJdbcStringTypes() {
        var transaction = new TransactionTemplate(new JpaTransactionManager(factory.getObject()));
        transaction.executeWithoutResult(status -> places.save(Place.builder().name("Gym")
                .district(District.CENTRALNYY).placeType(PlaceType.GYM).outdoor(false).build()));
        assertThat(places.findWithFilters(null, null, null, null, null, CatalogPagination.request(0, 20))
                .getTotalElements()).isEqualTo(1);
        assertThat(places.findWithFilters(District.CENTRALNYY, null, false, PlaceType.GYM, "gym")).hasSize(1);
    }

    @AfterAll
    static void cleanup() {
        if (factory.getObject() != null) factory.destroy();
        if (jdbc != null) jdbc.execute("DROP SCHEMA " + SCHEMA + " CASCADE");
    }

    @Test
    void todayTomorrowAndResetOnlyReturnApprovedTrainings() {
        assertThat(repository.findWithFilters(null, TODAY, null, null))
                .extracting(JointTraining::getTitle).containsExactly("Run");
        assertThat(repository.findWithFilters(null, TODAY.plusDays(1), null, null))
                .extracting(JointTraining::getTitle).containsExactly("Yoga");
        assertThat(repository.findWithFilters(null, null, null, null))
                .extracting(JointTraining::getTitle).containsExactlyInAnyOrder("Run", "Yoga");
    }

    @Test
    void combinesDateDistrictSportsAndSearch() {
        var sports = List.of(SportType.YOGA, SportType.RUNNING);
        assertThat(repository.findWithFilters(District.CENTRALNYY, TODAY, sports, "Par"))
                .extracting(JointTraining::getTitle).containsExactly("Run");
        assertThat(repository.findWithFilters(District.SOVETSKYY, TODAY, sports, null)).isEmpty();
        assertThat(repository.findWithFilters(null, null, List.of(SportType.YOGA), "alex"))
                .extracting(JointTraining::getTitle).containsExactly("Yoga");
        assertThat(repository.findWithFilters(null, null, List.of(), "absent")).isEmpty();
    }
}
