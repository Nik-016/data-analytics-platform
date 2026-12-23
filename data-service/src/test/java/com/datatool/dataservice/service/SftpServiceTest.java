package com.datatool.dataservice.service;

import com.datatool.dataservice.config.SftpProperties;
import com.datatool.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SftpServiceTest {

    @TempDir
    Path tmp;

    @Test
    void disabledSftpWritesLocalFallbackAndReportsLocalLocation() throws Exception {
        SftpProperties props = new SftpProperties();
        props.setEnabled(false);
        props.setLocalFallbackDir(tmp.toString());

        SftpService.UploadResult result = new SftpService(props)
                .upload("a,b\n1,2\n".getBytes(StandardCharsets.UTF_8), "export.csv", "job-123");

        assertThat(result.location()).isEqualTo("LOCAL");
        Path expected = tmp.resolve("job-123").resolve("export.csv");
        assertThat(Path.of(result.path())).isEqualTo(expected.toAbsolutePath());
        assertThat(Files.readString(expected)).isEqualTo("a,b\n1,2\n");
    }

    @Test
    void localDownloadSupportsJobSpecificNestedDirectory() throws Exception {
        SftpProperties props = new SftpProperties();
        props.setLocalFallbackDir(tmp.toString());
        SftpService service = new SftpService(props);

        byte[] content = "id,name\n1,Alice\n".getBytes(StandardCharsets.UTF_8);
        SftpService.UploadResult uploaded = service.upload(content, "export.csv", "job-123");

        byte[] downloaded = service.download(
                uploaded.location(), uploaded.path(), "export.csv");

        assertThat(downloaded).isEqualTo(content);
    }

    @Test
    void localDownloadSupportsRootLevelFiles() {
        SftpProperties props = new SftpProperties();
        props.setLocalFallbackDir(tmp.toString());
        SftpService service = new SftpService(props);

        byte[] content = "report".getBytes(StandardCharsets.UTF_8);
        SftpService.UploadResult uploaded = service.upload(content, "report.xlsx");

        assertThat(service.download(uploaded.location(), uploaded.path(), "report.xlsx"))
                .isEqualTo(content);
    }

    @Test
    void subDirectoryCannotEscapeTheBaseDirectory() {
        SftpProperties props = new SftpProperties();
        props.setLocalFallbackDir(tmp.toString());

        SftpService.UploadResult result = new SftpService(props)
                .upload(new byte[]{1}, "f.csv", "../../etc");

        assertThat(Path.of(result.path()).normalize().startsWith(tmp.toAbsolutePath().normalize()))
                .isTrue();
    }

    @Test
    void invalidFilenameIsRejected() {
        SftpProperties props = new SftpProperties();
        props.setLocalFallbackDir(tmp.toString());

        assertThatThrownBy(() ->
                new SftpService(props).upload(new byte[]{1}, "../outside.csv"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid export filename");
    }

    @Test
    void localDownloadRejectsPathOutsideConfiguredDirectory() {
        SftpProperties props = new SftpProperties();
        props.setLocalFallbackDir(tmp.resolve("reports").toString());

        assertThatThrownBy(() -> new SftpService(props).download(
                "LOCAL", tmp.resolve("outside.csv").toString(), "outside.csv"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void localDownloadRejectsMismatchedFilename() throws Exception {
        SftpProperties props = new SftpProperties();
        props.setLocalFallbackDir(tmp.toString());

        Path file = tmp.resolve("actual.csv");
        Files.writeString(file, "data");

        assertThatThrownBy(() -> new SftpService(props).download(
                "LOCAL", file.toString(), "different.csv"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void localDownloadRejectsSymbolicLinkWhenSupported() throws Exception {
        SftpProperties props = new SftpProperties();
        props.setLocalFallbackDir(tmp.resolve("reports").toString());

        Path base = tmp.resolve("reports");
        Files.createDirectories(base);
        Path outside = tmp.resolve("outside.csv");
        Files.writeString(outside, "secret");
        Path link = base.resolve("linked.csv");

        try {
            Files.createSymbolicLink(link, outside);
        } catch (UnsupportedOperationException | java.io.IOException
                 | SecurityException e) {
            return;
        }

        assertThatThrownBy(() -> new SftpService(props).download(
                "LOCAL", link.toString(), "linked.csv"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void invalidSftpRemotePathIsRejectedBeforeConnecting() {
        SftpProperties props = new SftpProperties();
        props.setEnabled(true);
        props.setBaseDir("/data-analytics/reports");

        assertThatThrownBy(() -> new SftpService(props).download(
                "SFTP", "/data-analytics/reports/job-1/../secret.csv", "secret.csv"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void nestedSftpRemotePathIsAcceptedByPathValidation() {
        SftpProperties props = new SftpProperties();
        props.setEnabled(true);
        props.setBaseDir("/data-analytics/reports");
        props.setHost("localhost");
        props.setUser("u");
        props.setPassword("p");
        props.setStrictHostKeyChecking(true);

        // The path passes validation; connection setup then fails because no
        // known_hosts file was configured. This proves nested paths are accepted.
        assertThatThrownBy(() -> new SftpService(props).download(
                "SFTP", "/data-analytics/reports/job-123/export.csv", "export.csv"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SFTP_KNOWN_HOSTS");
    }

    @Test
    void enabledSftpWithStrictHostKeysButNoKnownHostsFailsBeforeConnecting() {
        SftpProperties props = new SftpProperties();
        props.setEnabled(true);
        props.setHost("localhost");
        props.setUser("u");
        props.setPassword("p");
        props.setStrictHostKeyChecking(true);
        props.setLocalFallbackDir(tmp.toString());

        assertThatThrownBy(() -> new SftpService(props).upload(new byte[]{1}, "f.csv", "job-1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SFTP_KNOWN_HOSTS");

        assertThat(tmp.resolve("job-1")).doesNotExist();
    }

    @Test
    void enabledSftpWithMissingCredentialsFails() {
        SftpProperties props = new SftpProperties();
        props.setEnabled(true);
        props.setLocalFallbackDir(tmp.toString());

        assertThatThrownBy(() -> new SftpService(props).upload(new byte[]{1}, "f.csv"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SFTP_HOST");
    }

    @Test
    void unreachableSftpServerFailsInsteadOfFallingBackToLocal() {
        SftpProperties props = new SftpProperties();
        props.setEnabled(true);
        props.setHost("127.0.0.1");
        props.setPort(1);
        props.setUser("u");
        props.setPassword("p");
        props.setStrictHostKeyChecking(false);
        props.setConnectTimeoutMs(2000);
        props.setLocalFallbackDir(tmp.toString());

        assertThatThrownBy(() -> new SftpService(props).upload(new byte[]{1}, "f.csv", "job-9"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SFTP upload failed");

        assertThat(tmp.resolve("job-9")).doesNotExist();
    }
}
