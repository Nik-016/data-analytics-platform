package com.datatool.analyticsconsumer.dto;

/**
 * Analytics platform descriptor for the platform-selection UI. {@code type} is
 * the {@code CreateAnalyticsJobRequest.type} value to submit
 * ({@code PUSH_TO_KNIME/POWERBI/TABLEAU/ACE}). {@code configured} and
 * {@code liveMode} reflect the deployer's setup (default false = development /
 * not configured — honest: no real platform credentials in this environment).
 */
public record PlatformInfo(String id, String name, String purpose, String type,
                           boolean configured, boolean liveMode) {
}
