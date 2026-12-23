package com.datatool.aceservice.service;

import com.datatool.aceservice.config.AceProperties;
import com.datatool.shared.dto.IntegrationResult;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit test for {@link AceAdapter} in mock mode (the default). */
class AceAdapterTest {

    @Test
    void mockRunReturnsSimulatedResult() {
        AceProperties properties = new AceProperties(); // mock=true by default
        AceAdapter adapter = new AceAdapter(properties, new RestTemplate());

        IntegrationResult result = adapter.push("dj-1", "alice");

        assertThat(result.platform()).isEqualTo("ace");
        assertThat(result.mock()).isTrue();
        assertThat(result.resourceId()).isNotBlank();
        assertThat(result.resourceUrl()).contains("/runs/");
        assertThat(result.rawResponse()).contains("simulated");
        assertThat(result.pushedAt()).isNotNull();
    }
}
