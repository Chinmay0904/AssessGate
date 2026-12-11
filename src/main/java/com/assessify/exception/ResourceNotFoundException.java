package com.assessify.exception;

/**
 * Raised when an entity does not exist or must not be revealed to the caller.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public static ResourceNotFoundException of(String entity, long id) {
        return new ResourceNotFoundException(entity + " " + id + " was not found.");
    }
}
