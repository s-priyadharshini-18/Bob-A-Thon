package com.guardrail.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Service responsible for parsing SQL migration files.
 * Reads and analyzes SQL DDL statements to detect schema changes.
 */
@Service
public class SchemaParserService {

    private static final Logger logger = LoggerFactory.getLogger(SchemaParserService.class);

    /**
     * Reads SQL migration files from the specified directory.
     *
     * @param migrationDirectory Path to the directory containing SQL migration files
     * @return List of SQL file paths
     */
    public List<Path> readMigrationFiles(String migrationDirectory) {
        logger.info("Reading SQL migration files from directory: {}", migrationDirectory);
        
        try (Stream<Path> paths = Files.walk(Paths.get(migrationDirectory))) {
            List<Path> sqlFiles = paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".sql"))
                    .collect(Collectors.toList());
            
            logger.info("Found {} SQL migration files", sqlFiles.size());
            return sqlFiles;
        } catch (IOException e) {
            logger.error("Error reading migration files from directory: {}", migrationDirectory, e);
            return new ArrayList<>();
        }
    }

    /**
     * Parses the content of a SQL migration file.
     *
     * @param sqlFilePath Path to the SQL file
     * @return SQL content as a string
     */
    public String parseSqlFile(Path sqlFilePath) {
        logger.info("Parsing SQL file: {}", sqlFilePath);
        
        try {
            String content = Files.readString(sqlFilePath);
            logger.debug("Successfully parsed SQL file with {} characters", content.length());
            return content;
        } catch (IOException e) {
            logger.error("Error parsing SQL file: {}", sqlFilePath, e);
            return "";
        }
    }

    /**
     * Extracts schema change information from SQL content.
     * This is a stub method that should be implemented to detect specific DDL operations.
     *
     * @param sqlContent Raw SQL content
     * @return List of detected schema changes
     */
    public List<String> extractSchemaChanges(String sqlContent) {
        logger.info("Extracting schema changes from SQL content");
        
        List<String> changes = new ArrayList<>();
        
        // TODO: Implement logic to parse and extract specific DDL operations
        // Examples: ALTER TABLE, RENAME COLUMN, DROP COLUMN, ADD COLUMN, etc.
        
        if (sqlContent.toUpperCase().contains("ALTER TABLE")) {
            changes.add("ALTER_TABLE_DETECTED");
            logger.debug("Detected ALTER TABLE statement");
        }
        
        if (sqlContent.toUpperCase().contains("RENAME COLUMN")) {
            changes.add("RENAME_COLUMN_DETECTED");
            logger.debug("Detected RENAME COLUMN statement");
        }
        
        logger.info("Extracted {} schema changes", changes.size());
        return changes;
    }
}

// Made with Bob
