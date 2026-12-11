package com.assessify.controller;

import com.assessify.config.AppProperties;
import com.assessify.dto.QuestionRequest;
import com.assessify.dto.QuizRequest;
import com.assessify.exception.BusinessException;
import com.assessify.enums.QuizStatus;
import com.assessify.model.Question;
import com.assessify.model.Quiz;
import com.assessify.security.CurrentUser;
import com.assessify.service.AttemptService;
import com.assessify.service.QuestionService;
import com.assessify.service.QuizService;
import com.assessify.service.ResultService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * Every action re-resolves the acting teacher from the session and re-checks quiz ownership in the service.
 */
@Controller
@RequestMapping("/teacher")
public class TeacherController {

    private final QuizService quizService;
    private final QuestionService questionService;
    private final AttemptService attemptService;
    private final ResultService resultService;
    private final AppProperties appProperties;

    public TeacherController(QuizService quizService,
                             QuestionService questionService,
                             AttemptService attemptService,
                             ResultService resultService,
                             AppProperties appProperties) {
        this.quizService = quizService;
        this.questionService = questionService;
        this.attemptService = attemptService;
        this.resultService = resultService;
        this.appProperties = appProperties;
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        long teacherId = CurrentUser.id(authentication);
        model.addAttribute("user", CurrentUser.user(authentication));
        model.addAttribute("dashboard", quizService.dashboard(teacherId));
        model.addAttribute("passPercentage", appProperties.grading().passPercentage());
        return "teacher/dashboard";
    }

    @GetMapping("/quizzes")
    public String quizzes(Authentication authentication, Model model) {
        long teacherId = CurrentUser.id(authentication);
        model.addAttribute("user", CurrentUser.user(authentication));
        model.addAttribute("quizzes", quizService.listOwned(teacherId));
        return "teacher/quizzes";
    }

    @GetMapping("/published")
    public String published(Authentication authentication, Model model) {
        long teacherId = CurrentUser.id(authentication);
        model.addAttribute("user", CurrentUser.user(authentication));
        model.addAttribute("quizzes", quizService.listOwnedByStatus(teacherId, QuizStatus.PUBLISHED));
        return "teacher/published";
    }

    @GetMapping("/quizzes/new")
    public String createForm(Model model) {
        model.addAttribute("quizRequest", new QuizRequest());
        model.addAttribute("mode", "create");
        model.addAttribute("quiz", null);
        return "teacher/quiz-form";
    }

