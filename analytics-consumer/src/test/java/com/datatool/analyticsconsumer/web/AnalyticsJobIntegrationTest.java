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
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 4 analytics-consumer flow on H2: create a job (202 QUEUED), the sync
 * executor runs the orchestrator immediately against a mocked
 * {@link DataServiceClient} (generateReport + downloadReport) and
 * {@link IntegrationServiceClient} (platform push), with a real LOCAL
 * {@link com.datatool.shared.storage.StorageService}. The job ends COMPLETED
 * (with stored output) or FAILED/TIMED_OUT. A fresh RSA keypair lets the
 * analytics-consumer JWT verifier accept tokens signed in the test.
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

    // data-service and the platform services are not running; both inter-service
    // clients are mocked. StorageService is real (LOCAL fallback).
    @MockBean private DataServiceClient dataServiceClient;
    @MockBean private IntegrationServiceClient integrationServiceClient;

    private void stubDataJob(String dataJobId, long reportId, String filename) {
        ReportResponse report = new ReportResponse(reportId, dataJobId, filename, "LOCAL",
                "/tmp/" + filename, 2, 0, 5L, "alice", Instant.now());
        when(dataServiceClient.generateReport(eq(dataJobId), anyString())).thenReturn(report);
        when(dataServiceClient.downloadReport(anyString(), any(), anyString()))
                .thenReturn(new byte[]{1, 2, 3, 4, 5});
    }

    @Test
    void generateReportJobStoresOutputAndCompletes() throws Exception {
        stubDataJob("data-job-1", 1L, "report.xlsx");

        MvcResult result = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"data-job-1\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.type").value("GENERATE_REPORT"))
                .andExpect(jsonPath("$.platform").doesNotExist())
                .andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(), "$.jobId");

        // sync executor -> orchestrator already ran -> COMPLETED with stored output
        mvc.perform(get("/api/analytics/jobs/" + jobId)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.result.type").value("GENERATE_REPORT"))
                .andExpect(jsonPath("$.result.inputReport.filename").value("report.xlsx"))
                .andExpect(jsonPath("$.result.output.size").value(5))
                .andExpect(jsonPath("$.outputFilename").value("report.xlsx"))
                .andExpect(jsonPath("$.outputSize").value(5));
    }

    @Test
    void generateReportJobOutputCanBeDownloaded() throws Exception {
        stubDataJob("data-job-1", 1L, "report.xlsx");

        MvcResult result = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"data-job-1\"}"))
                .andExpect(status().isAccepted()).andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(), "$.jobId");

        // wait for COMPLETED (sync executor)
        mvc.perform(get("/api/analytics/jobs/" + jobId)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // download the stored output
        mvc.perform(get("/api/analytics/jobs/" + jobId + "/output/download")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("report.xlsx")))
                .andReturn();

        // cross-user download is rejected
        mvc.perform(get("/api/analytics/jobs/" + jobId + "/output/download")
                        .header("Authorization", "Bearer " + token("bob", List.of("USER"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void pushToPowerbiCompletesWithoutFileOutput() throws Exception {
        stubDataJob("data-job-9", 9L, "report.xlsx");
        IntegrationResult pushed = new IntegrationResult("powerbi", "ds-1",
                "https://app.powerbi.com/datasets/ds-1", true, "{}", Instant.now());
        when(integrationServiceClient.push(eq("powerbi"), eq("data-job-9"), anyString())).thenReturn(pushed);

        MvcResult result = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"data-job-9\",\"type\":\"PUSH_TO_POWERBI\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.type").value("PUSH_TO_POWERBI"))
                .andExpect(jsonPath("$.platform").value("powerbi"))
                .andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(), "$.jobId");

        mvc.perform(get("/api/analytics/jobs/" + jobId)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.result.platform").value("powerbi"))
                .andExpect(jsonPath("$.externalExecutionId").value("ds-1"))
                .andExpect(jsonPath("$.outputFilename").doesNotExist());
    }

    @Test
    void pushToKnimeFailsWhenOutputMissing() throws Exception {
        stubDataJob("data-job-2", 2L, "report.xlsx");
        IntegrationResult pushed = new IntegrationResult("knime", "wf-1",
                "http://knime/rest/v4/jobs/wf-1", true, "{}", Instant.now());
        when(integrationServiceClient.push(eq("knime"), eq("data-job-2"), anyString())).thenReturn(pushed);

        MvcResult result = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"data-job-2\",\"type\":\"PUSH_TO_KNIME\"}"))
                .andExpect(status().isAccepted()).andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(), "$.jobId");

        // KNIME expects a file output; mock mode produces none -> FAILED (not COMPLETED).
        mvc.perform(get("/api/analytics/jobs/" + jobId)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorMessage", org.hamcrest.Matchers.containsString("no output")));
    }

    @Test
    void dataServiceFailureMarksJobFailed() throws Exception {
        when(dataServiceClient.generateReport(eq("bad"), anyString()))
                .thenThrow(new RuntimeException("data-service down"));

        MvcResult result = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"bad\"}"))
                .andExpect(status().isAccepted()).andReturn();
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
        stubDataJob("x", 1L, "r.xlsx");

        MvcResult created = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"x\"}"))
                .andExpect(status().isAccepted()).andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                created.getResponse().getContentAsString(), "$.jobId");

        mvc.perform(get("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].jobId").exists());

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
    void unknownTypeIsRejectedAtCreation() throws Exception {
        mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"x\",\"type\":\"BOGUS\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void downloadOutputWithoutTokenIsUnauthorized() throws Exception {
        // The analytics output download endpoint requires authentication.
        mvc.perform(get("/api/analytics/jobs/any-job/output/download"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void crossUserListExcludesOtherUsersJob() throws Exception {
        stubDataJob("alice-only", 1L, "r.xlsx");
        MvcResult created = mvc.perform(post("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDataJobId\":\"alice-only\"}"))
                .andExpect(status().isAccepted()).andReturn();
        String aliceJobId = com.jayway.jsonpath.JsonPath.read(
                created.getResponse().getContentAsString(), "$.jobId");

        // bob's list is owner-filtered and must NOT contain alice's analytics job.
        mvc.perform(get("/api/analytics/jobs")
                        .header("Authorization", "Bearer " + token("bob", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.jobId == '" + aliceJobId + "')]")
                        .value(org.hamcrest.Matchers.hasSize(0)));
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
