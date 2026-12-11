package com.assessify.dto;

/**
 * One clickable entry in the "Quick demo access" panel on the login page. These accounts exist only
 * because {@code DataSeeder} created them; the panel is a convenience for reviewers.
 */
public record DemoAccount(String label, String branchCode, String email, String password, String role) {
}
