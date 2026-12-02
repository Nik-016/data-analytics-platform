package com.datatool.dataservice.service;

import com.datatool.dataservice.config.SftpProperties;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Uploads generated report bytes to an SFTP server, or — when SFTP is disabled
 * — writes them to a local fallback directory so the pipeline works in dev and
 * tests without an SFTP server.
 *
 * <p>The SFTP path itself is not unit/integration-tested here (no SFTP server is
 * available in the sandbox); the local fallback path is covered by tests. The
 * JSch code is standard and runs in the Docker stack.
 */
@Service
public class SftpService {

    private static final Logger log = LoggerFactory.getLogger(SftpService.class);

    /** Where a report ended up and the address to retrieve it. */
    public record UploadResult(String location, String path, long size) {
    }

    private final SftpProperties properties;

    public SftpService(SftpProperties properties) {
        this.properties = properties;
    }

    public UploadResult upload(byte[] data, String filename) {
        if (!properties.isEnabled()) {
            return localFallback(data, filename);
        }
        return sftpUpload(data, filename);
    }

    private UploadResult localFallback(byte[] data, String filename) {
        try {
            Path dir = Paths.get(properties.getLocalFallbackDir());
            Files.createDirectories(dir);
            Path file = dir.resolve(filename);
            Files.write(file, data);
            return new UploadResult("LOCAL", file.toAbsolutePath().toString(), data.length);
        } catch (Exception e) {
            throw new IllegalStateException("Could not write local fallback report: " + e.getMessage(), e);
        }
    }

    private UploadResult sftpUpload(byte[] data, String filename) {
        String remote = properties.getBaseDir() + "/" + filename;
        Session session = null;
        ChannelSftp channel = null;
        try {
            JSch jsch = new JSch();
            if (properties.getPrivateKeyPath() != null && !properties.getPrivateKeyPath().isBlank()) {
                jsch.addIdentity(properties.getPrivateKeyPath());
            }
            session = jsch.getSession(properties.getUser(), properties.getHost(), properties.getPort());
            if (properties.getPassword() != null && !properties.getPassword().isBlank()) {
                session.setPassword(properties.getPassword());
            }
            // Demo convenience: do not fail on unknown host keys. Tighten for production.
            session.setConfig("StrictHostKeyChecking", "no");
            session.connect(10_000);
            channel = (ChannelSftp) session.openChannel("sftp");
            channel.connect(10_000);
            try (InputStream in = new ByteArrayInputStream(data)) {
                channel.put(in, remote);
            }
            log.info("Uploaded report {} ({} bytes) to {}", filename, data.length, remote);
            return new UploadResult("SFTP", remote, data.length);
        } catch (Exception e) {
            throw new IllegalStateException("SFTP upload failed: " + e.getMessage(), e);
        } finally {
            if (channel != null && channel.isConnected()) {
                channel.disconnect();
            }
            if (session != null && session.isConnected()) {
                session.disconnect();
            }
        }
    }
}
