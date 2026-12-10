package com.datatool.shared.storage;

import com.datatool.shared.storage.SftpProperties;
import com.datatool.shared.exception.ResourceNotFoundException;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpATTRS;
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
import java.time.Instant;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * File storage backed by either a real SFTP server (when {@code app.sftp.enabled}
 * is true) or a local fallback directory (the default, used in development and
 * tests). Implements the {@link StorageService} abstraction so callers depend on
 * the contract, not the concrete backend.
 *
 * <p>Files are stored under organized directories (see {@link StorageContext})
 * keyed by category / owner / job / platform / analytics job, with sanitized
 * path segments to prevent traversal. SFTP mode uses configurable host-key
 * verification, retries transient connection/transfer failures, verifies the
 * uploaded size and creates remote directories as needed. LOCAL mode is always
 * available so the pipeline works without an SFTP server.
 *
 * <p>Missing files surface as {@link ResourceNotFoundException} (HTTP 404);
 * connection / authentication / transfer / configuration failures surface as
 * {@link StorageException} (with a {@link StorageException.Reason}).
 */
@Service
public class SftpService implements StorageService {

    private static final Logger log = LoggerFactory.getLogger(SftpService.class);

    private final SftpProperties properties;

    public SftpService(SftpProperties properties) {
        this.properties = properties;
    }

    // ---------- StorageService ----------

    @Override
    public UploadResult upload(byte[] data, String filename, StorageContext context) {
        if (data == null || data.length == 0) {
            throw new StorageException(StorageException.Reason.CONFIG, "Cannot upload empty data");
        }
        String safeName = sanitizeSegment(filename);
        if (!properties.isEnabled()) {
            return localUpload(data, context, safeName);
        }
        return retry(() -> sftpUpload(data, context, safeName));
    }

    @Override
    public byte[] download(String location, String path, String filename) {
        if ("LOCAL".equalsIgnoreCase(location)) {
            return localDownload(path, filename);
        }
        if ("SFTP".equalsIgnoreCase(location)) {
            String safe = sanitizeSegment(filename);
            return retry(() -> sftpDownload(path, safe));
        }
        throw new ResourceNotFoundException("Unknown storage location: " + location);
    }

    @Override
    public boolean exists(String location, String path, String filename) {
        try {
            if ("LOCAL".equalsIgnoreCase(location)) {
                return localExists(path, filename);
            }
            if ("SFTP".equalsIgnoreCase(location)) {
                String safe = sanitizeSegment(filename);
                return retry(() -> sftpExists(path, safe));
            }
            return false;
        } catch (ResourceNotFoundException e) {
            return false;
        }
    }

    @Override
    public StorageMetadata metadata(String location, String path, String filename) {
        if ("LOCAL".equalsIgnoreCase(location)) {
            return localMetadata(path, filename);
        }
        if ("SFTP".equalsIgnoreCase(location)) {
            String safe = sanitizeSegment(filename);
            return retry(() -> sftpMetadata(path, safe));
        }
        return new StorageMetadata(false, 0L, null);
    }

    // ---------- LOCAL ----------

    private UploadResult localUpload(byte[] data, StorageContext context, String filename) {
        try {
            Path base = Paths.get(properties.getLocalFallbackDir()).toAbsolutePath().normalize();
            Path file = base.resolve(relativePath(context, filename)).normalize();
            if (!file.startsWith(base)) {
                throw new StorageException(StorageException.Reason.CONFIG,
                        "Refusing to write outside the local storage directory");
            }
            Files.createDirectories(file.getParent());
            Files.write(file, data);
            if (Files.size(file) != data.length) {
                throw new StorageException(StorageException.Reason.TRANSFER,
                        "Incomplete local write: " + Files.size(file) + " of " + data.length + " bytes");
            }
            return new UploadResult("LOCAL", file.toString(), data.length);
        } catch (StorageException e) {
            throw e;
        } catch (Exception e) {
            throw new StorageException(StorageException.Reason.TRANSFER,
                    "Could not write local report: " + e.getMessage(), e);
        }
    }

