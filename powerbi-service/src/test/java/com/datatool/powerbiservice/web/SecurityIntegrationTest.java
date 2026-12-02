package com.datatool.powerbiservice.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phase 1 security test for the Power BI service. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
class SecurityIntegrationTest {

    @Autowired private MockMvc mvc;

    @Test
    void statusWithoutTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/api/powerbi/status")).andExpect(status().isUnauthorized());
    }

    @Test
    void statusWithGarbageTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/api/powerbi/status").header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
