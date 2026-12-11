package com.assessify.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Converts exceptions into friendly pages. SQL text, stack traces and credentials never reach the browser.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String handleNotFound(ResourceNotFoundException ex, Model model, HttpServletRequest request) {
        log.info("Not found on {}: {}", request.getRequestURI(), ex.getMessage());
        model.addAttribute("status", 404);
        model.addAttribute("title", "We couldn't find that page");
        model.addAttribute("message", ex.getMessage());
        return "error/error";
    }

    @ExceptionHandler(UnauthorizedAccessException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public String handleUnauthorized(UnauthorizedAccessException ex, Model model, HttpServletRequest request) {
        log.warn("Blocked access on {}: {}", request.getRequestURI(), ex.getMessage());
        model.addAttribute("status", 403);
        model.addAttribute("title", "Access denied");
        model.addAttribute("message", ex.getMessage());
        return "error/error";
    }

    @ExceptionHandler(BusinessException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String handleBusiness(BusinessException ex, Model model, HttpServletRequest request) {
        log.info("Business rule rejected {}: {}", request.getRequestURI(), ex.getMessage());
        model.addAttribute("status", 400);
        model.addAttribute("title", "That action isn't possible right now");
        model.addAttribute("message", ex.getMessage());
        return "error/error";
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String handleMissingRoute(Model model) {
        model.addAttribute("status", 404);
        model.addAttribute("title", "We couldn't find that page");
        model.addAttribute("message", "The page you requested does not exist.");
        return "error/error";
    }

    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String handleMissingStaticResource(NoResourceFoundException ex, Model model, HttpServletRequest request) {
        // An unknown URL reaches static-resource handling first, so it must map to 404, not the 500 fallback.
        log.info("No handler for {}: {}", request.getRequestURI(), ex.getMessage());
        model.addAttribute("status", 404);
        model.addAttribute("title", "We couldn't find that page");
        model.addAttribute("message", "The page you requested does not exist.");
        return "error/error";
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    public String handleUnsupportedMethod(HttpRequestMethodNotSupportedException ex, Model model,
                                          HttpServletRequest request) {
        // A known URL called with the wrong verb is a 405, not an internal failure.
        log.info("Method {} not allowed on {}", ex.getMethod(), request.getRequestURI());
        model.addAttribute("status", 405);
        model.addAttribute("title", "That action isn't available here");
        model.addAttribute("message", "This address does not accept that kind of request.");
        return "error/error";
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public String handleUnexpected(Exception ex, Model model, HttpServletRequest request) {
        log.error("Unhandled error on {}", request.getRequestURI(), ex);
        model.addAttribute("status", 500);
        model.addAttribute("title", "Something went wrong");
        model.addAttribute("message", "Please try again. If the problem continues, contact your administrator.");
        return "error/error";
    }
}
