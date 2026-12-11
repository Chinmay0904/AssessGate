package com.assessify.security;

import com.assessify.exception.UnauthorizedAccessException;
import com.assessify.model.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Convenience access to the authenticated principal. Never trusts ids supplied by the browser.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static AppUserDetails principal(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AppUserDetails details)) {
            throw new UnauthorizedAccessException("Please sign in to continue.");
        }
        return details;
    }

    public static AppUserDetails principal() {
        return principal(SecurityContextHolder.getContext().getAuthentication());
    }

    public static User user(Authentication authentication) {
        return principal(authentication).user();
    }

    public static long id(Authentication authentication) {
        return principal(authentication).id();
    }
}