    @PostMapping("/quizzes")
    public String create(@Valid @ModelAttribute("quizRequest") QuizRequest request,
                         BindingResult bindingResult,
                         Authentication authentication,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("mode", "create");
            model.addAttribute("quiz", null);
            return "teacher/quiz-form";
        }
        long quizId = quizService.create(CurrentUser.id(authentication), request);
        redirectAttributes.addFlashAttribute("message",
                "Examination created as a draft. Add its questions next.");
        return "redirect:/teacher/quizzes/" + quizId + "/questions";
    }

    @GetMapping("/quizzes/{quizId}/edit")
    public String editForm(@PathVariable long quizId, Authentication authentication, Model model) {
        Quiz quiz = quizService.requireOwned(quizId, CurrentUser.id(authentication));
        QuizRequest request = new QuizRequest();
        request.setTitle(quiz.title());
        request.setDescription(quiz.description());
        request.setDurationMinutes(quiz.durationMinutes());
        request.setMaxAttempts(quiz.maxAttempts());
        model.addAttribute("quiz", quiz);
        model.addAttribute("quizRequest", request);
        model.addAttribute("mode", "edit");
        return "teacher/quiz-form";
    }

    @PostMapping("/quizzes/{quizId}")
    public String update(@PathVariable long quizId,
                         @Valid @ModelAttribute("quizRequest") QuizRequest request,
                         BindingResult bindingResult,
                         Authentication authentication,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        long teacherId = CurrentUser.id(authentication);
        Quiz quiz = quizService.requireOwned(quizId, teacherId);
        if (bindingResult.hasErrors()) {
            model.addAttribute("quiz", quiz);
            model.addAttribute("mode", "edit");
            return "teacher/quiz-form";
        }
        quizService.update(teacherId, quizId, request);
        redirectAttributes.addFlashAttribute("message", "Examination details saved.");
        return "redirect:/teacher/quizzes/" + quizId + "/questions";
    }

    @PostMapping("/quizzes/{quizId}/publish")
    public String publish(@PathVariable long quizId, Authentication authentication,
                          RedirectAttributes redirectAttributes) {
        try {
            quizService.publish(CurrentUser.id(authentication), quizId);
            redirectAttributes.addFlashAttribute("message",
                    "Examination published. Students can now attempt it.");
            return "redirect:/teacher/quizzes/" + quizId + "/preview";
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/teacher/quizzes/" + quizId + "/questions";
        }
    }

    @PostMapping("/quizzes/{quizId}/archive")
    public String archive(@PathVariable long quizId, Authentication authentication,
                          RedirectAttributes redirectAttributes) {
        try {
            quizService.archive(CurrentUser.id(authentication), quizId);
            redirectAttributes.addFlashAttribute("message",
                    "Examination archived. It no longer accepts new attempts, but existing results are kept.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/teacher/quizzes";
    }

    @PostMapping("/quizzes/{quizId}/delete")
    public String delete(@PathVariable long quizId, Authentication authentication,
                         RedirectAttributes redirectAttributes) {
        try {
            quizService.deleteDraft(CurrentUser.id(authentication), quizId);
            redirectAttributes.addFlashAttribute("message", "Draft examination deleted.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/teacher/quizzes";
    }

    @GetMapping("/quizzes/{quizId}/questions")
    public String questions(@PathVariable long quizId, Authentication authentication, Model model) {
        long teacherId = CurrentUser.id(authentication);
        Quiz quiz = quizService.requireOwned(quizId, teacherId);
        List<Question> questions = questionService.listQuestions(quizId);
        model.addAttribute("quiz", quiz);
        model.addAttribute("questions", questions);
        if (!model.containsAttribute("questionRequest")) {
            model.addAttribute("questionRequest", new QuestionRequest());
        }
        model.addAttribute("totalMarks", questionService.totalMarks(quizId));
        model.addAttribute("publishProblems", questionService.validationProblems(quizId));
        return "teacher/questions";
    }

    @PostMapping("/quizzes/{quizId}/questions")
    public String addQuestion(@PathVariable long quizId,
                              @Valid @ModelAttribute("questionRequest") QuestionRequest request,
                              BindingResult bindingResult,
                              Authentication authentication,
                              Model model,
                              RedirectAttributes redirectAttributes) {
        long teacherId = CurrentUser.id(authentication);
        Quiz quiz = quizService.requireOwned(quizId, teacherId);
        if (bindingResult.hasErrors()) {
            model.addAttribute("quiz", quiz);
            model.addAttribute("questions", questionService.listQuestions(quizId));
            model.addAttribute("totalMarks", questionService.totalMarks(quizId));
            model.addAttribute("publishProblems", questionService.validationProblems(quizId));
            return "teacher/questions";
        }
        questionService.addQuestion(teacherId, quizId, request);
        redirectAttributes.addFlashAttribute("message", "Question added.");
        return "redirect:/teacher/quizzes/" + quizId + "/questions";
    }

    @PostMapping("/quizzes/{quizId}/questions/{questionId}")
    public String updateQuestion(@PathVariable long quizId,
                                 @PathVariable long questionId,
                                 @Valid @ModelAttribute("questionRequest") QuestionRequest request,
                                 BindingResult bindingResult,
                                 Authentication authentication,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        long teacherId = CurrentUser.id(authentication);
        Quiz quiz = quizService.requireOwned(quizId, teacherId);
        if (bindingResult.hasErrors()) {
            model.addAttribute("quiz", quiz);
            model.addAttribute("questions", questionService.listQuestions(quizId));
            model.addAttribute("totalMarks", questionService.totalMarks(quizId));
            model.addAttribute("publishProblems", questionService.validationProblems(quizId));
            model.addAttribute("editQuestionId", questionId);
            return "teacher/questions";
        }
        questionService.updateQuestion(teacherId, quizId, questionId, request);
        redirectAttributes.addFlashAttribute("message", "Question updated.");
        return "redirect:/teacher/quizzes/" + quizId + "/questions";
    }

    @PostMapping("/quizzes/{quizId}/questions/{questionId}/move")
    public String moveQuestion(@PathVariable long quizId,
                               @PathVariable long questionId,
                               @RequestParam String direction,
                               Authentication authentication,
                               RedirectAttributes redirectAttributes) {
        questionService.moveQuestion(CurrentUser.id(authentication), quizId, questionId,
                "up".equals(direction) ? -1 : 1);
        redirectAttributes.addFlashAttribute("message", "Question order updated.");
        return "redirect:/teacher/quizzes/" + quizId + "/questions";
    }

    @PostMapping("/quizzes/{quizId}/questions/{questionId}/delete")
    public String deleteQuestion(@PathVariable long quizId,
                                 @PathVariable long questionId,
                                 Authentication authentication,
                                 RedirectAttributes redirectAttributes) {
        questionService.deleteQuestion(CurrentUser.id(authentication), quizId, questionId);
        redirectAttributes.addFlashAttribute("message", "Question removed.");
        return "redirect:/teacher/quizzes/" + quizId + "/questions";
    }

    @GetMapping("/quizzes/{quizId}/preview")
    public String preview(@PathVariable long quizId, Authentication authentication, Model model) {
        long teacherId = CurrentUser.id(authentication);
        Quiz quiz = quizService.requireOwned(quizId, teacherId);
        model.addAttribute("quiz", quiz);
        model.addAttribute("questions", questionService.listQuestions(quizId));
        model.addAttribute("totalMarks", questionService.totalMarks(quizId));
        model.addAttribute("publishProblems", questionService.validationProblems(quizId));
        return "teacher/preview";
    }

    @GetMapping("/quizzes/{quizId}/attempts")
    public String attempts(@PathVariable long quizId,
                           @RequestParam(defaultValue = "1") String page,
                           Authentication authentication,
                           Model model) {
        long teacherId = CurrentUser.id(authentication);
        Quiz quiz = quizService.requireOwned(quizId, teacherId);
        int safePage = com.assessify.util.ValidationUtils.pageOrDefault(page, 1);
        model.addAttribute("quiz", quiz);
        model.addAttribute("attempts", quizService.attemptsForQuiz(teacherId, quizId, safePage, 10));
        model.addAttribute("passPercentage", appProperties.grading().passPercentage());
        return "teacher/attempts";
    }

    @GetMapping("/attempts/{attemptId}")
    public String attemptDetail(@PathVariable long attemptId, Authentication authentication, Model model) {
        model.addAttribute("result", resultService.forTeacher(attemptId, CurrentUser.id(authentication)));
        return "teacher/attempt-detail";
    }
}
