package com.demo.data.controller;

import com.demo.data.dto.JobResponse;
import com.demo.data.dto.StatusUpdateRequest;
import com.demo.data.exception.ApiException;
import com.demo.data.service.JobService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * data-service REST endpoints (routed through the gateway as /api/data/**).
 *
 * The gateway validates the JWT and adds X-User-Name / X-User-Roles headers;
 * we read those to know who is calling. Direct calls to :8082 (during tests)
 * fall back to "anonymous".
 *
 *   POST /api/data/jobs/upload         (auth)  -> run pipeline, return job
 *   GET  /api/data/jobs                (auth)  -> own jobs (admin: all)
 *   GET  /api/data/jobs/{id}           (auth)  -> one job (own or admin)
 *   GET  /api/data/jobs/{id}/status            -> {jobId, status}
 *   PUT  /api/data/jobs/{id}/status    (internal) -> set COMPLETED/FAILED + summary
 */
@RestController
@RequestMapping("/api/data")
public class DataController {

    private final JobService jobService;

    public DataController(JobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping(value = "/jobs/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JobResponse upload(@RequestParam("file") MultipartFile file,
                              @RequestParam(value = "configName", defaultValue = "default") String configName,
                              @RequestHeader(value = "X-User-Name", required = false, defaultValue = "anonymous") String username,
                              @RequestHeader(value = "X-User-Roles", required = false, defaultValue = "") String roles) {
        if (file.isEmpty()) {
            throw new ApiException("Uploaded file is empty");
        }
        try {
            return jobService.upload(file.getOriginalFilename(), configName, file.getInputStream(), username);
        } catch (IOException e) {
            throw new ApiException("Cannot read uploaded file: " + e.getMessage());
        }
    }

    @GetMapping("/jobs")
    public List<JobResponse> list(@RequestHeader(value = "X-User-Name", defaultValue = "anonymous") String username,
                                  @RequestHeader(value = "X-User-Roles", defaultValue = "") String roles) {
        return jobService.list(username, roles.contains("ADMIN"));
    }

    @GetMapping("/jobs/{id}")
    public JobResponse get(@PathVariable Long id,
                           @RequestHeader(value = "X-User-Name", defaultValue = "anonymous") String username,
                           @RequestHeader(value = "X-User-Roles", defaultValue = "") String roles) {
        return jobService.get(id, username, roles.contains("ADMIN"));
    }

    @GetMapping("/jobs/{id}/status")
    public Map<String, Object> status(@PathVariable Long id) {
        return Map.of("jobId", id, "status", jobService.status(id));
    }

    /** Called by analytics-consumer-service (via Eureka) after analysis. */
    @PutMapping("/jobs/{id}/status")
    public JobResponse updateStatus(@PathVariable Long id, @Valid @RequestBody StatusUpdateRequest req) {
        return jobService.updateStatus(id, req);
    }
}
