package com.datatool.analyticsconsumer.adapter;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Resolves the right {@link AnalyticsAdapter} for a platform name. Each adapter
 * bean registers itself by its {@link AnalyticsAdapter#platform()} value.
 */
@Component
public class AnalyticsAdapterSelector {

    private final Map<String, AnalyticsAdapter> adapters;

    public AnalyticsAdapterSelector(List<AnalyticsAdapter> adapters) {
        this.adapters = adapters.stream()
                .collect(Collectors.toMap(AnalyticsAdapter::platform, Function.identity()));
    }

    /** The adapter for the given platform (e.g. "knime"), or empty if none. */
    public Optional<AnalyticsAdapter> forPlatform(String platform) {
        return Optional.ofNullable(adapters.get(platform));
    }
}
