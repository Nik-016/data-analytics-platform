package com.datatool.dataservice.dto;

import java.util.List;
import java.util.Map;

/** One invalid row in an upload response / job detail. */
public record InvalidRecordResponse(int rowNumber, Map<String, String> rawData, List<String> errors) {
}
