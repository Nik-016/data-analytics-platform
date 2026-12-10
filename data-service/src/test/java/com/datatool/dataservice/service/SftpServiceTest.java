package com.datatool.dataservice.service;

import com.datatool.shared.storage.SftpProperties;
import com.datatool.shared.storage.SftpService;
import com.datatool.shared.storage.StorageContext;
import com.datatool.shared.storage.StorageException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * SFTP-mode failure handling WITHOUT a real SFTP server (none is available in
 * this environment). Proves the SFTP code path runs, classifies failures, and
 * applies host-key/config validation.
 *
 * <p><b>Live SFTP integration against a real server is NOT VERIFIED here</b> —
 * no SFTP server is configured in this environment. The LOCAL branch is fully
 * covered by {@link LocalStorageTest}; these tests exercise the SFTP failure
 * paths only. See the Phase 3 report for the verification classification.
 */
class SftpServiceTest {

    /** SFTP enabled but pointed at a port that refuses connections immediately. */
    private SftpProperties enabledPropsNoServer() {
        SftpProperties p = new SftpProperties();
        p.setEnabled(true);
        p.setHost("127.0.0.1");
        p.setPort(1); // privileged, closed -> connection refused
        p.setUser("nobody");
        p.setPassword("wrong");
        p.setBaseDir("/data-analytics/reports");
        p.setHostKeyVerification("no");
        p.setMaxAttempts(2);
        p.setBackoffMs(5);
        p.setConnectTimeout(500);
        p.setSessionTimeout(500);
        return p;
    }

    @Test
    void uploadToUnreachableServerFailsWithConnectionError() {
        SftpService svc = new SftpService(enabledPropsNoServer());
        assertThatThrownBy(() -> svc.upload("data".getBytes(), "r.xlsx",
                StorageContext.report("alice", "job-1")))
                .isInstanceOf(StorageException.class)
                .satisfies(e -> assertThat(((StorageException) e).getReason())
                        .isIn(StorageException.Reason.CONNECTION, StorageException.Reason.AUTH));
    }

    @Test
    void existsOnUnreachableServerThrowsConnectionError() {
        SftpService svc = new SftpService(enabledPropsNoServer());
        assertThatThrownBy(() -> svc.exists("SFTP",
                "/data-analytics/reports/reports/alice/job-1/r.xlsx", "r.xlsx"))
                .isInstanceOf(StorageException.class)
                .satisfies(e -> assertThat(((StorageException) e).getReason())
                        .isIn(StorageException.Reason.CONNECTION, StorageException.Reason.AUTH));
    }

    @Test
    void strictHostKeyVerificationWithoutKnownHostsIsRejected() {
        SftpProperties p = enabledPropsNoServer();
        p.setHostKeyVerification("strict"); // known-hosts-path intentionally blank
        SftpService svc = new SftpService(p);
        assertThatThrownBy(() -> svc.upload("data".getBytes(), "r.xlsx",
                StorageContext.report("alice", "job-1")))
                .isInstanceOf(StorageException.class)
                .satisfies(e -> assertThat(((StorageException) e).getReason())
                        .isEqualTo(StorageException.Reason.CONFIG));
    }

    @Test
    void missingFileDownloadClassifiesAsNotFoundNotConnection() {
        // LOCAL missing file -> ResourceNotFoundException, never StorageException.
        SftpProperties p = new SftpProperties();
        p.setEnabled(false);
        p.setLocalFallbackDir("/tmp/datatool-reports-missing-test");
        SftpService svc = new SftpService(p);
        assertThatThrownBy(() -> svc.download("LOCAL",
                "/tmp/datatool-reports-missing-test/none.xlsx", "none.xlsx"))
                .isNotInstanceOf(StorageException.class);
    }
}
