package com.assessify.exception;

/**
 * A validated request that still violates a business rule. Safe to show to the user.
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
