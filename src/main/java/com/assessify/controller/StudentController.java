package com.assessify.controller;

import com.assessify.dto.PasswordChangeRequest;
import com.assessify.dto.QuizSummary;
import com.assessify.dto.ProfileUpdateRequest;
import com.assessify.exception.BusinessException;
import com.assessify.model.Quiz;
import com.assessify.model.User;
import com.assessify.security.CurrentUser;
import com.assessify.service.AttemptService;
import com.assessify.service.QuestionService;
import com.assessify.service.StudentService;
import com.assessify.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Student facing pages. Every attempt and result lookup is bound to the authenticated student id.
 */
@Controller
@RequestMapping("/student")
public class StudentController {

    private final StudentService studentService;
    private final AttemptService attemptService;
    private final QuestionService questionService;
    private final UserService userService;

    public StudentController(StudentService studentService,
                             AttemptService attemptService,
                             QuestionService questionService,
                             UserService userService) {
        this.studentService = studentService;
        this.attemptService = attemptService;
        this.questionService = questionService;
        this.userService = userService;
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        long studentId = CurrentUser.id(authentication);
        model.addAttribute("user", CurrentUser.user(authentication));
        model.addAttribute("dashboard", studentService.dashboard(studentId));
        return "student/dashboard";
    }

    @GetMapping("/results")
    public String results(Authentication authentication, Model model) {
        model.addAttribute("results", studentService.results(CurrentUser.id(authentication)));
        return "student/results";
    }

    @GetMapping("/exams")
    public String exams(Authentication authentication, Model model) {
        model.addAttribute("exams", studentService.availableExams(CurrentUser.id(authentication)));
        return "student/exams";
    }

    @GetMapping("/exams/{quizId}/instructions")
    public String instructions(@PathVariable long quizId, Authentication authentication, Model model) {
        long studentId = CurrentUser.id(authentication);
        Quiz quiz = studentService.requirePublished(quizId);
        QuizSummary summary = studentService.summaryForStudent(quizId, studentId);
        model.addAttribute("quiz", quiz);
        model.addAttribute("summary", summary);
        model.addAttribute("questionCount", questionService.questionCount(quizId));
        model.addAttribute("totalMarks", questionService.totalMarks(quizId));
        return "student/instructions";
    }

    @PostMapping("/exams/{quizId}/start")
    public String start(@PathVariable long quizId, Authentication authentication,
                        RedirectAttributes redirectAttributes) {
        try {
            long attemptId = attemptService.startOrResume(CurrentUser.id(authentication), quizId);
            redirectAttributes.addFlashAttribute("message",
                    "Your timer is running. Answers save automatically as you select them.");
            return "redirect:/student/attempts/" + attemptId;
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/student/exams";
        }
    }

    @GetMapping("/profile")
    public String profile(Authentication authentication, Model model) {
        User user = CurrentUser.user(authentication);
        if (!model.containsAttribute("profileRequest")) {
            ProfileUpdateRequest profileRequest = new ProfileUpdateRequest();
            profileRequest.setFullName(user.fullName());
            profileRequest.setEmail(user.email());
            model.addAttribute("profileRequest", profileRequest);
        }
        if (!model.containsAttribute("passwordRequest")) {
            model.addAttribute("passwordRequest", new PasswordChangeRequest());
        }
        model.addAttribute("user", user);
        return "student/profile";
    }

    @PostMapping("/profile")
    public String updateProfile(@Valid @ModelAttribute("profileRequest") ProfileUpdateRequest request,
                                BindingResult bindingResult,
                                Authentication authentication,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        long userId = CurrentUser.id(authentication);
        if (bindingResult.hasErrors()) {
            model.addAttribute("user", userService.require(userId));
            if (!model.containsAttribute("passwordRequest")) {
                model.addAttribute("passwordRequest", new PasswordChangeRequest());
            }
            return "student/profile";
        }
        try {
            userService.updateProfile(userId, request);
        } catch (BusinessException ex) {
            bindingResult.rejectValue("email", "profile.email", ex.getMessage());
            return profile(authentication, model);
        }
        redirectAttributes.addFlashAttribute("message", "Profile updated.");
        return "redirect:/student/profile";
    }

    @PostMapping("/profile/password")
    public String changePassword(@Valid @ModelAttribute("passwordRequest") PasswordChangeRequest request,
                                 BindingResult bindingResult,
                                 Authentication authentication,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        long userId = CurrentUser.id(authentication);
        if (bindingResult.hasErrors()) {
            User user = userService.require(userId);
            ProfileUpdateRequest profileRequest = new ProfileUpdateRequest();
            profileRequest.setFullName(user.fullName());
            profileRequest.setEmail(user.email());
            model.addAttribute("profileRequest", profileRequest);
            model.addAttribute("user", user);
            return "student/profile";
        }
        try {
            userService.changePassword(userId, request);
        } catch (BusinessException ex) {
            bindingResult.reject("password.change", ex.getMessage());
            return profile(authentication, model);
        }
        redirectAttributes.addFlashAttribute("message", "Password changed.");
        return "redirect:/student/profile";
    }
}
