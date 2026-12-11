package com.assessify.controller;

import com.assessify.dto.RegistrationRequest;
import com.assessify.enums.Role;
import com.assessify.exception.BusinessException;
import com.assessify.model.User;
import com.assessify.service.AuthService;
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

/**
 * Public pages. Registration decides the role from the endpoint that was called, never from the form:
 * {@code /register} always creates a STUDENT and {@code /register/teacher} always creates a TEACHER.
 */
@Controller
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/")
    public String landing(Authentication authentication) {
        // A signed-in visitor belongs in their workspace, never on the marketing page.
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            return "redirect:/dashboard";
        }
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
        return registrationForm(model, Role.STUDENT);
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("registration") RegistrationRequest registration,
                           BindingResult bindingResult,
                           Model model,
                           RedirectAttributes redirectAttributes) {
        return completeRegistration(registration, bindingResult, model, redirectAttributes, Role.STUDENT);
    }

    @GetMapping("/register/teacher")
    public String registerTeacherForm(Model model) {
        return registrationForm(model, Role.TEACHER);
    }

    @PostMapping("/register/teacher")
    public String registerTeacher(@Valid @ModelAttribute("registration") RegistrationRequest registration,
                                  BindingResult bindingResult,
                                  Model model,
                                  RedirectAttributes redirectAttributes) {
        return completeRegistration(registration, bindingResult, model, redirectAttributes, Role.TEACHER);
    }

    private String registrationForm(Model model, Role role) {
        if (!model.containsAttribute("registration")) {
            model.addAttribute("registration", new RegistrationRequest());
        }
        model.addAttribute("teacher", role == Role.TEACHER);
        return "auth/register";
    }

    private String completeRegistration(RegistrationRequest registration,
                                        BindingResult bindingResult,
                                        Model model,
                                        RedirectAttributes redirectAttributes,
                                        Role role) {
        boolean teacher = role == Role.TEACHER;
        model.addAttribute("teacher", teacher);
        if (!registration.getPassword().equals(registration.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "password.mismatch", "Passwords do not match");
        }
        if (bindingResult.hasErrors()) {
            return "auth/register";
        }
        try {
            User user = authService.createAccount(registration.getFullName(), registration.getEmail(),
                    registration.getPassword(), role);
            redirectAttributes.addFlashAttribute("message",
                    "Welcome, " + user.fullName() + "! Your " + (teacher ? "teacher" : "student")
                            + " account is ready. Please sign in.");
            return "redirect:/login?registered";
        } catch (BusinessException ex) {
            bindingResult.reject("registration.failed", ex.getMessage());
            return "auth/register";
        }
    }
}
