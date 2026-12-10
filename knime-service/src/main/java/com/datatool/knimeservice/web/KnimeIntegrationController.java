package com.datatool.knimeservice.web;

import com.datatool.knimeservice.config.KnimeProperties;
import com.datatool.knimeservice.dto.KnimeExecution;
import com.datatool.knimeservice.service.KnimeAdapter;
import com.datatool.shared.dto.CreateIntegrationJobRequest;
import com.datatool.shared.dto.IntegrationResult;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * KNIME integration endpoints.
 * <ul>
 *   <li>{@code POST /api/knime/jobs} — legacy synchronous push-by-id (Phase 4).</li>
 *   <li>{@code POST /api/knime/executions} — submit the processed Excel + trigger
 *       the configured workflow (multipart {@code file} + {@code targetDataJobId}).</li>
 *   <li>{@code GET /api/knime/executions/{id}/status} — poll the workflow state.</li>
 *   <li>{@code GET /api/knime/executions/{id}/output} — download the workflow's
 *       output file (404 until it is available).</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/knime")
public class KnimeIntegrationController {

    private final KnimeAdapter adapter;
    private final KnimeProperties properties;

    public KnimeIntegrationController(KnimeAdapter adapter, KnimeProperties properties) {
        this.adapter = adapter;
        this.properties = properties;
    }

    @PostMapping("/jobs")
    public IntegrationResult push(@Valid @RequestBody CreateIntegrationJobRequest request,
                                  Authentication authentication) {
        return adapter.push(request.targetDataJobId(), authentication.getName());
    }

    @PostMapping(value = "/executions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public KnimeExecution submit(@RequestParam("file") MultipartFile file,
                                 @RequestParam("targetDataJobId") String targetDataJobId,
                                 Authentication authentication) throws IOException {
        return adapter.submitExecution(file.getBytes(), file.getOriginalFilename(),
                targetDataJobId, authentication.getName());
    }

    @GetMapping("/executions/{id}/status")
    public KnimeExecution status(@PathVariable("id") String executionId) {
        return adapter.poll(executionId);
    }

    @GetMapping("/executions/{id}/output")
    public ResponseEntity<byte[]> output(@PathVariable("id") String executionId) {
        byte[] bytes = adapter.retrieveOutput(executionId);
        if (bytes == null) {
            return ResponseEntity.notFound().build();
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(properties.getOutputFileName(), StandardCharsets.UTF_8).build());
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(bytes.length);
        return ResponseEntity.ok().headers(headers).body(bytes);
    }
}
