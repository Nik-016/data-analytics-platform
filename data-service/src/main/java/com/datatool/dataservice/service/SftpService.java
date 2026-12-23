package com.datatool.dataservice.service;

import com.datatool.dataservice.config.SftpProperties;
import com.datatool.shared.exception.ResourceNotFoundException;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpException;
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
    private static final String SAFE_FILENAME = "[A-Za-z0-9][A-Za-z0-9._-]{0,254}";

    public record UploadResult(String location, String path, long size) {}

    private final SftpProperties properties;

    public SftpService(SftpProperties properties) {
        this.properties = properties;
    }

    public UploadResult upload(byte[] data, String filename) {
        return upload(data, filename, null);
    }

    public UploadResult upload(byte[] data, String filename, String subDir) {
        if (data == null) {
            throw new IllegalArgumentException("File data must not be null");
        }

        String safeFilename = validateFilename(filename);
        String safeSubDir = sanitizeSegment(subDir);

        if (!properties.isEnabled()) {
            return localFallback(data, safeFilename, safeSubDir);
        }
        return sftpUpload(data, safeFilename, safeSubDir);
    }

    public byte[] download(String location, String path, String filename) {
        String safeFilename = validateFilename(filename);

        if ("LOCAL".equalsIgnoreCase(location)) {
            return localDownload(path, safeFilename);
        }
        if ("SFTP".equalsIgnoreCase(location)) {
            return sftpDownload(path, safeFilename);
        }
        throw new ResourceNotFoundException("Report file not found");
    }

    private byte[] localDownload(String path, String filename) {
        try {
            if (path == null || path.isBlank()) {
                throw new ResourceNotFoundException("Report file not found");
            }

            Path baseDir = Paths.get(properties.getLocalFallbackDir())
                    .toAbsolutePath().normalize();
            Path file = Paths.get(path).toAbsolutePath().normalize();

            if (!file.startsWith(baseDir)
                    || file.equals(baseDir)
                    || !file.getFileName().toString().equals(filename)) {
                throw new ResourceNotFoundException("Report file not found");
            }

            Path relative = baseDir.relativize(file);
            Path current = baseDir;

            // Reject symbolic links in every path component.
            for (Path part : relative) {
                current = current.resolve(part);
                if (Files.isSymbolicLink(current)) {
                    throw new ResourceNotFoundException("Report file not found");
                }
            }

            if (!Files.isDirectory(baseDir, LinkOption.NOFOLLOW_LINKS)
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
        String baseDir = normalizeRemoteBase(properties.getBaseDir());

        if (path == null || path.isBlank()
                || path.indexOf('\\') >= 0
                || path.contains("/../")
                || path.endsWith("/..")
                || path.contains("/./")
                || path.endsWith("/.")
                || !path.startsWith(baseDir + "/")
                || !path.substring(path.lastIndexOf('/') + 1).equals(filename)) {
            throw new ResourceNotFoundException("Report file not found");
        }

        String relative = path.substring(baseDir.length() + 1);
        if (relative.isBlank()) {
            throw new ResourceNotFoundException("Report file not found");
        }

        for (String part : relative.split("/")) {
            if (part.isBlank() || part.equals(".") || part.equals("..")) {
                throw new ResourceNotFoundException("Report file not found");
            }
        }

        Session session = null;
        ChannelSftp channel = null;

        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            session = openSession();
            channel = openChannel(session);
            channel.get(path, output);
            return output.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Could not retrieve SFTP report: " + e.getMessage(), e);
        } finally {
            close(channel, session);
        }
    }

    private UploadResult localFallback(byte[] data, String filename, String subDir) {
        try {
            Path baseDir = Paths.get(properties.getLocalFallbackDir())
                    .toAbsolutePath().normalize();
            Files.createDirectories(baseDir);

            Path dir = subDir == null ? baseDir : baseDir.resolve(subDir).normalize();

            if (!dir.startsWith(baseDir)) {
                throw new IllegalArgumentException("Invalid local export directory");
            }

            Files.createDirectories(dir);

            // Do not write through a symbolic-link directory.
            Path current = baseDir;
            if (Files.isSymbolicLink(baseDir)) {
                throw new IllegalArgumentException("Local export directory cannot be a symbolic link");
            }
            if (!dir.equals(baseDir)) {
                for (Path part : baseDir.relativize(dir)) {
                    current = current.resolve(part);
                    if (Files.isSymbolicLink(current)) {
                        throw new IllegalArgumentException("Export directory cannot contain symbolic links");
                    }
                }
            }

            Path file = dir.resolve(filename).normalize();
            if (!file.startsWith(baseDir) || Files.isSymbolicLink(file)) {
                throw new IllegalArgumentException("Invalid local export file path");
            }

            Files.write(file, data);

            log.warn("SFTP disabled: stored {} locally at {} (LOCAL fallback, not a real SFTP transfer)",
                    filename, file);

            return new UploadResult("LOCAL", file.toString(), data.length);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Could not write local fallback file: " + e.getMessage(), e);
        }
    }

    private UploadResult sftpUpload(byte[] data, String filename, String subDir) {
        String baseDir = normalizeRemoteBase(properties.getBaseDir());
        String remoteDir = subDir == null ? baseDir : baseDir + "/" + subDir;
        String remote = remoteDir + "/" + filename;

        Session session = null;
        ChannelSftp channel = null;

        try {
            session = openSession();
            channel = openChannel(session);
            ensureRemoteDir(channel, remoteDir);

            try (InputStream input = new ByteArrayInputStream(data)) {
                channel.put(input, remote);
            }

            log.info("Uploaded {} ({} bytes) to sftp://{}:{}{}",
                    filename, data.length, properties.getHost(), properties.getPort(), remote);

            return new UploadResult("SFTP", remote, data.length);
        } catch (Exception e) {
            throw new IllegalStateException("SFTP upload failed: " + e.getMessage(), e);
        } finally {
            close(channel, session);
        }
    }

    private String validateFilename(String filename) {
        if (filename == null || !filename.matches(SAFE_FILENAME)
                || filename.equals(".") || filename.equals("..")) {
            throw new IllegalArgumentException("Invalid export filename");
        }
        return filename;
    }

    private String normalizeRemoteBase(String baseDir) {
        if (baseDir == null || baseDir.isBlank() || baseDir.indexOf('\\') >= 0) {
            throw new IllegalArgumentException("Invalid SFTP base directory");
        }

        String normalized = baseDir.replaceAll("/+", "/");
        if (!normalized.startsWith("/")) {
            normalized = "/" + normalized;
        }
        if (normalized.contains("/../") || normalized.endsWith("/..")
                || normalized.contains("/./") || normalized.endsWith("/.")) {
            throw new IllegalArgumentException("Invalid SFTP base directory");
        }
        while (normalized.length() > 1 && normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private Session openSession() throws Exception {
        if (properties.getHost() == null || properties.getHost().isBlank()
                || properties.getUser() == null || properties.getUser().isBlank()) {
            throw new IllegalStateException(
                    "SFTP is enabled but SFTP_HOST / SFTP_USER are not configured");
        }

        boolean strict = properties.isStrictHostKeyChecking();
        boolean hasKnownHosts = properties.getKnownHostsPath() != null
                && !properties.getKnownHostsPath().isBlank();

        if (strict && !hasKnownHosts) {
            throw new IllegalStateException(
                    "SFTP host-key verification is enabled but SFTP_KNOWN_HOSTS is not set. "
                            + "Provide a known_hosts file, or (development only) set "
                            + "SFTP_STRICT_HOST_KEY_CHECKING=false");
        }

        JSch jsch = new JSch();
        if (hasKnownHosts) {
            jsch.setKnownHosts(properties.getKnownHostsPath());
        }
        if (properties.getPrivateKeyPath() != null
                && !properties.getPrivateKeyPath().isBlank()) {
            jsch.addIdentity(properties.getPrivateKeyPath());
        }

        Session session = jsch.getSession(
                properties.getUser(), properties.getHost(), properties.getPort());

        if (properties.getPassword() != null && !properties.getPassword().isBlank()) {
            session.setPassword(properties.getPassword());
        }

        if (strict) {
            session.setConfig("StrictHostKeyChecking", "yes");
        } else {
            log.warn("SFTP host-key verification is DISABLED. Do not use this setting in production.");
            session.setConfig("StrictHostKeyChecking", "no");
        }

        session.connect(properties.getConnectTimeoutMs());
        return session;
    }

    private ChannelSftp openChannel(Session session) throws Exception {
        ChannelSftp channel = (ChannelSftp) session.openChannel("sftp");
        channel.connect(properties.getConnectTimeoutMs());
        return channel;
    }

    private void ensureRemoteDir(ChannelSftp channel, String dir) throws SftpException {
        StringBuilder current = new StringBuilder(dir.startsWith("/") ? "/" : "");

        for (String part : dir.split("/")) {
            if (part.isEmpty()) {
                continue;
            }
            if (current.length() > 0 && current.charAt(current.length() - 1) != '/') {
                current.append('/');
            }
            current.append(part);

            try {
                channel.stat(current.toString());
            } catch (SftpException notFound) {
                channel.mkdir(current.toString());
            }
        }
    }

    private void close(ChannelSftp channel, Session session) {
        if (channel != null && channel.isConnected()) {
            channel.disconnect();
        }
        if (session != null && session.isConnected()) {
            session.disconnect();
        }
    }

    private String sanitizeSegment(String segment) {
        if (segment == null || segment.isBlank()) {
            return null;
        }

        String cleaned = segment.replaceAll("[^A-Za-z0-9._-]", "_");
        if (cleaned.equals(".") || cleaned.equals("..")) {
            return null;
        }
        return cleaned;
    }
}