    private byte[] localDownload(String path, String filename) {
        Path file = localFileWithinBase(path);
        try {
            return Files.readAllBytes(file);
        } catch (Exception e) {
            throw new StorageException(StorageException.Reason.TRANSFER,
                    "Could not read local report: " + e.getMessage(), e);
        }
    }

    private boolean localExists(String path, String filename) {
        try {
            localFileWithinBase(path);
            return true;
        } catch (ResourceNotFoundException e) {
            return false;
        }
    }

    private StorageMetadata localMetadata(String path, String filename) {
        try {
            Path file = localFileWithinBase(path);
            return new StorageMetadata(true, Files.size(file),
                    Instant.ofEpochMilli(Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toMillis()));
        } catch (ResourceNotFoundException e) {
            return new StorageMetadata(false, 0L, null);
        } catch (Exception e) {
            throw new StorageException(StorageException.Reason.TRANSFER,
                    "Could not stat local report: " + e.getMessage(), e);
        }
    }

    /**
     * Returns the file at {@code path} only if it is a regular, non-symlink file
     * located inside the local fallback directory; otherwise throws
     * {@link ResourceNotFoundException}. This is the traversal guard for LOCAL
     * reads: a path outside the storage root is treated as "not found" rather
     * than read.
     */
    private Path localFileWithinBase(String path) {
        if (path == null || path.isBlank()) {
            throw new ResourceNotFoundException("Report file not found");
        }
        Path base = Paths.get(properties.getLocalFallbackDir()).toAbsolutePath().normalize();
        Path file = Paths.get(path).toAbsolutePath().normalize();
        if (!file.startsWith(base)
                || Files.isSymbolicLink(file)
                || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ResourceNotFoundException("Report file not found");
        }
        return file;
    }

    // ---------- SFTP ----------

    private UploadResult sftpUpload(byte[] data, StorageContext context, String filename) {
        String remotePath = remotePath(context, filename);
        Session session = null;
        ChannelSftp channel = null;
        try {
            session = openSession();
            channel = openChannel(session);
            ensureRemoteDirs(channel, parentDir(remotePath));
            try (InputStream in = new ByteArrayInputStream(data)) {
                channel.put(in, remotePath);
            }
            long remoteSize = channel.stat(remotePath).getSize();
            if (remoteSize != data.length) {
                throw new StorageException(StorageException.Reason.TRANSFER,
                        "Incomplete SFTP transfer: remote size " + remoteSize
                                + " != " + data.length + " bytes");
            }
            log.info("Uploaded report to sftp://{}@{}:{}{} ({} bytes)",
                    properties.getUser(), properties.getHost(), properties.getPort(),
                    remotePath, data.length);
            return new UploadResult("SFTP", remotePath, data.length);
        } catch (StorageException e) {
            throw e;
        } catch (SftpException e) {
            throw new StorageException(StorageException.Reason.TRANSFER,
                    "SFTP upload transfer failed for " + remotePath + ": " + e.getMessage(), e);
        } catch (Exception e) {
            throw toStorageException(e);
        } finally {
            closeQuietly(channel, session);
        }
    }

