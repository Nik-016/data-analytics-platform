package com.datatool.shared.exception;

/** Thrown when the client sends malformed or invalid input. Maps to HTTP 400. */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
