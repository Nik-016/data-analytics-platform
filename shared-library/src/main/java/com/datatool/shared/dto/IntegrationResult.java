package com.datatool.shared.dto;

import java.time.Instant;

/**
 * Outcome of pushing a dataset into an integration platform. Returned by the
 * integration services and stored (as JSON) on the analytics job that
 * orchestrated the push.
 *
 * <p>{@code mock} is {@code true} when the platform was simulated (no real
 * external call) — the default when the platform is not configured. This is
 * surfaced explicitly so callers and the UI never mistake a simulated push for
 * a real one.
 */
public record IntegrationResult(
        String platform,
        String resourceId,
        String resourceUrl,
        boolean mock,
        String rawResponse,
        Instant pushedAt) {
}
