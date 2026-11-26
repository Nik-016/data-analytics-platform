package com.demo.analytics;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * analytics-consumer-service entry point.
 *
 * A scheduled job (SftpPoller) wakes up every analytics.poll-interval-ms,
 * lists new .xlsx files in the SFTP upload folder, downloads each one,
 * computes a summary (row count + sum of the "totalAmount" column) with
 * Apache POI, calls data-service through Eureka to set the job COMPLETED,
 * then moves the file to the SFTP archive folder.
 *
 * It stands in for external BI tools (Power BI / Tableau) that would pull
 * a file and report a status back.
 */
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class AnalyticsApplication {

    public static void main(String[] args) {
        SpringApplication.run(AnalyticsApplication.class, args);
    }
}
