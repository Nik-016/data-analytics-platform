package com.datatool.dataservice.service;

import com.datatool.dataservice.config.SftpProperties;
import com.datatool.shared.exception.ResourceNotFoundException;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;

@Service
public class SftpService {

    private static final Logger log = LoggerFactory.getLogger(SftpService.class);

    public record UploadResult(String location, String path, long size) {}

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

    public byte[] download(String location, String path, String filename) {
        if ("LOCAL".equalsIgnoreCase(location)) {
            return localDownload(path, filename);
        }
        if ("SFTP".equalsIgnoreCase(location)) {
            return sftpDownload(path, filename);
        }
        throw new ResourceNotFoundException("Report file not found");
    }

    private byte[] localDownload(String path, String filename) {
        try {
            Path file = Paths.get(path).toAbsolutePath().normalize();
            Path expectedDir = Paths.get(properties.getLocalFallbackDir())
                    .toAbsolutePath().normalize();

            if (file.getParent() == null
                    || !file.getParent().equals(expectedDir)
                    || !file.getFileName().toString().equals(filename)
                    || Files.isSymbolicLink(file)
                    || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                throw new ResourceNotFoundException("Report file not found");
            }

            return Files.readAllBytes(file);
        } catch (ResourceNotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Could not read local report", e);
        }
    }

    private byte[] sftpDownload(String path, String filename) {
        String expectedPath = properties.getBaseDir() + "/" + filename;
        if (!expectedPath.equals(path)) {
            throw new ResourceNotFoundException("Report file not found");
        }

        Session session = null;
        ChannelSftp channel = null;

        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            JSch jsch = new JSch();

            if (properties.getPrivateKeyPath() != null
                    && !properties.getPrivateKeyPath().isBlank()) {
                jsch.addIdentity(properties.getPrivateKeyPath());
            }

            session = jsch.getSession(
                    properties.getUser(),
                    properties.getHost(),
                    properties.getPort());

            if (properties.getPassword() != null
                    && !properties.getPassword().isBlank()) {
                session.setPassword(properties.getPassword());
            }

            session.setConfig("StrictHostKeyChecking", "no");
            session.connect(10_000);

            channel = (ChannelSftp) session.openChannel("sftp");
            channel.connect(10_000);
            channel.get(path, output);

            return output.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Could not retrieve SFTP report", e);
        } finally {
            if (channel != null && channel.isConnected()) {
                channel.disconnect();
            }
            if (session != null && session.isConnected()) {
                session.disconnect();
            }
        }
    }

    private UploadResult localFallback(byte[] data, String filename) {
        try {
            Path dir = Paths.get(properties.getLocalFallbackDir());
            Files.createDirectories(dir);
            Path file = dir.resolve(filename);
            Files.write(file, data);

            return new UploadResult(
                    "LOCAL", file.toAbsolutePath().toString(), data.length);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Could not write local fallback report: " + e.getMessage(), e);
        }
    }

    private UploadResult sftpUpload(byte[] data, String filename) {
        String remote = properties.getBaseDir() + "/" + filename;
        Session session = null;
        ChannelSftp channel = null;

        try {
            JSch jsch = new JSch();

            if (properties.getPrivateKeyPath() != null
                    && !properties.getPrivateKeyPath().isBlank()) {
                jsch.addIdentity(properties.getPrivateKeyPath());
            }

            session = jsch.getSession(
                    properties.getUser(),
                    properties.getHost(),
                    properties.getPort());

            if (properties.getPassword() != null
                    && !properties.getPassword().isBlank()) {
                session.setPassword(properties.getPassword());
            }

            session.setConfig("StrictHostKeyChecking", "no");
            session.connect(10_000);

            channel = (ChannelSftp) session.openChannel("sftp");
            channel.connect(10_000);

            try (InputStream input = new ByteArrayInputStream(data)) {
                channel.put(input, remote);
            }

            log.info("Uploaded report {} ({} bytes) to {}",
                    filename, data.length, remote);

            return new UploadResult("SFTP", remote, data.length);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "SFTP upload failed: " + e.getMessage(), e);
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