    private byte[] sftpDownload(String path, String filename) {
        assertWithinRemoteBase(path);
        Session session = null;
        ChannelSftp channel = null;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            session = openSession();
            channel = openChannel(session);
            try {
                channel.get(path, out);
            } catch (SftpException e) {
                if (isNoSuchFile(e)) {
                    throw new ResourceNotFoundException("Report file not found: " + path);
                }
                throw new StorageException(StorageException.Reason.TRANSFER,
                        "SFTP download transfer failed for " + path + ": " + e.getMessage(), e);
            }
            return out.toByteArray();
        } catch (StorageException | ResourceNotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw toStorageException(e);
        } finally {
            closeQuietly(channel, session);
        }
    }

    private boolean sftpExists(String path, String filename) {
        assertWithinRemoteBase(path);
        Session session = null;
        ChannelSftp channel = null;
        try {
            session = openSession();
            channel = openChannel(session);
            channel.stat(path);
            return true;
        } catch (SftpException e) {
            if (isNoSuchFile(e)) {
                return false;
            }
            throw new StorageException(StorageException.Reason.TRANSFER,
                    "SFTP stat failed for " + path + ": " + e.getMessage(), e);
        } catch (Exception e) {
            throw toStorageException(e);
        } finally {
            closeQuietly(channel, session);
        }
    }

    private StorageMetadata sftpMetadata(String path, String filename) {
        assertWithinRemoteBase(path);
        Session session = null;
        ChannelSftp channel = null;
        try {
            session = openSession();
            channel = openChannel(session);
            try {
                SftpATTRS attrs = channel.stat(path);
                return new StorageMetadata(true, attrs.getSize(),
                        Instant.ofEpochSecond(attrs.getMTime()));
            } catch (SftpException e) {
                if (isNoSuchFile(e)) {
                    return new StorageMetadata(false, 0L, null);
                }
                throw new StorageException(StorageException.Reason.TRANSFER,
                        "SFTP stat failed for " + path + ": " + e.getMessage(), e);
            }
        } catch (StorageException e) {
            throw e;
        } catch (Exception e) {
            throw toStorageException(e);
        } finally {
            closeQuietly(channel, session);
        }
    }

    // ---------- SFTP plumbing ----------

    private Session openSession() {
        try {
            JSch jsch = new JSch();
            String keyPath = properties.getPrivateKeyPath();
            if (keyPath != null && !keyPath.isBlank()) {
                jsch.addIdentity(keyPath);
            }
            Session session = jsch.getSession(properties.getUser(), properties.getHost(), properties.getPort());
            String password = properties.getPassword();
            if (password != null && !password.isBlank()) {
                session.setPassword(password);
            }
            configureHostKeyVerification(jsch, session);
            session.connect(properties.getConnectTimeout());
            return session;
        } catch (JSchException e) {
            throw toStorageException(e);
        }
    }

    private ChannelSftp openChannel(Session session) {
        try {
            ChannelSftp channel = (ChannelSftp) session.openChannel("sftp");
            channel.connect(properties.getSessionTimeout());
            return channel;
        } catch (JSchException e) {
            throw toStorageException(e);
        }
    }

    private void configureHostKeyVerification(JSch jsch, Session session) {
        String mode = properties.getHostKeyVerification() == null ? "no"
                : properties.getHostKeyVerification().toLowerCase(Locale.ROOT);
        switch (mode) {
            case "no" -> {
                session.setConfig("StrictHostKeyChecking", "no");
                log.warn("SFTP host-key verification is DISABLED (app.sftp.host-key-verification=no). "
                        + "This is insecure and must not be used in production.");
            }
            case "strict" -> {
                requireKnownHosts(jsch);
                session.setConfig("StrictHostKeyChecking", "yes");
            }
            case "accept-new" -> {
                requireKnownHosts(jsch);
                session.setConfig("StrictHostKeyChecking", "accept-new");
            }
            default -> throw new StorageException(StorageException.Reason.CONFIG,
                    "Unknown host-key verification mode: " + properties.getHostKeyVerification()
                            + " (expected no, strict or accept-new)");
        }
    }

    private void requireKnownHosts(JSch jsch) {
        String knownHosts = properties.getKnownHostsPath();
        if (knownHosts == null || knownHosts.isBlank()) {
            throw new StorageException(StorageException.Reason.CONFIG,
                    "Host-key verification is enabled but app.sftp.known-hosts-path is not set");
        }
        try {
            jsch.setKnownHosts(knownHosts);
        } catch (Exception e) {
            throw new StorageException(StorageException.Reason.CONFIG,
                    "Could not load known_hosts from " + knownHosts + ": " + e.getMessage(), e);
        }
    }

    private void ensureRemoteDirs(ChannelSftp channel, String dir) {
        if (dir == null || dir.isBlank()) {
            return;
        }
        StringBuilder cur = new StringBuilder();
        for (String part : dir.split("/")) {
            if (part.isEmpty()) {
                continue;
            }
            cur.append("/").append(part);
            String path = cur.toString();
            try {
                channel.stat(path);
            } catch (SftpException e) {
                try {
                    channel.mkdir(path);
                } catch (SftpException ignore) {
                    // best-effort: may exist concurrently
                }
            }
        }
    }

    // ---------- path handling ----------

    private String relativePath(StorageContext context, String filename) {
        StringBuilder sb = new StringBuilder(context.category().directory());
        if (context.category() == StorageCategory.ANALYTICS_OUTPUT) {
            appendSegment(sb, context.owner());
            appendSegment(sb, context.platform());
            appendSegment(sb, context.analyticsJobId());
        } else {
            appendSegment(sb, context.owner());
            appendSegment(sb, context.jobId());
        }
        appendSegment(sb, filename);
        return sb.toString();
    }

    private void appendSegment(StringBuilder sb, String segment) {
        if (segment == null || segment.isBlank()) {
            return;
        }
        sb.append("/").append(sanitizeSegment(segment));
    }

    private String remotePath(StorageContext context, String filename) {
        return properties.getBaseDir() + "/" + relativePath(context, filename);
    }

    private String parentDir(String remotePath) {
        int idx = remotePath.lastIndexOf('/');
        return idx > 0 ? remotePath.substring(0, idx) : "";
    }

    private void assertWithinRemoteBase(String path) {
        if (path == null || path.isBlank()) {
            throw new ResourceNotFoundException("Report file not found");
        }
        String normalizedPath = path.replace('\\', '/');
        String normalizedBase = properties.getBaseDir().replace('\\', '/');
        if (!normalizedPath.startsWith(normalizedBase + "/")) {
            throw new ResourceNotFoundException("Report file not found");
        }
    }

    /** Reject path separators / null bytes and collapse traversal in one segment. */
    String sanitizeSegment(String segment) {
        if (segment == null || segment.isBlank()) {
            throw new StorageException(StorageException.Reason.CONFIG, "Blank storage segment");
        }
        String s = segment.trim();
        if (s.contains("/") || s.contains("\\") || s.contains("\u0000")) {
            throw new StorageException(StorageException.Reason.CONFIG,
                    "Unsafe storage segment (contains a path separator): " + segment);
        }
        s = s.replace("..", "_");
        return s;
    }

    // ---------- error mapping / retry ----------

    private StorageException toStorageException(Throwable e) {
        if (e instanceof StorageException se) {
            return se;
        }
        String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
        if (msg.contains("auth") || (msg.contains("fail") && msg.contains("key"))) {
            return new StorageException(StorageException.Reason.AUTH,
                    "SFTP authentication failed for " + properties.getUser()
                            + "@" + properties.getHost() + ": " + e.getMessage(), e);
        }
        if (e instanceof JSchException) {
            return new StorageException(StorageException.Reason.CONNECTION,
                    "SFTP connection failed to " + properties.getHost()
                            + ":" + properties.getPort() + ": " + e.getMessage(), e);
        }
        return new StorageException(StorageException.Reason.TRANSFER,
                "SFTP operation failed: " + e.getMessage(), e);
    }

    private boolean isNoSuchFile(SftpException e) {
        return e != null && (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE
                || (e.getMessage() != null && e.getMessage().toLowerCase(Locale.ROOT).contains("no such file")));
    }

    private void closeQuietly(ChannelSftp channel, Session session) {
        if (channel != null && channel.isConnected()) {
            try { channel.disconnect(); } catch (Exception ignored) { }
        }
        if (session != null && session.isConnected()) {
            try { session.disconnect(); } catch (Exception ignored) { }
        }
    }

    private <T> T retry(Supplier<T> action) {
        int attempts = Math.max(1, properties.getMaxAttempts());
        StorageException last = null;
        for (int a = 1; a <= attempts; a++) {
            try {
                return action.get();
            } catch (StorageException e) {
                if (e.getReason() == StorageException.Reason.AUTH
                        || e.getReason() == StorageException.Reason.CONFIG) {
                    throw e; // not transient
                }
                last = e;
                if (a < attempts) {
                    sleep(properties.getBackoffMs() * a);
                }
            }
        }
        throw last;
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(Math.max(0, millis));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
