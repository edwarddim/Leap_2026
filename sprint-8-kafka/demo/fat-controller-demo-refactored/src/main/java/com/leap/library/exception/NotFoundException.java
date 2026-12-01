package com.leap.library.exception;

/** Something the request refers to doesn't exist. Mapped to 404 by ApiExceptionHandler. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String what, Long id) {
        super(what + " " + id + " not found");
    }
}
