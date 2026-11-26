package com.demo.auth.exception;

/**
 * Thrown for expected business-rule failures (duplicate username, etc).
 * GlobalExceptionHandler turns it into an HTTP 400 JSON body.
 */
public class ApiException extends RuntimeException {
    public ApiException(String message) {
        super(message);
    }
}
