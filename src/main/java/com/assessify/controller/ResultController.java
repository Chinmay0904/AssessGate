package com.assessify.controller;

import com.assessify.security.CurrentUser;
import com.assessify.service.ResultService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Student result pages. The service refuses attempts owned by anyone else and attempts that are not finalized.
 */
@Controller
@RequestMapping("/student/attempts/{attemptId}")
public class ResultController {

    private final ResultService resultService;

    public ResultController(ResultService resultService) {
        this.resultService = resultService;
    }

    @GetMapping("/result")
    public String result(@PathVariable long attemptId, Authentication authentication, Model model) {
        model.addAttribute("result", resultService.forStudent(attemptId, CurrentUser.id(authentication)));
        return "student/result";
    }

    @GetMapping("/review")
    public String review(@PathVariable long attemptId, Authentication authentication, Model model) {
        model.addAttribute("result", resultService.forStudent(attemptId, CurrentUser.id(authentication)));
        return "student/review";
    }
}
