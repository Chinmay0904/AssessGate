package com.assessify.controller;

import com.assessify.dto.RegistrationRequest;
import com.assessify.exception.BusinessException;
import com.assessify.model.User;
import com.assessify.service.AuthService;
import com.assessify.service.PlatformStatsService;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final AuthService authService;
    private final PlatformStatsService platformStatsService;

    public AuthController(AuthService authService, PlatformStatsService platformStatsService) {
        this.authService = authService;
        this.platformStatsService = platformStatsService;
    }

    @GetMapping("/")
    public String landing(Authentication authentication, Model model) {
        // A signed-in visitor belongs in their workspace, never on the marketing page.
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            return "redirect:/dashboard";
        }
        model.addAttribute("stats", platformStatsService.current());
        return "index";
    }

    @GetMapping("/login")
    public String login(Authentication authentication) {
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            return "redirect:/dashboard";
        }
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("registration", new RegistrationRequest());
        return "auth/register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("registration") RegistrationRequest registration,
                           BindingResult bindingResult, RedirectAttributes redirectAttributes) {
        if (!java.util.Objects.equals(registration.getPassword(), registration.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "password.mismatch", "Passwords do not match");
        }
        if (bindingResult.hasErrors()) {
            return "auth/register";
        }
        try {
            User user = authService.registerStudent(registration);
            redirectAttributes.addFlashAttribute("message",
                    "Welcome, " + user.fullName() + "! Your student account is ready. Please sign in.");
            return "redirect:/login?registered";
        } catch (BusinessException ex) {
            bindingResult.reject("registration.failed", ex.getMessage());
            return "auth/register";
        }
    }
}
