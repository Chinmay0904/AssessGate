package com.assessify.controller;

import com.assessify.dto.AnswerSaveRequest;
import com.assessify.dto.AnswerSaveResponse;
import com.assessify.dto.ExamView;
import com.assessify.dto.ResultResponse;
import com.assessify.exception.BusinessException;
import com.assessify.model.ExamAttempt;
import com.assessify.security.CurrentUser;
import com.assessify.service.AttemptService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The active examination page, answer autosave and submission.
 *
 * <p>The page only renders the server stored expiry. JavaScript displays a countdown, but every write is
 * validated against the server clock, so changing browser variables cannot extend an attempt.</p>
 */
@Controller
public class ExamController {

    private final AttemptService attemptService;

    public ExamController(AttemptService attemptService) {
        this.attemptService = attemptService;
    }

    @GetMapping("/student/attempts/{attemptId}")
    public String exam(@PathVariable long attemptId, Authentication authentication, Model model) {
        long studentId = CurrentUser.id(authentication);
        ExamAttempt attempt = attemptService.requireOwned(attemptId, studentId);

        if (attempt.status().isFinalized()) {
            return "redirect:/student/attempts/" + attemptId + "/result";
        }
        if (attempt.isExpired(OffsetDateTime.now())) {
            attemptService.expireIfDue(attemptId);
            return "redirect:/student/attempts/" + attemptId + "/result";
        }

        ExamView view = attemptService.buildExamView(attempt);
        model.addAttribute("view", view);
        model.addAttribute("expiresAtMillis", attempt.expiresAt().toInstant().toEpochMilli());
        model.addAttribute("serverNowMillis", System.currentTimeMillis());
        return "student/exam";
    }

    @GetMapping("/student/attempts/{attemptId}/time")
    @ResponseBody
    public Map<String, Long> remaining(@PathVariable long attemptId, Authentication authentication) {
        ExamAttempt attempt = attemptService.requireOwned(attemptId, CurrentUser.id(authentication));
        long millis = attempt.expiresAt().toInstant().toEpochMilli() - System.currentTimeMillis();
        return Map.of("remainingMillis", attempt.status().isFinalized() ? 0L : Math.max(0L, millis));
    }

    @PostMapping(value = "/student/attempts/{attemptId}/answers",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Object> saveAnswer(@PathVariable long attemptId,
                                             @RequestBody AnswerSaveRequest request,
                                             Authentication authentication) {
        try {
            AnswerSaveResponse response = attemptService.saveAnswer(
                    attemptId, CurrentUser.id(authentication), request.questionId(), request.optionId(), request.revision());
            if ("EXPIRED".equals(response.status())) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                        "status", "EXPIRED",
                        "message", "Time is up. Your examination has been submitted and graded.",
                        "redirect", "/student/attempts/" + attemptId + "/result"));
            }
            return ResponseEntity.ok(response);
        } catch (BusinessException ex) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "REJECTED");
            body.put("message", ex.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
        }
    }

    @PostMapping("/student/attempts/{attemptId}/submit")
    public String submit(@PathVariable long attemptId, Authentication authentication,
                         RedirectAttributes redirectAttributes) {
        ResultResponse result = attemptService.submit(attemptId, CurrentUser.id(authentication));
        redirectAttributes.addFlashAttribute("message",
                "Your examination was submitted and graded automatically.");
        return "redirect:/student/attempts/" + result.attemptId() + "/result";
    }
}
