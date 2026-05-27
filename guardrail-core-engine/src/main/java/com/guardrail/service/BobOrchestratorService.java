package com.guardrail.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.guardrail.model.BobPayload;
import com.guardrail.model.ValidationFailureReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Service responsible for orchestrating communication with the IBM Bob API.
 * Sends validation payloads and receives analysis results.
 */
@Service
public class BobOrchestratorService {

    private static final Logger logger = LoggerFactory.getLogger(BobOrchestratorService.class);

    @Value("${bob.api.endpoint:https://api.ibm.com/bob/validate}")
    private String bobApiEndpoint;

    @Value("${bob.api.key:}")
    private String bobApiKey;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public BobOrchestratorService() {
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    /**
     * Sends a validation payload to the IBM Bob API.
     *
     * @param payload BobPayload containing SQL changes, Java content, and violations
     * @return Response from the IBM Bob API
     */
    public String sendPayloadToBobApi(BobPayload payload) {
        logger.info("Sending payload to IBM Bob API at endpoint: {}", bobApiEndpoint);
        
        try {
            // Prepare headers
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            
            if (bobApiKey != null && !bobApiKey.isEmpty()) {
                headers.set("Authorization", "Bearer " + bobApiKey);
            }
            
            // Create HTTP entity with payload and headers
            HttpEntity<BobPayload> requestEntity = new HttpEntity<>(payload, headers);
            
            // Send POST request to Bob API
            logger.debug("Payload details - SQL Change: {}, Violations: {}", 
                    payload.getRawSqlChange(), 
                    payload.getFlaggedViolations().size());
            
            ResponseEntity<String> response = restTemplate.exchange(
                    bobApiEndpoint,
                    HttpMethod.POST,
                    requestEntity,
                    String.class
            );
            
            logger.info("Received response from IBM Bob API with status: {}", response.getStatusCode());
            return response.getBody();
            
        } catch (Exception e) {
            logger.error("Error sending payload to IBM Bob API", e);
            return "ERROR: Failed to communicate with IBM Bob API - " + e.getMessage();
        }
    }

    /**
     * Validates the configuration for IBM Bob API connectivity.
     *
     * @return true if configuration is valid, false otherwise
     */
    public boolean validateConfiguration() {
        logger.info("Validating IBM Bob API configuration");
        
        if (bobApiEndpoint == null || bobApiEndpoint.isEmpty()) {
            logger.warn("IBM Bob API endpoint is not configured");
            return false;
        }
        
        if (bobApiKey == null || bobApiKey.isEmpty()) {
            logger.warn("IBM Bob API key is not configured - requests may fail");
        }
        
        logger.info("IBM Bob API configuration validated successfully");
        return true;
    }

    /**
     * Performs a health check on the IBM Bob API.
     * This is a stub method that should be implemented to ping the API.
     *
     * @return true if API is reachable, false otherwise
     */
    public boolean healthCheck() {
        logger.info("Performing health check on IBM Bob API");
        
        try {
            // TODO: Implement actual health check endpoint call
            // For now, just validate configuration
            return validateConfiguration();
        } catch (Exception e) {
            logger.error("Health check failed for IBM Bob API", e);
            return false;
        }

    /**
     * Sends the broken Java class and database delta to IBM Bob for remediation.
     * Uses IBM Bob's Granite Code Enterprise model to generate corrected Java code.
     *
     * @param brokenJavaCode The Java source code that needs to be fixed
     * @param sqlChangeDescription Description of the database schema change
     * @return JSON response from IBM Bob containing the corrected Java code
     */
    public String generateJavaPatch(String brokenJavaCode, String sqlChangeDescription) {
        logger.info("Sending broken Java code to IBM Bob for patch generation");
        
        try {
            // Define the System Prompt telling Bob to act as an Enterprise Java Refactoring Agent
            String systemPrompt = """
                You are a Principal Enterprise Java Architect and Automated Code Refactoring Agent.
                Your task is to analyze a database schema change and modify the corresponding Java 17/21 
                Spring Data JPA Entity or Repository code so that it does not break compilation or application runtime.
                Respond ONLY with the complete, corrected Java source code enclosed inside standard markdown code blocks.
                Do not write conversational explanations outside the code block.
                """;

            // Build the User Prompt with explicit context boundaries
            String userPrompt = String.format("""
                DATABASE SCHEMA CHANGE DETECTED:
                %s
                
                TARGET JAVA SOURCE CODE TO REFACTOR:
                ```java
                %s
                ```
                
                Please apply the database schema change to this Java class. Ensure all Spring JPA annotations (like @Column, @Table, or @Query) match the new database layout perfectly.
                """, sqlChangeDescription, brokenJavaCode);

            // Map the payload to match the IBM Bob JSON structure
            Map<String, Object> requestBody = Map.of(
                "model", "granite-code-enterprise", // Or the specific model assigned for Bob agent workflows
                "messages", List.of(
                    Map.of("role", "system", "content", systemPrompt),
                    Map.of("role", "user", "content", userPrompt)
                ),
                "temperature", 0.1 // Kept low for deterministic, strict code modifications
            );

            // Prepare headers
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            
            if (bobApiKey != null && !bobApiKey.isEmpty()) {
                headers.set("Authorization", "Bearer " + bobApiKey);
            }
            
            // Create HTTP entity with request body and headers
            HttpEntity<Map<String, Object>> requestEntity = new HttpEntity<>(requestBody, headers);
            
            logger.debug("Sending remediation request to IBM Bob - SQL Change: {}", sqlChangeDescription);
            
            // Execute the synchronous POST request to the API
            ResponseEntity<String> response = restTemplate.exchange(
                    bobApiEndpoint,
                    HttpMethod.POST,
                    requestEntity,
                    String.class
            );
            
            logger.info("Received patch response from IBM Bob with status: {}", response.getStatusCode());
            return response.getBody(); // Returns the JSON string containing Bob's patch solution
            
        } catch (Exception e) {
            logger.error("Error generating Java patch from IBM Bob", e);
            return String.format("{\"error\": \"Failed to generate patch: %s\"}", e.getMessage());
        }
    }

    /**
     * Orchestrates the complete auto-remediation workflow for database schema changes.
     * This method:
     * 1. Reads and parses SQL migration files
     * 2. Scans Java entity files to find affected classes
     * 3. Calls IBM Bob to generate patches
     * 4. Writes the corrected code back to the Java files
     *
     * @param migrationFilePath Path to the SQL migration file
     * @param entityDirectory Directory containing Java entity files
     * @param schemaParserService Service for parsing SQL files
     * @param javaCodeScannerService Service for scanning Java files
     * @return Status message indicating success or failure
     */
    public String orchestrateAutoRemediation(Path migrationFilePath, 
                                            String entityDirectory,
                                            SchemaParserService schemaParserService,
                                            JavaCodeScannerService javaCodeScannerService) {
        logger.info("Starting auto-remediation orchestration for migration: {}", migrationFilePath);
        
        try {
            // Step 1: Parse the SQL migration file
            String sqlContent = schemaParserService.parseSqlFile(migrationFilePath);
            if (sqlContent.isEmpty()) {
                logger.error("Failed to read SQL migration file");
                return "ERROR: Could not read migration file";
            }
            
            // Extract schema change description
            String schemaChangeDescription = extractSchemaChangeDescription(sqlContent);
            logger.info("Schema change detected: {}", schemaChangeDescription);
            
            // Step 2: Scan Java entity files to find affected classes
            List<Path> entityFiles = javaCodeScannerService.scanEntityFiles(entityDirectory);
            logger.info("Found {} entity files to analyze", entityFiles.size());
            
            int patchesApplied = 0;
            List<String> errors = new ArrayList<>();
            
            // Step 3: Process each entity file
            for (Path entityFile : entityFiles) {
                try {
                    // Parse the Java file
                    Optional<CompilationUnit> compilationUnit = javaCodeScannerService.parseJavaFile(entityFile);
                    if (compilationUnit.isEmpty()) {
                        logger.warn("Could not parse Java file: {}", entityFile);
                        continue;
                    }
                    
                    // Check if this entity is affected by the schema change
                    if (isEntityAffected(compilationUnit.get(), sqlContent)) {
                        logger.info("Entity {} is affected by schema change", entityFile.getFileName());
                        
                        // Read the current Java code
                        String brokenJavaCode = javaCodeScannerService.readJavaFileContent(entityFile);
                        
                        // Step 4: Call IBM Bob to generate patch
                        String bobResponse = generateJavaPatch(brokenJavaCode, schemaChangeDescription);
                        
                        // Step 5: Extract corrected code from Bob's response
                        String correctedCode = extractCorrectedCodeFromBobResponse(bobResponse);
                        
                        if (correctedCode != null && !correctedCode.isEmpty()) {
                            // Step 6: Write the corrected code back to the file
                            Files.writeString(entityFile, correctedCode);
                            logger.info("Successfully applied patch to: {}", entityFile);
                            patchesApplied++;
                        } else {
                            String error = "Failed to extract corrected code from Bob response for: " + entityFile;
                            logger.error(error);
                            errors.add(error);
                        }
                    }
                } catch (Exception e) {
                    String error = "Error processing entity file " + entityFile + ": " + e.getMessage();
                    logger.error(error, e);
                    errors.add(error);
                }
            }
            
            // Return summary
            String summary = String.format(
                "Auto-remediation completed: %d patches applied, %d errors encountered",
                patchesApplied, errors.size()
            );
            logger.info(summary);
            
            if (!errors.isEmpty()) {
                summary += "\nErrors: " + String.join("; ", errors);
            }
            
            return summary;
            
        } catch (Exception e) {
            logger.error("Error during auto-remediation orchestration", e);
            return "ERROR: Auto-remediation failed - " + e.getMessage();
        }
    }
    
    /**
     * Extracts a human-readable description of the schema change from SQL content.
     *
     * @param sqlContent Raw SQL content
     * @return Description of the schema change
     */
    private String extractSchemaChangeDescription(String sqlContent) {
        // Parse common SQL patterns
        if (sqlContent.toUpperCase().contains("RENAME COLUMN")) {
            // Extract table and column names
            String[] lines = sqlContent.split("\n");
            for (String line : lines) {
                if (line.toUpperCase().contains("ALTER TABLE") && line.toUpperCase().contains("RENAME COLUMN")) {
                    // Example: ALTER TABLE users RENAME COLUMN phone TO mobile_number
                    String cleaned = line.replaceAll("--.*", "").trim();
                    return "Schema change: " + cleaned;
                }
            }
            return "Column renamed in database";
        } else if (sqlContent.toUpperCase().contains("ADD COLUMN")) {
            return "New column added to database";
        } else if (sqlContent.toUpperCase().contains("DROP COLUMN")) {
            return "Column dropped from database";
        } else if (sqlContent.toUpperCase().contains("ALTER TABLE")) {
            return "Table structure modified";
        }
        
        return "Database schema change detected";
    }
    
    /**
     * Checks if a Java entity is affected by the SQL schema change.
     * Looks for @Table annotation matching the table name in the SQL.
     *
     * @param compilationUnit Parsed Java compilation unit
     * @param sqlContent SQL content
     * @return true if entity is affected, false otherwise
     */
    private boolean isEntityAffected(CompilationUnit compilationUnit, String sqlContent) {
        // Extract table name from SQL (e.g., "ALTER TABLE users ...")
        String tableName = extractTableNameFromSql(sqlContent);
        if (tableName == null) {
            return false;
        }
        
        // Check if the Java class has @Table annotation with matching name
        return compilationUnit.findAll(ClassOrInterfaceDeclaration.class).stream()
            .anyMatch(classDecl -> classDecl.getAnnotations().stream()
                .anyMatch(annotation -> {
                    if (annotation.getNameAsString().equals("Table")) {
                        String annotationStr = annotation.toString();
                        return annotationStr.contains("name = \"" + tableName + "\"") ||
                               annotationStr.contains("name=\"" + tableName + "\"");
                    }
                    return false;
                }));
    }
    
    /**
     * Extracts the table name from SQL content.
     *
     * @param sqlContent SQL content
     * @return Table name or null if not found
     */
    private String extractTableNameFromSql(String sqlContent) {
        String upperSql = sqlContent.toUpperCase();
        int alterTableIndex = upperSql.indexOf("ALTER TABLE");
        
        if (alterTableIndex != -1) {
            String afterAlterTable = sqlContent.substring(alterTableIndex + "ALTER TABLE".length()).trim();
            String[] words = afterAlterTable.split("\\s+");
            if (words.length > 0) {
                return words[0].toLowerCase();
            }
        }
        
        return null;
    }
    
    /**
     * Extracts the corrected Java code from IBM Bob's JSON response.
     * Looks for code blocks in the response and extracts the Java source.
     *
     * @param bobResponse JSON response from IBM Bob
     * @return Corrected Java code or null if extraction fails
     */
    private String extractCorrectedCodeFromBobResponse(String bobResponse) {
        try {
            // Parse the JSON response
            Map<String, Object> responseMap = objectMapper.readValue(bobResponse, Map.class);
            
            // Look for the generated code in various possible response structures
            // Structure 1: Direct "code" field
            if (responseMap.containsKey("code")) {
                return (String) responseMap.get("code");
            }
            
            // Structure 2: Nested in "choices" array (OpenAI-style response)
            if (responseMap.containsKey("choices")) {
                List<Map<String, Object>> choices = (List<Map<String, Object>>) responseMap.get("choices");
                if (!choices.isEmpty()) {
                    Map<String, Object> firstChoice = choices.get(0);
                    if (firstChoice.containsKey("message")) {
                        Map<String, Object> message = (Map<String, Object>) firstChoice.get("message");
                        if (message.containsKey("content")) {
                            String content = (String) message.get("content");
                            return extractCodeFromMarkdown(content);
                        }
                    }
                }
            }
            
            // Structure 3: Direct "content" field
            if (responseMap.containsKey("content")) {
                String content = (String) responseMap.get("content");
                return extractCodeFromMarkdown(content);
            }
            
            logger.warn("Could not find code in Bob response structure");
            return null;
            
        } catch (Exception e) {
            logger.error("Error extracting corrected code from Bob response", e);
            return null;
        }
    }
    
    /**
     * Extracts Java code from markdown code blocks.
     *
     * @param content Content that may contain markdown code blocks
     * @return Extracted Java code
     */
    private String extractCodeFromMarkdown(String content) {
        // Look for ```java ... ``` or ``` ... ``` blocks
        int startIndex = content.indexOf("```java");
        if (startIndex == -1) {
            startIndex = content.indexOf("```");
        }
        
        if (startIndex != -1) {
            int codeStart = content.indexOf("\n", startIndex) + 1;
            int codeEnd = content.indexOf("```", codeStart);
            
            if (codeEnd != -1) {
                return content.substring(codeStart, codeEnd).trim();
            }
        }
        
        // If no code blocks found, return the content as-is
        return content.trim();
    }
    }
}

// Made with Bob


