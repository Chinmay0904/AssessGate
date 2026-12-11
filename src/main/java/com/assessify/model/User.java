package com.assessify.model;

import com.assessify.enums.Role;

import java.time.OffsetDateTime;

/**
 * A platform account. {@code passwordHash} is a BCrypt digest and never leaves the persistence layer.
 */
public record User(
        long id,
        String fullName,
        String email,
        String passwordHash,
        Role role,
        boolean enabled,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public boolean isTeacher() {
        return role == Role.TEACHER;
    }

    public boolean isStudent() {
        return role == Role.STUDENT;
    }
}
