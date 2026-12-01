package com.leap.library.exception;

/** The request is well-formed but breaks a library rule. Mapped to 400 by ApiExceptionHandler. */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
