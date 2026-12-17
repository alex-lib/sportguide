package com.sport.service.repositories;

import static org.assertj.core.api.Assertions.assertThat;

import com.sport.service.entities.JointTraining;
import com.sport.service.entities.Subscriber;
import com.sport.service.entities.enums.common.District;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.entities.enums.jointtraining.ApprovalStatus;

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

    @BeforeAll
    static void setup() {
        var source = new DriverManagerDataSource(
                System.getenv("EVENT_IMPORT_TEST_JDBC_URL") + "?currentSchema=" + SCHEMA + "&stringtype=unspecified", "test_user", "");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE SCHEMA " + SCHEMA);
        factory.setDataSource(source);
        factory.setManagedTypes(PersistenceManagedTypes.of(JointTraining.class.getName(), Subscriber.class.getName()));
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.default_schema", SCHEMA, "hibernate.hbm2ddl.auto", "create-drop"));
        factory.afterPropertiesSet();
        var emf = factory.getObject();
        repository = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf))
                .getRepository(JointTrainingRepository.class);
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
