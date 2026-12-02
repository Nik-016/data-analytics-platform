package com.datatool.shared.enums;

/**
 * Analytics job types. {@code GENERATE_REPORT} produces an XLSX via data-service
 * (Phase 3); the {@code PUSH_TO_*} types push a dataset into the matching
 * integration service (Phase 4). The analytics-consumer routes on this value.
 */
public enum IntegrationType {
    GENERATE_REPORT,
    PUSH_TO_KNIME,
    PUSH_TO_POWERBI,
    PUSH_TO_TABLEAU,
    PUSH_TO_ACE;

    /** Lower-cased platform name for a {@code PUSH_TO_*} type, e.g. {@code powerbi}. */
    public String platform() {
        return name().substring("PUSH_TO_".length()).toLowerCase();
    }
}
