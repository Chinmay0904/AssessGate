package com.assessify.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the Flyway migration against a throwaway PostgreSQL container.
 *
 * <p>Skipped automatically when Docker is not available, in which case the rest of the suite still
 * validates the same schema against the configured PostgreSQL instance.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
@DisplayName("Containerised PostgreSQL schema")
class PostgresContainerIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("assessify_container")
                    .withUsername("assessify_user")
                    .withPassword("container_password");

    @Test
    @DisplayName("Flyway creates exactly the six application tables")
    void migrationCreatesSixTables() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load();
        flyway.migrate();

        List<String> tables = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("""
                     SELECT table_name FROM information_schema.tables
                     WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
                     ORDER BY table_name
                     """)) {
            while (rs.next()) {
                String name = rs.getString(1);
                if (!name.startsWith("flyway_")) {
                    tables.add(name);
                }
            }
        }

        assertThat(tables).containsExactly(
                "answer_options", "attempt_answers", "exam_attempts", "questions", "quizzes", "users");
    }
}
