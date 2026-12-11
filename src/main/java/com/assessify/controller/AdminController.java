package com.assessify.controller;

import com.assessify.dto.StaffAccountRequest;
import com.assessify.enums.Role;
import com.assessify.exception.BusinessException;
import com.assessify.model.User;
import com.assessify.repository.AttemptRepository;
import com.assessify.repository.QuizRepository;
import com.assessify.repository.UserRepository;
import com.assessify.security.CurrentUser;
import com.assessify.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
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
    public String panel(Model model, Authentication authentication) {
        model.addAttribute("staffRequest", new StaffAccountRequest());
        model.addAttribute("currentUserId", CurrentUser.id(authentication));
        populate(model);
        return "teacher/admin";
    }

    /**
     * Deletes one account. The signed-in teacher can never delete their own account, a teacher who still
     * owns examinations is refused with a readable message, and a student's attempts are removed first so
     * the foreign keys never raise a constraint error.
     */
    @PostMapping("/accounts/{id}/delete")
    @Transactional
    public String deleteAccount(@PathVariable long id,
                                Authentication authentication,
                                RedirectAttributes redirectAttributes) {
        if (id == CurrentUser.id(authentication)) {
            redirectAttributes.addFlashAttribute("error",
                    "You cannot delete the account you are signed in with.");
            return "redirect:/teacher/admin";
        }
        User account = userRepository.findById(id).orElse(null);
        if (account == null) {
            redirectAttributes.addFlashAttribute("error", "That account no longer exists.");
            return "redirect:/teacher/admin";
        }
        if (account.isTeacher() && quizRepository.countByTeacher(id) > 0) {
            redirectAttributes.addFlashAttribute("error",
                    "This teacher still owns examinations. Remove those examinations first.");
            return "redirect:/teacher/admin";
        }
        if (account.isStudent()) {
            attemptRepository.deleteByStudent(id);
        }
        userRepository.deleteById(id);
        redirectAttributes.addFlashAttribute("message",
                account.fullName() + "'s account was deleted.");
        return "redirect:/teacher/admin";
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
