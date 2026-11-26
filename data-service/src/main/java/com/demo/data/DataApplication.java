package com.demo.data;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * data-service entry point.
 *
 * Central data component. On an upload it:
 *   1. saves the CSV and creates a DataJob (status UPLOADED)
 *   2. parses the CSV with Apache Commons CSV, applying the JSON config
 *      (column selection, renames, simple validation) -> status PROCESSED
 *   3. writes the rows to a .xlsx with Apache POI
 *   4. uploads the .xlsx to the SFTP container via JSch -> status SENT_TO_SFTP
 * Later the analytics-consumer-service calls back to set COMPLETED or FAILED.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class DataApplication {

    public static void main(String[] args) {
        SpringApplication.run(DataApplication.class, args);
    }
}
