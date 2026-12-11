package com.assessify.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.Map;

/**
 * Shared JDBC plumbing for repositories: every statement is a parameterized PreparedStatement.
 */
abstract class JdbcSupport {

    protected final JdbcTemplate jdbc;

    protected JdbcSupport(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Runs an INSERT and returns the generated primary key.
     */
    protected long insertReturningId(String sql, Object... params) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < params.length; i++) {
                statement.setObject(i + 1, params[i]);
            }
            return statement;
        }, keyHolder);
        Map<String, Object> keys = keyHolder.getKeys();
        if (keys == null || keys.isEmpty()) {
            throw new IllegalStateException("Insert did not return a generated key");
        }
        Number id = (Number) keys.getOrDefault("id", keys.values().iterator().next());
        return id.longValue();
    }
}
