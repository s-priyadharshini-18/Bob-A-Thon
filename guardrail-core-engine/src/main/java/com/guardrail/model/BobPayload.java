package com.guardrail.model;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.util.List;

/**
 * POJO representing the payload to be sent to IBM Bob API.
 * Contains information about SQL changes, Java class content, and flagged violations.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BobPayload {

    /**
     * Raw SQL change statement (e.g., ALTER TABLE, RENAME COLUMN)
     */
    private String rawSqlChange;

    /**
     * Content of the target Java class that may be affected by the SQL change
     */
    private String targetJavaClassContent;

    /**
     * List of flagged violations detected during analysis
     */
    private List<String> flaggedViolations;
}

// Made with Bob
