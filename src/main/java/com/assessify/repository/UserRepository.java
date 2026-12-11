package com.assessify.repository;

import com.assessify.enums.Role;
import com.assessify.model.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * All SQL for the users table. Values are always bound as parameters, never concatenated.
 */
@Repository
public class UserRepository extends JdbcSupport {

    private static final RowMapper<User> USER_MAPPER = (rs, rowNum) -> new User(
            rs.getLong("id"),
            rs.getString("full_name"),
            rs.getString("email"),
            rs.getString("password_hash"),
            Role.valueOf(rs.getString("role")),
            rs.getBoolean("enabled"),
            rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("updated_at", OffsetDateTime.class)
    );

    public UserRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    public Optional<User> findById(long id) {
        return jdbc.query("SELECT * FROM users WHERE id = ?", USER_MAPPER, id).stream().findFirst();
    }

    public Optional<User> findByEmail(String normalizedEmail) {
        return jdbc.query("SELECT * FROM users WHERE email = ?", USER_MAPPER, normalizedEmail).stream().findFirst();
    }

    public boolean existsByEmail(String normalizedEmail) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM users WHERE email = ?)", Boolean.class, normalizedEmail);
        return Boolean.TRUE.equals(exists);
    }

    public long insert(String fullName, String normalizedEmail, String passwordHash, Role role) {
        return insertReturningId(
                "INSERT INTO users (full_name, email, password_hash, role) VALUES (?, ?, ?, ?)",
                fullName, normalizedEmail, passwordHash, role.name());
    }

    public int updateProfile(long id, String fullName, String normalizedEmail) {
        return jdbc.update(
                "UPDATE users SET full_name = ?, email = ?, updated_at = now() WHERE id = ?",
                fullName, normalizedEmail, id);
    }

    public int updatePassword(long id, String passwordHash) {
        return jdbc.update(
                "UPDATE users SET password_hash = ?, updated_at = now() WHERE id = ?",
                passwordHash, id);
    }

    /** Every account, teachers first then students, for the administration panel. */
    public java.util.List<User> findAll() {
        return jdbc.query("""
                SELECT * FROM users
                ORDER BY CASE role WHEN 'TEACHER' THEN 0 ELSE 1 END, full_name, id
                """, USER_MAPPER);
    }

    public int deleteById(long id) {
        return jdbc.update("DELETE FROM users WHERE id = ?", id);
    }

    public long countByRole(Role role) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE role = ?", Long.class, role.name());
        return count == null ? 0 : count;
    }
}
