package com.datatool.shared.storage;

/**
 * Logical category of a stored file. Determines the top-level directory used by
 * {@link StorageService} so processed Excel reports, analytics inputs and
 * analytics outputs are kept in separate, organized trees.
 */
public enum StorageCategory {
    /** Processed Excel report generated from a CSV job. */
    REPORT("reports"),
    /** Input file handed to an analytics platform. */
    ANALYTICS_INPUT("analytics-input"),
    /** Output file retrieved from an analytics platform. */
    ANALYTICS_OUTPUT("analytics-output");

    private final String directory;

    StorageCategory(String directory) {
        this.directory = directory;
    }

    public String directory() {
        return directory;
    }
}
