package com.guardrail.model;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.util.List;

/**
 * Model representing a validation failure report.
 * Contains detailed information about breaking changes detected by IBM Bob.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ValidationFailureReport {

    /**
     * Overall status of the validation (SUCCESS, FAILURE, WARNING)
     */
    private String status;

    /**
     * List of individual violations detected
     */
    private List<Violation> violations;

    /**
     * Path to the generated patch file (if applicable)
     */
    private String patchFilePath;

    /**
     * Timestamp of the validation
     */
    private String timestamp;

    /**
     * Inner class representing a single violation
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Violation {
        
        /**
         * Name of the file where the violation was detected
         */
        private String fileName;

        /**
         * Line number in the file
         */
        private Integer lineNumber;

        /**
         * Description of the breaking change
         */
        private String description;

        /**
         * Severity level (CRITICAL, HIGH, MEDIUM, LOW)
         */
        private String severity;

        /**
         * Type of violation (COLUMN_MISMATCH, TYPE_MISMATCH, MISSING_FIELD, etc.)
         */
        private String violationType;

        /**
         * Suggested fix for the violation
         */
        private String suggestedFix;

        /**
         * Original code snippet
         */
        private String originalCode;

        /**
         * Corrected code snippet
         */
        private String correctedCode;
    }
}

// Made with Bob
