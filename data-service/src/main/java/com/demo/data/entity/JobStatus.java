package com.demo.data.entity;

/**
 * Job lifecycle states, in order:
 *
 *   UPLOADED     -> file received, job row created
 *   PROCESSED    -> CSV parsed + rows persisted in data_db
 *   SENT_TO_SFTP -> Excel generated and pushed to the SFTP container
 *   COMPLETED    -> analytics-consumer downloaded + analyzed + called back
 *   FAILED       -> any step threw an exception
 */
public enum JobStatus {
    UPLOADED,
    PROCESSED,
    SENT_TO_SFTP,
    COMPLETED,
    FAILED
}
