package com.datatool.shared.dto;

import java.time.Instant;

/**
 * Standard error body returned by every service for any failure. Keeping the
 * shape identical across services lets the frontend handle errors uniformly.
 *
 * @param timestamp when the error happened (UTC)
 * @param status    HTTP status code
 * @param error     short HTTP reason phrase (e.g. "Bad Request")
 * @param message   human-readable detail (never includes secrets/tokens)
 * @param path      request path that triggered the error
 */
public record ApiError(Instant timestamp, int status, String error, String message, String path) {
}
