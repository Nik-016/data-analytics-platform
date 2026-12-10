package com.datatool.dataservice.service;

import com.datatool.shared.exception.ResourceNotFoundException;
import com.datatool.shared.storage.SftpProperties;
import com.datatool.shared.storage.SftpService;
import com.datatool.shared.storage.StorageContext;
import com.datatool.shared.storage.StorageException;
import com.datatool.shared.storage.StorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Exercises the LOCAL branch of {@link SftpService} independently: no Spring
 * context, no SFTP server. Covers upload into organized directories, exists,
 * metadata, download round-trip, missing-file handling and path-traversal
 * prevention.
 */
class LocalStorageTest {

    @TempDir
    Path tempDir;

    private SftpService localService() {
        SftpProperties props = new SftpProperties();
        props.setEnabled(false);
        props.setLocalFallbackDir(tempDir.toAbsolutePath().toString());
        return new SftpService(props);
    }

    @Test
    void uploadWritesFileUnderOrganizedReportDirectory() {
        SftpService svc = localService();
        byte[] data = "hello-report".getBytes();
        StorageService.UploadResult res = svc.upload(data, "report-1.xlsx",
                StorageContext.report("alice", "job-123"));

        assertThat(res.location()).isEqualTo("LOCAL");
        assertThat(res.size()).isEqualTo(data.length);
        assertThat(res.path()).contains("reports").contains("alice").contains("job-123");
        assertThat(Paths.get(res.path())).isRegularFile();
    }

    @Test
    void existsAndMetadataRoundTrip() {
        SftpService svc = localService();
        byte[] data = "metadata".getBytes();
        StorageService.UploadResult res = svc.upload(data, "r.xlsx",
                StorageContext.report("bob", "job-1"));

        assertThat(svc.exists("LOCAL", res.path(), "r.xlsx")).isTrue();
        assertThat(svc.exists("LOCAL", res.path() + "-missing", "r.xlsx")).isFalse();

        StorageService.StorageMetadata md = svc.metadata("LOCAL", res.path(), "r.xlsx");
        assertThat(md.exists()).isTrue();
        assertThat(md.size()).isEqualTo(data.length);
        assertThat(md.lastModified()).isNotNull()
                .isBeforeOrEqualTo(Instant.now().plusSeconds(1));
    }

    @Test
    void downloadReturnsUploadedBytes() {
        SftpService svc = localService();
        byte[] data = "roundtrip".getBytes();
        StorageService.UploadResult res = svc.upload(data, "r.xlsx",
                StorageContext.report("alice", "job-2"));
        assertThat(svc.download("LOCAL", res.path(), "r.xlsx")).isEqualTo(data);
    }

    @Test
    void downloadMissingFileThrowsNotFound() {
        SftpService svc = localService();
        assertThatThrownBy(() -> svc.download("LOCAL",
                Paths.get(tempDir.toString(), "nope.xlsx").toString(), "nope.xlsx"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void pathOutsideStorageRootIsRejected() {
        SftpService svc = localService();
        // A path outside the fallback dir is treated as "not found" (never read).
        assertThatThrownBy(() -> svc.download("LOCAL", "/etc/passwd", "passwd"))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(svc.exists("LOCAL", "/etc/passwd", "passwd")).isFalse();
    }

    @Test
    void analyticsInputAndOutputUseTheirOwnDirectories() {
        SftpService svc = localService();
        StorageService.UploadResult in = svc.upload("in".getBytes(), "in.xlsx",
                StorageContext.analyticsInput("alice", "job-9"));
        StorageService.UploadResult out = svc.upload("out".getBytes(), "out.xlsx",
                StorageContext.analyticsOutput("alice", "POWERBI", "aj-7"));

        assertThat(in.path()).contains("analytics-input").contains("alice").contains("job-9");
        assertThat(out.path()).contains("analytics-output").contains("POWERBI").contains("aj-7");
    }

    @Test
    void uniqueContextsDoNotCollide() {
        SftpService svc = localService();
        StorageService.UploadResult a = svc.upload("a".getBytes(), "r.xlsx",
                StorageContext.report("alice", "job-a"));
        StorageService.UploadResult b = svc.upload("b".getBytes(), "r.xlsx",
                StorageContext.report("alice", "job-b"));

        assertThat(a.path()).isNotEqualTo(b.path());
        assertThat(svc.exists("LOCAL", a.path(), "r.xlsx")).isTrue();
        assertThat(svc.exists("LOCAL", b.path(), "r.xlsx")).isTrue();
        assertThat(svc.download("LOCAL", a.path(), "r.xlsx")).isEqualTo("a".getBytes());
        assertThat(svc.download("LOCAL", b.path(), "r.xlsx")).isEqualTo("b".getBytes());
    }

    @Test
    void unsafeSegmentWithSeparatorIsRejected() {
        SftpService svc = localService();
        assertThatThrownBy(() -> svc.upload("x".getBytes(), "../evil.xlsx",
                StorageContext.report("alice", "job-1")))
                .isInstanceOf(StorageException.class)
                .satisfies(e -> assertThat(((StorageException) e).getReason())
                        .isEqualTo(StorageException.Reason.CONFIG));
    }
}
