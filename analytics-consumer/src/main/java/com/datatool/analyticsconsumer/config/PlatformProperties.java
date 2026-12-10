package com.datatool.analyticsconsumer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

/**
 * Per-platform live/configured flags surfaced to the platform-selection UI via
 * {@code GET /api/analytics/platforms}. Defaults to empty (all platforms shown
 * as development / not configured), which is honest for this environment: every
 * integration service runs in mock mode until real credentials are provided.
 *
 * <p>Set in {@code application.yml}, e.g.:
 * <pre>
 * app:
 *   platforms:
 *     knime:
 *       configured: true
 *       live: true
 * </pre>
 */
@ConfigurationProperties(prefix = "app.platforms")
public class PlatformProperties {

    private Map<String, PlatformState> platforms = Map.of();

    public Map<String, PlatformState> getPlatforms() { return platforms; }
    public void setPlatforms(Map<String, PlatformState> platforms) { this.platforms = platforms; }

    public static class PlatformState {
        private boolean configured = false;
        private boolean live = false;

        public boolean isConfigured() { return configured; }
        public void setConfigured(boolean configured) { this.configured = configured; }
        public boolean isLive() { return live; }
        public void setLive(boolean live) { this.live = live; }
    }
}
