package com.assessify.controller;

import com.assessify.dto.StaffAccountRequest;
import com.assessify.enums.Role;
import com.assessify.exception.BusinessException;
import com.assessify.repository.AttemptRepository;
import com.assessify.repository.QuizRepository;
import com.assessify.repository.UserRepository;
import com.assessify.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Administration panel for teachers: provision teacher and student accounts and inspect the platform.
 *
 * <p>Access is restricted to the TEACHER role by {@code SecurityConfig} ({@code /teacher/**}), and the
 * service still re-validates every field, so a hidden form is never the only protection.</p>
 */
@Controller
@RequestMapping("/teacher/admin")
public class AdminController {

    private final AuthService authService;
    private final UserRepository userRepository;
    private final QuizRepository quizRepository;
    private final AttemptRepository attemptRepository;

    public AdminController(AuthService authService,
                           UserRepository userRepository,
                           QuizRepository quizRepository,
                           AttemptRepository attemptRepository) {
        this.authService = authService;
        this.userRepository = userRepository;
        this.quizRepository = quizRepository;
        this.attemptRepository = attemptRepository;
    }

    @GetMapping
    public String panel(Model model) {
        model.addAttribute("staffRequest", new StaffAccountRequest());
        populate(model);
        return "teacher/admin";
    }

    @PostMapping("/users")
    public String createUser(@Valid @ModelAttribute("staffRequest") StaffAccountRequest request,
                             BindingResult bindingResult,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populate(model);
            return "teacher/admin";
        }
        Role role = Role.valueOf(request.getRole());
        try {
            authService.createAccount(request.getFullName(), request.getEmail(), request.getPassword(), role);
        } catch (BusinessException ex) {
            model.addAttribute("error", ex.getMessage());
            populate(model);
            return "teacher/admin";
        }
        redirectAttributes.addFlashAttribute("message",
                (role == Role.TEACHER ? "Teacher" : "Student") + " account created for "
                        + request.getEmail().trim().toLowerCase(java.util.Locale.ROOT) + ".");
        return "redirect:/teacher/admin";
    }

    @PostMapping("/password")
    public String resetPassword(@RequestParam(name = "userId", defaultValue = "0") long userId,
                                @RequestParam(name = "password", defaultValue = "") String password,
                                RedirectAttributes redirectAttributes) {
        try {
            authService.resetPassword(userId, password);
            redirectAttributes.addFlashAttribute("message",
                    "Password updated. The account can sign in with the new password now.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/teacher/admin";
    }

    private void populate(Model model) {
        var performance = attemptRepository.findStudentPerformance();
        long attempted = performance.stream().filter(row -> row.attempts() > 0).count();
        model.addAttribute("accounts", userRepository.findAll());
        model.addAttribute("teacherCount", userRepository.countByRole(Role.TEACHER));
        model.addAttribute("studentCount", userRepository.countByRole(Role.STUDENT));
        model.addAttribute("quizCount", quizRepository.countAll());
        model.addAttribute("attemptCount", attemptRepository.countAll());
        model.addAttribute("studentPerformance", performance);
        model.addAttribute("attemptedCount", attempted);
        model.addAttribute("notAttemptedCount", performance.size() - attempted);
    }
}
