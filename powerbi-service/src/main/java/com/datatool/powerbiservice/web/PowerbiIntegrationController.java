package com.datatool.powerbiservice.web;

import com.datatool.powerbiservice.service.PowerbiAdapter;
import com.datatool.shared.dto.CreateIntegrationJobRequest;
import com.datatool.shared.dto.ExecutionResult;
import com.datatool.shared.dto.IntegrationResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

/**
 * Power BI integration endpoints. {@code POST /api/powerbi/jobs} is the Phase 4
 * push-by-ID endpoint. {@code POST /api/powerbi/executions} is the file-based
 * execution endpoint used by the Analytics Consumer: it accepts the exported
 * dataset as a multipart file and returns a REAL analysis output (mock mode,
 * flagged) or an honest error (real mode unconfigured).
 */
@RestController
@RequestMapping("/api/powerbi")
public class PowerbiIntegrationController {

    private static final MediaType CSV = MediaType.parseMediaType("text/csv");

    private final PowerbiAdapter adapter;

    public PowerbiIntegrationController(PowerbiAdapter adapter) {
        this.adapter = adapter;
    }

    @PostMapping("/jobs")
    public IntegrationResult push(@Valid @RequestBody CreateIntegrationJobRequest request,
                                  Authentication authentication) {
        return adapter.push(request.targetDataJobId(), authentication.getName());
    }

    @PostMapping(value = "/executions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<byte[]> execute(
            @RequestParam("file") MultipartFile file,
            @RequestParam("targetDataJobId") String targetDataJobId,
            @RequestParam(value = "totalRecords", required = false, defaultValue = "-1") int totalRecords,
            @RequestParam(value = "validRecords", required = false, defaultValue = "-1") int validRecords,
            @RequestParam(value = "invalidRecords", required = false, defaultValue = "-1") int invalidRecords,
            Authentication authentication) throws IOException {

        ExecutionResult result = adapter.execute(
                file.getBytes(), file.getOriginalFilename(),
                targetDataJobId, authentication.getName(),
                totalRecords, validRecords, invalidRecords);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(CSV);
        headers.set("X-Platform", "powerbi");
        headers.set("X-Resource-Id", result.resourceId());
        headers.set("X-Mock", String.valueOf(result.mock()));
        headers.set("X-Output-Filename", result.outputFilename());
        if (result.resourceUrl() != null) {
            headers.set("X-Resource-Url", result.resourceUrl());
        }
        headers.set("X-Summary", result.summary());
        headers.setContentLength(result.output().length);

        return ResponseEntity.ok().headers(headers).body(result.output());
    }
}
