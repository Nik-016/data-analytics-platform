package com.datatool.shared.dto;

import java.time.Instant;
import java.util.List;

/**
 * Standard "is this service alive and am I authenticated?" response returned by
 * each service's {@code /api/<service>/status} endpoint. Useful for Phase 1
 * smoke tests: calling it without a token returns 401, with a valid token it
 * returns this body, proving both routing and per-service JWT enforcement.
 */
public record ServiceStatusResponse(String service, String status, String user,
                                    List<String> roles, Instant timestamp) {
}
