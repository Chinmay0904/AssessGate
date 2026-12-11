package com.assessify.controller;

import com.assessify.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Sends each authenticated user to the dashboard that matches their role.
 */
@Controller
public class DashboardController {

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication) {
        return CurrentUser.principal(authentication).role() == com.assessify.enums.Role.TEACHER
                ? "redirect:/teacher/dashboard"
                : "redirect:/student/dashboard";
    }
}
