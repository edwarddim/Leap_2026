package com.leap.library.exception;

/**
 * The request clashes with the current state (no copies left, already returned,
 * already on loan). Mapped to 409 by ApiExceptionHandler.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
