package com.demo.data.exception;

/** Business-rule failure (bad file, unknown config, job not found). -> HTTP 400. */
public class ApiException extends RuntimeException {
    public ApiException(String message) {
        super(message);
    }
}
