package com.datatool.dataservice.domain;

/**
 * Kinds of validation that can be applied to an output column of a processed
 * record. Stored inside the JSON processing configuration.
 */
public enum ValidationType {
    /** Value must not be blank. */
    NOT_BLANK,
    /** Value must parse as a decimal number (uses {@code min}/{@code max} if set). */
    DECIMAL,
    /** Value must parse as an integer. */
    INTEGER,
    /** Numeric lower bound (uses {@code min}); pair with DECIMAL/INTEGER. */
    MIN,
    /** Numeric upper bound (uses {@code max}); pair with DECIMAL/INTEGER. */
    MAX,
    /** String length bounds (uses {@code minLength}/{@code maxLength}). */
    LENGTH,
    /** Value must match {@code pattern} (a Java regex). */
    REGEX,
    /** Value must parse as a date using {@code pattern} (a DateTimeFormatter
     *  pattern such as {@code yyyy-MM-dd}); defaults to ISO local date
     *  ({@code yyyy-MM-dd}) when {@code pattern} is blank. */
    DATE
}
