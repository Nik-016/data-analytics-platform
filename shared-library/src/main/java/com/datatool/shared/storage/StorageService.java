package com.datatool.shared.storage;

import java.time.Instant;

/**
 * Abstraction over report/file storage. The live implementation is
 * {@link SftpService}, which writes either to a real SFTP server (when enabled)
 * or to a local fallback directory (development and tests). Callers never
 * handle SFTP credentials or remote paths directly: they hand bytes plus a
 * {@link StorageContext} and receive a {@link UploadResult} containing a
 * location ("SFTP"/"LOCAL") and an opaque storage path that can be persisted and
 * round-tripped back into {@link #download}, {@link #exists} and
 * {@link #metadata}.
 *
 * <p>Contract:
 * <ul>
 *   <li>A missing file throws {@code ResourceNotFoundException} from
 *       {@link #download} and is reported as {@code exists=false} (never an
 *       exception) from {@link #exists} / {@link #metadata}.</li>
 *   <li>Connection, authentication and transfer failures throw
 *       {@link StorageException}.</li>
 * </ul>
 */
public interface StorageService {

    /** Where a file ended up. {@code location} is "SFTP" or "LOCAL"; {@code path}
     *  is an opaque storage handle (a filesystem path for LOCAL, a remote path
     *  for SFTP) that is safe to persist and round-trip back to this service. */
    record UploadResult(String location, String path, long size) {}

    /** Best-effort metadata about a stored file. */
    record StorageMetadata(boolean exists, long size, Instant lastModified) {}

    /** Legacy category-less upload: treated as a {@link StorageCategory#REPORT}
     *  with no owner/job. Prefer {@link #upload(byte[], String, StorageContext)}. */
    default UploadResult upload(byte[] data, String filename) {
        return upload(data, filename, StorageContext.report(null, null));
    }

    /** Upload bytes under the organized directory described by {@code context}. */
    UploadResult upload(byte[] data, String filename, StorageContext context);

    /** Download the bytes previously stored at {@code location}/{@code path}
     *  under the name {@code filename}. */
    byte[] download(String location, String path, String filename);

    /** Whether a file exists at the given handle. Returns {@code false} for a
     *  missing file; throws {@link StorageException} only on connection failure. */
    boolean exists(String location, String path, String filename);

    /** Metadata (existence / size / last-modified) for a stored file. */
    StorageMetadata metadata(String location, String path, String filename);
}
