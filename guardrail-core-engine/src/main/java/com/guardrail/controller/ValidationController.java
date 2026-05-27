package com.guardrail.controller;

import com.github.javaparser.ast.CompilationUnit;
import com.guardrail.model.BobPayload;
import com.guardrail.model.ValidationFailureReport;
import com.guardrail.service.BobOrchestratorService;
import com.guardrail.service.GitPatchGenerator;
import com.guardrail.service.JavaCodeScannerService;
import com.guardrail.service.SchemaParserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * REST Controller for handling validation requests.
 * Orchestrates the schema parsing, Java code scanning, and IBM Bob API communication.
 */
@RestController
@RequestMapping("/api")
public class ValidationController {

    private static final Logger logger = LoggerFactory.getLogger(ValidationController.class);

    @Autowired
    private SchemaParserService schemaParserService;

    @Autowired
    private JavaCodeScannerService javaCodeScannerService;

    @Autowired
    private BobOrchestratorService bobOrchestratorService;

    @Autowired
    private GitPatchGenerator gitPatchGenerator;

    /**
     * POST endpoint to validate database schema changes against Java entity code.
     * Returns two actionable items:
     * 1. ValidationFailureReport: JSON payload with file name, line number, and breaking change description
     * 2. Git Patch File: Corrected code that can be applied instantly
     *
     * @param request Validation request containing paths to SQL and Java files
     * @return Response with validation results, failure report, and patch file path
     */
    @PostMapping("/validate")
    public ResponseEntity<ValidationResponse> validateSchemaChanges(@RequestBody ValidationRequest request) {
        logger.info("Received validation request for SQL directory: {} and Java directory: {}",
                request.getSqlMigrationDirectory(), request.getJavaEntityDirectory());

        try {
            // Step 1: Parse SQL migration files
            logger.info("Step 1: Parsing SQL migration files");
            List<Path> sqlFiles = schemaParserService.readMigrationFiles(request.getSqlMigrationDirectory());
            
            if (sqlFiles.isEmpty()) {
                logger.warn("No SQL migration files found");
                return ResponseEntity.ok(ValidationResponse.builder()
                        .status("WARNING")
                        .message("No SQL migration files found in the specified directory")
                        .build());
            }
            
            // Parse first SQL file for demonstration
            String sqlContent = schemaParserService.parseSqlFile(sqlFiles.get(0));
            List<String> schemaChanges = schemaParserService.extractSchemaChanges(sqlContent);
            
            // Step 2: Scan Java entity files
            logger.info("Step 2: Scanning Java entity files");
            List<Path> javaFiles = javaCodeScannerService.scanEntityFiles(request.getJavaEntityDirectory());
            
            if (javaFiles.isEmpty()) {
                logger.warn("No Java entity files found");
                return ResponseEntity.ok(ValidationResponse.builder()
                        .status("WARNING")
                        .message("No Java entity files found in the specified directory")
                        .build());
            }
            
            // Parse first Java file for demonstration
            String javaContent = javaCodeScannerService.readJavaFileContent(javaFiles.get(0));
            String javaFilePath = javaFiles.get(0).toString();
            Optional<CompilationUnit> compilationUnit = javaCodeScannerService.parseJavaFile(javaFiles.get(0));
            
            List<String> violations = new ArrayList<>();
            if (compilationUnit.isPresent()) {
                List<String> fieldAnnotations = javaCodeScannerService.extractFieldAnnotations(compilationUnit.get());
                logger.info("Extracted {} field annotations", fieldAnnotations.size());
                
                // Detect potential mismatches
                violations = javaCodeScannerService.detectColumnMismatches(compilationUnit.get(), "phone");
            }
            
            // Step 3: Build payload for IBM Bob API
            logger.info("Step 3: Building payload for IBM Bob API");
            BobPayload payload = BobPayload.builder()
                    .rawSqlChange(sqlContent)
                    .targetJavaClassContent(javaContent)
                    .flaggedViolations(violations)
                    .build();
            
            // Step 4: Send to IBM Bob API and get structured report
            logger.info("Step 4: Sending payload to IBM Bob API and parsing response");
            ValidationFailureReport failureReport = bobOrchestratorService.sendPayloadAndGetReport(payload);
            
            // Step 5: Generate Git patch file if violations were found
            String patchFilePath = null;
            if (failureReport.getViolations() != null && !failureReport.getViolations().isEmpty()) {
                logger.info("Step 5: Generating Git patch file for {} violations",
                        failureReport.getViolations().size());
                patchFilePath = gitPatchGenerator.generateDetailedPatchFile(
                        failureReport.getViolations(),
                        javaFilePath,
                        javaContent
                );
                
                // Update report with patch file path
                failureReport.setPatchFilePath(patchFilePath);
            }
            
            // Build comprehensive response
            ValidationResponse response = ValidationResponse.builder()
                    .status(failureReport.getStatus())
                    .message("Validation completed")
                    .sqlFilesAnalyzed(sqlFiles.size())
                    .javaFilesAnalyzed(javaFiles.size())
                    .schemaChangesDetected(schemaChanges)
                    .validationFailureReport(failureReport)
                    .patchFilePath(patchFilePath)
                    .build();
            
            logger.info("Validation completed with status: {}", failureReport.getStatus());
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            logger.error("Error during validation process", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ValidationResponse.builder()
                            .status("ERROR")
                            .message("Validation failed: " + e.getMessage())
                            .build());
        }
    }

    /**
     * GET endpoint for health check.
     *
     * @return Health status
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> healthCheck() {
        logger.info("Health check requested");
        
        Map<String, String> health = new HashMap<>();
        health.put("status", "UP");
        health.put("service", "Guardrail Core Engine");
        
        boolean bobApiHealthy = bobOrchestratorService.healthCheck();
        health.put("bobApiConnectivity", bobApiHealthy ? "CONFIGURED" : "NOT_CONFIGURED");
        
        return ResponseEntity.ok(health);
    }

    /**
     * Inner class representing the validation request payload.
     */
    public static class ValidationRequest {
        private String sqlMigrationDirectory;
        private String javaEntityDirectory;

        public String getSqlMigrationDirectory() {
            return sqlMigrationDirectory;
        }

        public void setSqlMigrationDirectory(String sqlMigrationDirectory) {
            this.sqlMigrationDirectory = sqlMigrationDirectory;
        }

        public String getJavaEntityDirectory() {
            return javaEntityDirectory;
        }

        public void setJavaEntityDirectory(String javaEntityDirectory) {
            this.javaEntityDirectory = javaEntityDirectory;
        }
    }
}

// Made with Bob


    /**
     * Inner class representing the comprehensive validation response.
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class ValidationResponse {
        private String status;
        private String message;
        private Integer sqlFilesAnalyzed;
        private Integer javaFilesAnalyzed;
        private List<String> schemaChangesDetected;
        
        /**
         * Actionable Item 1: Validation Failure Report
         * Contains file name, line number, and description of breaking changes
         */
        private ValidationFailureReport validationFailureReport;
        
        /**
         * Actionable Item 2: Git Patch File Path
         * Path to the .patch file with corrected code that can be applied instantly
         */
        private String patchFilePath;
    }
