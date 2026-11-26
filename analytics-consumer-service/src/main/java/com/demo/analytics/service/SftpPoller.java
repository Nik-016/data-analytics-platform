package com.demo.analytics.service;

import com.demo.analytics.client.DataServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The scheduled poller. Every analytics.poll-interval-ms it:
 *   1. lists .xlsx files in the SFTP upload folder
 *   2. for each: download -> parse job id from name -> summarize -> call back
 *      data-service with COMPLETED + summary -> move the file to archive
 *
 * On any failure the file is NOT archived, so the next poll retries it.
 * This stands in for a scheduled BI-tool ingestion job.
 */
@Component
public class SftpPoller {

    private static final Logger log = LoggerFactory.getLogger(SftpPoller.class);

    private final SftpClient sftp;
    private final AnalyticsService analytics;
    private final DataServiceClient dataClient;

    public SftpPoller(SftpClient sftp, AnalyticsService analytics, DataServiceClient dataClient) {
        this.sftp = sftp;
        this.analytics = analytics;
        this.dataClient = dataClient;
    }

    @Scheduled(fixedDelayString = "${analytics.poll-interval-ms:30000}")
    public void poll() {
        List<String> files = sftp.listXlsxFiles();
        if (files.isEmpty()) {
            return;
        }
        log.info("Found {} new Excel file(s) on SFTP: {}", files.size(), files);

        for (String fileName : files) {
            Path tmp = null;
            try {
                Long jobId = parseJobId(fileName);
                tmp = Files.createTempFile("analytics-", ".xlsx");
                sftp.download(fileName, tmp);

                String summary = analytics.summarize(tmp);
                log.info("Job {}: summary = {}", jobId, summary);

                dataClient.reportCompleted(jobId, summary);
                sftp.moveToArchive(fileName);
            } catch (Exception e) {
                log.warn("Failed to process {}: {}", fileName, e.getMessage());
                // leave the file in the upload folder so the next poll retries
            } finally {
                if (tmp != null) {
                    try { Files.deleteIfExists(tmp); } catch (Exception ignored) { /* temp cleanup */ }
                }
            }
        }
    }

    /** "job-5.xlsx" -> 5L */
    private Long parseJobId(String fileName) {
        String digits = fileName.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            throw new IllegalArgumentException("No job id found in file name: " + fileName);
        }
        return Long.parseLong(digits);
    }
}
