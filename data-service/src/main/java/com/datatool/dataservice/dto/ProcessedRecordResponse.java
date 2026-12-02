package com.datatool.dataservice.dto;

import java.util.Map;

/** One successfully processed row (used in the job-detail sample preview). */
public record ProcessedRecordResponse(int rowNumber, Map<String, String> data) {
}
