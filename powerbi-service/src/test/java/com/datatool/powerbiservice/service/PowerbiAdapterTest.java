package com.datatool.powerbiservice.service;

import com.datatool.powerbiservice.config.PowerbiProperties;
import com.datatool.shared.dto.IntegrationResult;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit test for {@link PowerbiAdapter} in mock mode (the default). */
class PowerbiAdapterTest {

    @Test
    void mockPushReturnsSimulatedResult() {
        PowerbiProperties properties = new PowerbiProperties(); // mock=true by default
        PowerbiAdapter adapter = new PowerbiAdapter(properties, new RestTemplate());

        IntegrationResult result = adapter.push("dj-1", "alice");

        assertThat(result.platform()).isEqualTo("powerbi");
        assertThat(result.mock()).isTrue();
        assertThat(result.resourceId()).isNotBlank();
        assertThat(result.resourceUrl()).startsWith("https://app.powerbi.com/");
        assertThat(result.rawResponse()).contains("simulated");
        assertThat(result.pushedAt()).isNotNull();
    }
}
