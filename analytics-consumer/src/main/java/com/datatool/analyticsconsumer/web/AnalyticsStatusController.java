package com.datatool.analyticsconsumer.web;

import com.datatool.analyticsconsumer.config.PlatformProperties;
import com.datatool.analyticsconsumer.dto.PlatformInfo;
import com.datatool.shared.dto.ServiceStatusResponse;
import com.datatool.shared.web.AbstractStatusController;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Analytics status + platform-metadata endpoints. The Gateway routes
 * {@code /api/analytics/**} here.
 */
@RestController
@RequestMapping("/api/analytics")
public class AnalyticsStatusController extends AbstractStatusController {

    private static final List<PlatformInfo> PLATFORMS = List.of(
            new PlatformInfo("KNIME", "KNIME", "Workflow-based analytical processing",
                    "PUSH_TO_KNIME", false, false),
            new PlatformInfo("POWERBI", "Power BI",
                    "Business KPIs, semantic models and BI reports",
                    "PUSH_TO_POWERBI", false, false),
            new PlatformInfo("TABLEAU", "Tableau",
                    "Interactive dashboards and visual exploration",
                    "PUSH_TO_TABLEAU", false, false),
            new PlatformInfo("ACE", "ACE",
                    "Internal Analytics Calculation Engine (calculation pipeline)",
                    "PUSH_TO_ACE", false, false));

    private final PlatformProperties platformProperties;

    public AnalyticsStatusController(PlatformProperties platformProperties) {
        this.platformProperties = platformProperties;
    }

    @GetMapping("/status")
    public ServiceStatusResponse status(Authentication authentication) {
        return status("analytics-consumer", authentication);
    }

    /**
     * The analytics platforms available for selection, with their business
     * purpose, submit type, and configured/live-vs-development status. Used by
     * the platform-selection UI so unavailable integrations are never shown as
     * ready for live execution.
     */
    @GetMapping("/platforms")
    public List<PlatformInfo> platforms() {
        Map<String, PlatformProperties.PlatformState> states = platformProperties.getPlatforms();
        return PLATFORMS.stream().map(p -> {
            PlatformProperties.PlatformState st = states == null ? null
                    : states.get(p.id().toLowerCase());
            boolean configured = st != null && st.isConfigured();
            boolean live = st != null && st.isLive();
            return new PlatformInfo(p.id(), p.name(), p.purpose(), p.type(), configured, live);
        }).toList();
    }
}
