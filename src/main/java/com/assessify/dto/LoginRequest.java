package com.assessify.dto;

/**
 * Credentials submitted on the login form. Authentication itself is performed by Spring Security,
 * this object only carries the values between the form and the controller.
 */
public record LoginRequest(String email, String password) {
}
