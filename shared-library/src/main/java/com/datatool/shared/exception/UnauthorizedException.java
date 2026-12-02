package com.datatool.shared.exception;

/** Thrown when authentication fails (bad credentials, missing token). Maps to HTTP 401. */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
