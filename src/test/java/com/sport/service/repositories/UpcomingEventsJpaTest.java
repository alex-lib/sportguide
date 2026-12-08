package com.sport.service.repositories;

import static org.assertj.core.api.Assertions.assertThat;

import com.sport.service.entities.Event;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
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

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@EnabledIfEnvironmentVariable(
        named = "EVENT_IMPORT_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/event_import_test")
class UpcomingEventsJpaTest {
    private static final String SCHEMA =
            "upcoming_test_" + UUID.randomUUID().toString().replace("-", "");
    private static JdbcTemplate jdbc;
    private static LocalContainerEntityManagerFactoryBean factoryBean;
    private static EventRepository repository;
    private static TransactionTemplate transactions;
    private final LocalDate today = LocalDate.of(2026, 11, 1);
    private final LocalTime now = LocalTime.of(1, 0);

    @BeforeAll
    static void startJpa() {
        var source =
                new DriverManagerDataSource(
                        System.getenv("EVENT_IMPORT_TEST_JDBC_URL") + "?currentSchema=" + SCHEMA,
                        "test_user",
                        "");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE SCHEMA " + SCHEMA);
        factoryBean = new LocalContainerEntityManagerFactoryBean();
        factoryBean.setDataSource(source);
        factoryBean.setManagedTypes(PersistenceManagedTypes.of(Event.class.getName()));
        factoryBean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factoryBean.setJpaPropertyMap(
                Map.of(
                        "hibernate.default_schema",
                        SCHEMA,
                        "hibernate.hbm2ddl.auto",
                        "create-drop"));
        factoryBean.afterPropertiesSet();
        var factory = factoryBean.getObject();
        repository =
                new JpaRepositoryFactory(
                                SharedEntityManagerCreator.createSharedEntityManager(factory))
                        .getRepository(EventRepository.class);
        transactions = new TransactionTemplate(new JpaTransactionManager(factory));
    }

    @AfterAll
    static void stopJpa() {
        if (factoryBean != null) factoryBean.destroy();
        if (jdbc != null) jdbc.execute("DROP SCHEMA " + SCHEMA + " CASCADE");
    }

    @BeforeEach
    void clearEvents() {
        jdbc.execute("TRUNCATE events");
    }

    @Test
    void filtersExpiredEventsBeforeLimitingAndSortsUnknownTimesLastWithinEachDate() {
        Event startsNow = event("Сейчас", today, now);
        Event noonFirst = event("Первое в полдень", today, LocalTime.NOON);
        Event noonSecond = event("Второе в полдень", today, LocalTime.NOON);
        Event unknownToday = event("Время уточняется", today, null);
        Event nextMonth = event("Через месяц", today.plusMonths(1), LocalTime.NOON);
        Event unknownNextMonth = event("Через месяц без времени", today.plusMonths(1), null);
        Event seventh = event("Через два месяца", today.plusMonths(2), LocalTime.NOON);
        transactions.executeWithoutResult(
                status ->
                        repository.saveAll(
                                List.of(
                                        seventh,
                                        unknownNextMonth,
                                        nextMonth,
                                        unknownToday,
                                        noonFirst,
                                        noonSecond,
                                        startsNow,
                                        event("Вчера", today.minusDays(1), LocalTime.NOON),
                                        event("Вчера без времени", today.minusDays(1), null),
                                        event("Уже началось", today, now.minusSeconds(1)),
                                        event("Нет даты", null, null))));

        var result =
                transactions.execute(
                        status -> repository.findUpcoming(today, now, PageRequest.of(0, 6)));

        assertThat(result)
                .extracting(Event::getId)
                .containsExactly(
                        startsNow.getId(),
                        noonFirst.getId(),
                        noonSecond.getId(),
                        unknownToday.getId(),
                        nextMonth.getId(),
                        unknownNextMonth.getId());
    }

    @Test
    void returnsEmptyWhenOnlyPastEventsRemain() {
        transactions.executeWithoutResult(
                status ->
                        repository.saveAll(
                                List.of(
                                        event("Вчера", today.minusDays(1), null),
                                        event("Уже началось", today, now.minusSeconds(1)))));
        var result =
                transactions.execute(
                        status -> repository.findUpcoming(today, now, PageRequest.of(0, 6)));
        assertThat(result).isEmpty();
    }

    private Event event(String name, LocalDate date, LocalTime time) {
        return Event.builder().name(name).date(date).time(time).build();
    }
}