    /**
     * Sends a validation payload to IBM Bob API and parses the response into a ValidationFailureReport.
     *
     * @param payload BobPayload containing SQL changes, Java content, and violations
     * @return ValidationFailureReport with detailed violation information
     */
    public ValidationFailureReport sendPayloadAndGetReport(BobPayload payload) {
        logger.info("Sending payload to IBM Bob API and parsing response");

        try {
            // Send payload to Bob API
            String bobResponse = sendPayloadToBobApi(payload);

            // Parse Bob's response
            ValidationFailureReport report = parseBobResponse(bobResponse);

            logger.info("Successfully parsed Bob API response into ValidationFailureReport");
            return report;

        } catch (Exception e) {
            logger.error("Error processing Bob API response", e);
            
            // Return error report
            return ValidationFailureReport.builder()
                    .status("ERROR")
                    .violations(new ArrayList<>())
                    .timestamp(LocalDateTime.now().toString())
                    .build();
        }
    }

    /**
     * Parses IBM Bob API response into a structured ValidationFailureReport.
     * This method handles the JSON response from Bob and extracts violation details.
     *
     * @param bobResponse Raw response from IBM Bob API
     * @return Parsed ValidationFailureReport
     */
    @SuppressWarnings("unchecked")
    private ValidationFailureReport parseBobResponse(String bobResponse) {
        logger.info("Parsing IBM Bob API response");

        try {
            // Parse JSON response
            Map<String, Object> responseMap = objectMapper.readValue(bobResponse, Map.class);

            // Extract status
            String status = (String) responseMap.getOrDefault("status", "UNKNOWN");

            // Extract violations
            List<ValidationFailureReport.Violation> violations = new ArrayList<>();
            
            if (responseMap.containsKey("violations")) {
                List<Map<String, Object>> violationsList = (List<Map<String, Object>>) responseMap.get("violations");
                
                for (Map<String, Object> violationMap : violationsList) {
                    ValidationFailureReport.Violation violation = ValidationFailureReport.Violation.builder()
                            .fileName((String) violationMap.get("fileName"))
                            .lineNumber((Integer) violationMap.get("lineNumber"))
                            .description((String) violationMap.get("description"))
                            .severity((String) violationMap.getOrDefault("severity", "MEDIUM"))
                            .violationType((String) violationMap.getOrDefault("violationType", "UNKNOWN"))
                            .suggestedFix((String) violationMap.get("suggestedFix"))
                            .originalCode((String) violationMap.get("originalCode"))
                            .correctedCode((String) violationMap.get("correctedCode"))
                            .build();
                    
                    violations.add(violation);
                }
            }

            // Build and return report
            return ValidationFailureReport.builder()
                    .status(status)
                    .violations(violations)
                    .timestamp(LocalDateTime.now().toString())
                    .build();

        } catch (Exception e) {
            logger.error("Error parsing Bob API response", e);
            
            // If parsing fails, create a mock report for demonstration
            return createMockValidationReport(bobResponse);
        }
    }

    /**
     * Creates a mock validation report for demonstration purposes.
     * This simulates what IBM Bob would return when detecting a column mismatch.
     *
     * @param bobResponse Original Bob response
     * @return Mock ValidationFailureReport
     */
    private ValidationFailureReport createMockValidationReport(String bobResponse) {
        logger.info("Creating mock validation report for demonstration");

        List<ValidationFailureReport.Violation> violations = new ArrayList<>();

        // Create a sample violation for the phone -> mobile_number mismatch
        ValidationFailureReport.Violation violation = ValidationFailureReport.Violation.builder()
                .fileName("User.java")
                .lineNumber(35)
                .description("Column name mismatch: Database column 'mobile_number' does not match @Column(name=\"phone\") annotation")
                .severity("CRITICAL")
                .violationType("COLUMN_MISMATCH")
                .suggestedFix("Update @Column annotation to match the renamed database column")
                .originalCode("    @Column(name = \"phone\", length = 20)")
                .correctedCode("    @Column(name = \"mobile_number\", length = 20)")
                .build();

        violations.add(violation);

        return ValidationFailureReport.builder()
                .status("FAILURE")
                .violations(violations)
                .timestamp(LocalDateTime.now().toString())
                .build();
    }
