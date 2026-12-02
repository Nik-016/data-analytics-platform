package com.datatool.shared.enums;

/**
 * Analytics platforms supported by the tool. The Analytics Consumer uses this
 * enum to dispatch a job to the correct integration service.
 */
public enum AnalyticsPlatform {
    KNIME,
    POWERBI,
    TABLEAU,
    ACE
}
