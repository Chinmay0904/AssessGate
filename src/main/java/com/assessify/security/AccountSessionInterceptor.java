package com.assessify.security;

import com.assessify.model.User;
import com.assessify.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

/** A deleted account or a password reset must revoke existing workspace sessions too. */
@Component
public class AccountSessionInterceptor implements HandlerInterceptor {
    private final UserRepository users;

    public AccountSessionInterceptor(UserRepository users) {
        this.users = users;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        var context = SecurityContextHolder.getContext();
        var authentication = context.getAuthentication();
        User signedIn = CurrentUser.user(authentication);
        User current = users.findById(signedIn.id()).orElse(null);
        if (current == null || !current.enabled() || current.role() != signedIn.role()
                || !current.passwordHash().equals(signedIn.passwordHash())) {
            new SecurityContextLogoutHandler().logout(request, response, authentication);
            response.sendRedirect(request.getContextPath() + "/login?expired");
            return false;
        }
        if (!signedIn.equals(current)) {
            var principal = new AppUserDetails(current);
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    principal, null, principal.getAuthorities()));
        }
        return true;
    }
}
