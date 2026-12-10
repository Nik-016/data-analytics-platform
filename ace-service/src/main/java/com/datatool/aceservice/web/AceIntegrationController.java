package com.datatool.aceservice.web;

import com.datatool.aceservice.dto.AceResult;
import com.datatool.aceservice.service.AceAdapter;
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

/**
 * ACE integration endpoints.
 * <ul>
 *   <li>{@code POST /api/ace/jobs} — legacy synchronous push-by-id (Phase 4).</li>
 *   <li>{@code POST /api/ace/calculations} — submit the processed Excel to the ACE
 *       calculation pipeline.</li>
 *   <li>{@code GET /api/ace/calculations/{id}/status} — poll the run state.</li>
 *   <li>{@code GET /api/ace/calculations/{id}/output} — the calculation output
 *       (404 until available).</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/ace")
public class AceIntegrationController {

    private final AceAdapter adapter;

    public AceIntegrationController(AceAdapter adapter) {
        this.adapter = adapter;
    }

    @PostMapping("/jobs")
    public IntegrationResult push(@Valid @RequestBody CreateIntegrationJobRequest request,
                                  Authentication authentication) {
        return adapter.push(request.targetDataJobId(), authentication.getName());
    }

    @PostMapping(value = "/calculations", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AceResult submit(@RequestParam("file") MultipartFile file,
                            @RequestParam("targetDataJobId") String targetDataJobId,
                            Authentication authentication) throws IOException {
        return adapter.submitCalculation(file.getBytes(), file.getOriginalFilename(),
                targetDataJobId, authentication.getName());
    }

    @GetMapping("/calculations/{id}/status")
    public AceResult status(@PathVariable("id") String executionId) {
        return adapter.poll(executionId);
    }

    @GetMapping("/calculations/{id}/output")
    public ResponseEntity<byte[]> output(@PathVariable("id") String executionId) {
        byte[] data = adapter.retrieveCalculationOutput(executionId);
        if (data == null) {
            return ResponseEntity.notFound().build();
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("ace-calculation-output", java.nio.charset.StandardCharsets.UTF_8).build());
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(data.length);
        return ResponseEntity.ok().headers(headers).body(data);
    }
}
