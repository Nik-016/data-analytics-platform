package com.datatool.shared.storage;

/**
 * Describes the organized directory a stored file belongs to, so storage lays
 * files out consistently by category / owner / job / platform / analytics job
 * instead of a flat dump. Segments are sanitized by {@link SftpService} before
 * use, so they cannot carry path separators or traversal sequences.
 *
 * <p>Layout (null/blank segments are skipped):
 * <ul>
 *   <li>{@link StorageCategory#REPORT}: {@code {base}/reports/{owner}/{jobId}/{filename}}</li>
 *   <li>{@link StorageCategory#ANALYTICS_INPUT}: {@code {base}/analytics-input/{owner}/{jobId}/{filename}}</li>
 *   <li>{@link StorageCategory#ANALYTICS_OUTPUT}: {@code {base}/analytics-output/{owner}/{platform}/{analyticsJobId}/{filename}}</li>
 * </ul>
 */
public record StorageContext(
        StorageCategory category,
        String owner,
        String jobId,
        String platform,
        String analyticsJobId) {

    public static StorageContext report(String owner, String jobId) {
        return new StorageContext(StorageCategory.REPORT, owner, jobId, null, null);
    }

    public static StorageContext analyticsInput(String owner, String jobId) {
        return new StorageContext(StorageCategory.ANALYTICS_INPUT, owner, jobId, null, null);
    }

    public static StorageContext analyticsOutput(String owner, String platform, String analyticsJobId) {
        return new StorageContext(StorageCategory.ANALYTICS_OUTPUT, owner, null, platform, analyticsJobId);
    }
}
