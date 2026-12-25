package com.assessify.model;

import com.assessify.enums.Role;

import java.time.OffsetDateTime;

/**
 * Internal account record. Keep the BCrypt digest out of logs and views.
 */
public record User(
        long id,
        String fullName,
        String email,
        @com.fasterxml.jackson.annotation.JsonIgnore String passwordHash,
        Role role,
        boolean enabled,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    @Override
    public String toString() {
        return "User[id=" + id + ", role=" + role + "]";
    }

    public boolean isTeacher() {
        return role == Role.TEACHER;
    }

    public boolean isStudent() {
        return role == Role.STUDENT;
    }
}
