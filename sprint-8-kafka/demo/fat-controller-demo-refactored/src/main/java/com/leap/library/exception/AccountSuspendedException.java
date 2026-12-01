package com.leap.library.exception;

/** The member's account is suspended. Mapped to 403 by ApiExceptionHandler. */
public class AccountSuspendedException extends RuntimeException {

    public AccountSuspendedException() {
        super("Member account is suspended");
    }
}
