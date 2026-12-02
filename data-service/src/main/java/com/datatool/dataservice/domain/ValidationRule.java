package com.datatool.dataservice.domain;

import java.math.BigDecimal;

/**
 * One validation rule applied to a single output column.
 *
 * <p>Only the fields relevant to {@link ValidationType} are used; the rest are
 * ignored. Stored as part of the JSON configuration, so it must remain a simple
 * serializable POJO (a record works with Jackson).
 */
public record ValidationRule(
        String column,
        ValidationType type,
        BigDecimal min,
        BigDecimal max,
        Integer minLength,
        Integer maxLength,
        String pattern) {
}
