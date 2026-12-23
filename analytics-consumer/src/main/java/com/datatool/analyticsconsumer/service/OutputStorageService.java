package com.datatool.analyticsconsumer.service;

import com.datatool.shared.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Stores analytics output files locally on the consumer so the owner-scoped
 * download endpoint can serve them. Files are keyed by the analytics job id
 * (which is already owner-verified before any read), and the stored filename is
 * derived server-side from the job id + the platform-supplied filename, so a
 * caller cannot influence the path.
 *
 * <p>The export INPUT file travels via {@code SftpService} on data-service
 * (SFTP when enabled, local fallback otherwise); this store holds the platform
 * OUTPUT file (and the Excel report bytes for GENERATE_REPORT jobs) so the
 * consumer can serve a single uniform download endpoint.
 */
@Service
public class OutputStorageService {

    private static final Logger log = LoggerFactory.getLogger(OutputStorageService.class);

    private final Path baseDir;

    public OutputStorageService(
            @Value("${app.analytics.output-dir:${ANALYTICS_OUTPUT_DIR:/tmp/datatool-analytics-outputs}}")
            String outputDir) {
        this.baseDir = Paths.get(outputDir).toAbsolutePath().normalize();
    }

    /**
     * Store {@code content} under a job-keyed filename and return the stored
     * filename (the original platform/report filename, which the download
     * endpoint combines with the job id to locate the file).
     */
    public String store(String jobId, String filename, byte[] content) {
        String safeName = sanitize(filename);
        try {
            Files.createDirectories(baseDir);
            Path file = pathFor(jobId, safeName);
            Files.write(file, content);
            log.info("Stored analytics output for job {}: {} ({} bytes)", jobId, safeName, content.length);
            return safeName;
        } catch (IOException e) {
            throw new IllegalStateException("Could not store analytics output: " + e.getMessage(), e);
        }
    }

    public byte[] read(String jobId, String filename) {
        String safeName = sanitize(filename);
        Path file = pathFor(jobId, safeName);
        if (!file.startsWith(baseDir)
                || Files.isSymbolicLink(file)
                || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ResourceNotFoundException("Output file not found for job " + jobId);
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new ResourceNotFoundException("Output file not found for job " + jobId);
        }
    }

    private Path pathFor(String jobId, String safeName) {
        String safeJob = sanitize(jobId);
        return baseDir.resolve(safeJob + "-" + safeName).normalize();
    }

    private String sanitize(String name) {
        if (name == null || name.isBlank()) {
            return "output.csv";
        }
        String base = name;
        int slash = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        base = base.replace("\0", "");
        if (base.isBlank()) {
            base = "output.csv";
        }
        return base;
    }
}
