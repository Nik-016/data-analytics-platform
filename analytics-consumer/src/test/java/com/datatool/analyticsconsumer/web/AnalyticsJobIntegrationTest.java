package com.datatool.analyticsconsumer.web;

import com.datatool.analyticsconsumer.service.DataServiceClient;
import com.datatool.analyticsconsumer.service.IntegrationServiceClient;
import com.datatool.shared.dto.IntegrationResult;
import com.datatool.shared.dto.ReportResponse;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 3 analytics-consumer flow on H2: create a job (202 QUEUED), the sync
 * executor runs dispatch immediately against a mocked {@link DataServiceClient},
 * and the job ends up COMPLETED (or FAILED on error). A fresh RSA keypair lets
 * the analytics-consumer JWT verifier accept tokens signed in the test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnalyticsJobIntegrationTest {

    private static final KeyPair KEY_PAIR;
    private static final Path PUBLIC_KEY_FILE;

    static {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KEY_PAIR = generator.generateKeyPair();
            PUBLIC_KEY_FILE = Files.createTempFile("analytics-pub", ".pem");
            Files.writeString(PUBLIC_KEY_FILE, toPem("PUBLIC KEY", KEY_PAIR.getPublic().getEncoded()),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Could not generate test RSA keypair", e);
        }
    }

    @DynamicPropertySource
    static void jwtProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.public-key-path", () -> "file:" + PUBLIC_KEY_FILE.toAbsolutePath());
    }

    @Autowired private MockMvc mvc;

    // data-service and the integration services are not running in this test;
    // both inter-service calls are mocked.
    @MockBean private DataServiceClient dataServiceClient;
    @MockBean private IntegrationServiceClient integrationServiceClient;

    @Test
    void createJobCompletesWithReportResult() throws Exception {
        ReportResponse report = new ReportResponse(1L, "data-job-1", "r.xlsx", "LOCAL",
                "/tmp/r.xlsx", 1, 2, 123L, "alice", java.time.Instant.now());
        when(dataServiceClient.generateReport(eq("data-job-1"), anyString())).thenReturn(report);
        when(dataServiceClient.downloadReport(eq("data-job-1"), eq(1L), anyString()))
                .thenReturn(new byte[]{1, 2, 3});

        MvcResult result = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"data-job-1\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.targetDataJobId").value("data-job-1"))
                .andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(), "$.jobId");

        // sync executor -> dispatch already ran -> COMPLETED with the report result
        mvc.perform(get("/api/analytics/jobs/" + jobId)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.result.filename").value("r.xlsx"))
                .andExpect(jsonPath("$.result.location").value("LOCAL"));
    }

    @Test
    void dataServiceFailureMarksJobFailed() throws Exception {
        when(dataServiceClient.generateReport(eq("bad"), anyString()))
                .thenThrow(new RuntimeException("data-service down"));

        MvcResult result = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"bad\"}"))
                .andExpect(status().isAccepted())
                .andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(), "$.jobId");

        mvc.perform(get("/api/analytics/jobs/" + jobId)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorMessage", org.hamcrest.Matchers.containsString("data-service down")));
    }

    @Test
    void jobsAreListedAndOwnerIsolated() throws Exception {
        when(dataServiceClient.generateReport(anyString(), anyString()))
                .thenReturn(new ReportResponse(2L, "x", "r.xlsx", "LOCAL", "/tmp/r", 0, 0, 1L, "alice",
                        java.time.Instant.now()));

        MvcResult created = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"x\"}"))
                .andExpect(status().isAccepted())
                .andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                created.getResponse().getContentAsString(), "$.jobId");

        // alice sees her job in the list
        mvc.perform(get("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].jobId").exists());

        // bob cannot read alice's job (404, not 403)
        mvc.perform(get("/api/analytics/jobs/" + jobId)
                        .header("Authorization", "Bearer " + token("bob", List.of("USER"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void createWithoutTokenIsUnauthorized() throws Exception {
        mvc.perform(post("/api/analytics/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void pushToPowerbiCompletesWithIntegrationResult() throws Exception {
        when(dataServiceClient.exportDataset(eq("data-job-9"), anyString()))
                .thenReturn(new com.datatool.analyticsconsumer.service.DataServiceClient.ExportedFile(
                        new byte[]{'a', ',', 'b'}, "LOCAL", 3, 3, 0));
        IntegrationServiceClient.PlatformExecution exec =
                new IntegrationServiceClient.PlatformExecution(
                        new byte[]{'o', 'u', 't'}, "powerbi-output-1.csv", "ds-1",
                        "https://app.powerbi.com/datasets/ds-1", true,
                        "{\"platform\":\"powerbi\",\"mock\":true}");
        when(integrationServiceClient.executeWithFile(
                eq("powerbi"), eq("data-job-9"), any(byte[].class), anyString(),
                anyInt(), anyInt(), anyInt(), anyString()))
                .thenReturn(exec);

        MvcResult result = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"data-job-9\",\"type\":\"PUSH_TO_POWERBI\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.type").value("PUSH_TO_POWERBI"))
                .andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(), "$.jobId");

        // sync executor -> dispatch already ran -> COMPLETED with the integration result
        mvc.perform(get("/api/analytics/jobs/" + jobId)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.result.platform").value("powerbi"))
                .andExpect(jsonPath("$.result.mock").value(true))
                .andExpect(jsonPath("$.result.resourceUrl", org.hamcrest.Matchers.startsWith("https://app.powerbi.com/")));
    }

    @Test
    void unknownTypeIsRejectedAtCreation() throws Exception {
        mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"x\",\"type\":\"BOGUS\"}"))
                .andExpect(status().isBadRequest());
    }

    private String token(String username, List<String> roles) {
        return Jwts.builder()
                .issuer("data-analytics-tool")
                .subject(username)
                .claim("roles", roles)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(KEY_PAIR.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }

    private static String toPem(String type, byte[] der) {
        String base64 = Base64.getEncoder().encodeToString(der);
        StringBuilder body = new StringBuilder("-----BEGIN " + type + "-----\n");
        for (int i = 0; i < base64.length(); i += 64) {
            body.append(base64, i, Math.min(i + 64, base64.length())).append('\n');
        }
        body.append("-----END ").append(type).append("-----\n");
        return body.toString();
    }
}
