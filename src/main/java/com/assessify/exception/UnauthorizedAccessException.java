package com.assessify.exception;

/**
 * Raised when an authenticated user touches a resource they do not own (IDOR protection).
 */
public class UnauthorizedAccessException extends RuntimeException {

    public UnauthorizedAccessException(String message) {
        super(message);
    }

    public static UnauthorizedAccessException notOwner(String what) {
        return new UnauthorizedAccessException("You do not have access to this " + what + ".");
    }
}
