package com.sport.service.migrations;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@EnabledIfEnvironmentVariable(
        named = "EVENT_IMPORT_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/event_import_test")
class RetiredFeaturesMigrationTest {
    @Test
    void removesPopulatedRetiredTablesAndToursButPreservesCoachesSubscribersAndAiQuota()
            throws Exception {
        String schema = "retired_test_" + UUID.randomUUID().toString().replace("-", "");
        var source =
                new DriverManagerDataSource(
                        System.getenv("EVENT_IMPORT_TEST_JDBC_URL") + "?currentSchema=" + schema,
                        "test_user",
                        "");
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE SCHEMA " + schema);
        try {
            jdbc.execute(
                    """
CREATE TABLE subscribers (id BIGINT PRIMARY KEY);
CREATE TABLE coaches (id BIGINT PRIMARY KEY, subscriber_id BIGINT REFERENCES subscribers(id));
CREATE TABLE training_programs (id BIGINT PRIMARY KEY);
CREATE TABLE payments (id BIGINT PRIMARY KEY,
    subscriber_id BIGINT REFERENCES subscribers(id),
    training_program_id BIGINT REFERENCES training_programs(id));
CREATE TABLE coaches_training_programs (
    coach_id BIGINT REFERENCES coaches(id),
    training_program_id BIGINT REFERENCES training_programs(id));
CREATE TABLE ai_training_quota (
    subscriber_id BIGINT PRIMARY KEY REFERENCES subscribers(id),
    available_at TIMESTAMP WITH TIME ZONE NOT NULL);
INSERT INTO subscribers VALUES (10);
INSERT INTO coaches VALUES (20, 10);
INSERT INTO training_programs VALUES (30);
INSERT INTO payments VALUES (40, 10, 30);
INSERT INTO coaches_training_programs VALUES (20, 30);
INSERT INTO ai_training_quota VALUES (10, CURRENT_TIMESTAMP);
""");
            jdbc.execute(sql("V1.0.3__create_tour_tables.sql", schema));
            jdbc.execute(
                    """
                    INSERT INTO tours(id, route, name) VALUES
                        (1, '/training-programs', 'Программы'), (2, '/coaches', 'Тренеры');
                    INSERT INTO tooltips(tour_id, position, target, content) VALUES
                        (1, 1, 'programs', 'Программы'), (2, 1, 'coaches', 'Тренеры');
                    INSERT INTO tour_records(subscriber_id, route) VALUES
                        (10, '/training-programs'), (10, '/coaches');
                    """);
            String migration = sql("V1.0.7__remove_payments_and_training_programs.sql", schema);
            jdbc.execute(migration);
            // IF EXISTS also supports installations where the unused tables were never created.
            jdbc.execute(migration);
            for (String table :
                    new String[] {"payments", "coaches_training_programs", "training_programs"}) {
                assertThat(
                                jdbc.queryForObject(
                                        "SELECT to_regclass(?)",
                                        String.class,
                                        schema + "." + table))
                        .isNull();
            }
            for (String table :
                    new String[] {"subscribers", "coaches", "ai_training_quota", "tooltips"}) {
                assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class))
                        .isEqualTo(1);
            }
            assertThat(jdbc.queryForList("SELECT route FROM tours", String.class))
                    .containsExactly("/coaches");
            assertThat(jdbc.queryForList("SELECT route FROM tour_records", String.class))
                    .containsExactly("/coaches");
            // No retired join-table foreign key remains to block deletion of a coach.
            assertThat(jdbc.update("DELETE FROM coaches WHERE id = 20")).isEqualTo(1);
        } finally {
            jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private String sql(String filename, String schema) throws Exception {
        return new ClassPathResource("db/migration/" + filename)
                .getContentAsString(StandardCharsets.UTF_8)
                .replace("app_schema.", schema + ".");
    }
}
