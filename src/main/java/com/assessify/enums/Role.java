package com.assessify.enums;

/**
 * The two application roles. Public registration can only ever create a STUDENT.
 */
public enum Role {
    TEACHER,
    STUDENT;

    public String authority() {
        return "ROLE_" + name();
    }

    public String label() {
        return this == TEACHER ? "Teacher" : "Student";
    }
}
