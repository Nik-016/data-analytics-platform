package com.datatool.shared.storage;

/**
 * Raised when a storage operation fails for a reason other than the file simply
 * being absent (absent files are reported as
 * {@code ResourceNotFoundException} so they map to HTTP 404). Carries a stable
 * {@link Reason} so callers can distinguish connection, authentication, transfer
 * and configuration failures and map them appropriately (e.g. 503 for a
 * downstream storage outage).
 */
public class StorageException extends RuntimeException {

    public enum Reason {
        /** Could not reach the storage backend (network / timeout). */
        CONNECTION,
        /** Credentials rejected by the storage backend. Not retried. */
        AUTH,
        /** A transfer started but did not complete correctly. */
        TRANSFER,
        /** Invalid configuration (missing known-hosts, unsafe path, etc.). Not retried. */
        CONFIG
    }

    private final Reason reason;

    public StorageException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public StorageException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
