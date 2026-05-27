package com.guardrail.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.javaparser.ast.CompilationUnit;
import com.guardrail.model.BobPayload;
import com.guardrail.model.ValidationFailureReport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Comprehensive JUnit tests for BobOrchestratorService.
 * Tests all methods including the auto-remediation orchestration workflow.
 */
@ExtendWith(MockitoExtension.class)
class BobOrchestratorServiceTest {

    private BobOrchestratorService bobOrchestratorService;

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private SchemaParserService schemaParserService;

    @Mock
    private JavaCodeScannerService javaCodeScannerService;

    private ObjectMapper objectMapper;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        bobOrchestratorService = new BobOrchestratorService();
        objectMapper = new ObjectMapper();
        
        // Inject mocked RestTemplate and ObjectMapper
        ReflectionTestUtils.setField(bobOrchestratorService, "restTemplate", restTemplate);
        ReflectionTestUtils.setField(bobOrchestratorService, "objectMapper", objectMapper);
        ReflectionTestUtils.setField(bobOrchestratorService, "bobApiEndpoint", "https://api.ibm.com/bob/validate");
        ReflectionTestUtils.setField(bobOrchestratorService, "bobApiKey", "test-api-key");
    }

    @Test
    void testSendPayloadToBobApi_Success() {
        // Arrange
        BobPayload payload = BobPayload.builder()
                .rawSqlChange("ALTER TABLE users RENAME COLUMN phone TO mobile_number")
                .targetJavaClassContent("public class User { }")
                .flaggedViolations(List.of("Column mismatch detected"))
                .build();

        String expectedResponse = "{\"status\":\"SUCCESS\"}";
        ResponseEntity<String> responseEntity = new ResponseEntity<>(expectedResponse, HttpStatus.OK);

        when(restTemplate.exchange(
                anyString(),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        )).thenReturn(responseEntity);

        // Act
        String result = bobOrchestratorService.sendPayloadToBobApi(payload);

        // Assert
        assertNotNull(result);
        assertEquals(expectedResponse, result);
        verify(restTemplate, times(1)).exchange(
                anyString(),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        );
    }

    @Test
    void testSendPayloadToBobApi_WithApiKey() {
        // Arrange
        BobPayload payload = BobPayload.builder()
                .rawSqlChange("ALTER TABLE users ADD COLUMN age INT")
                .targetJavaClassContent("public class User { }")
                .flaggedViolations(new ArrayList<>())
                .build();

        ResponseEntity<String> responseEntity = new ResponseEntity<>("{\"status\":\"SUCCESS\"}", HttpStatus.OK);

        ArgumentCaptor<HttpEntity> entityCaptor = ArgumentCaptor.forClass(HttpEntity.class);

        when(restTemplate.exchange(
                anyString(),
                eq(HttpMethod.POST),
                entityCaptor.capture(),
                eq(String.class)
        )).thenReturn(responseEntity);

        // Act
        bobOrchestratorService.sendPayloadToBobApi(payload);

        // Assert
        HttpEntity capturedEntity = entityCaptor.getValue();
        assertTrue(capturedEntity.getHeaders().containsKey("Authorization"));
        assertEquals("Bearer test-api-key", capturedEntity.getHeaders().getFirst("Authorization"));
    }

    @Test
    void testSendPayloadToBobApi_Error() {
        // Arrange
        BobPayload payload = BobPayload.builder()
                .rawSqlChange("ALTER TABLE users DROP COLUMN email")
                .targetJavaClassContent("public class User { }")
                .flaggedViolations(new ArrayList<>())
                .build();

        when(restTemplate.exchange(
                anyString(),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        )).thenThrow(new RuntimeException("Network error"));

        // Act
        String result = bobOrchestratorService.sendPayloadToBobApi(payload);

        // Assert
        assertNotNull(result);
        assertTrue(result.contains("ERROR"));
        assertTrue(result.contains("Network error"));
    }

    @Test
    void testValidateConfiguration_ValidConfig() {
        // Act
        boolean result = bobOrchestratorService.validateConfiguration();

        // Assert
        assertTrue(result);
    }

    @Test
    void testValidateConfiguration_MissingEndpoint() {
        // Arrange
        ReflectionTestUtils.setField(bobOrchestratorService, "bobApiEndpoint", "");

        // Act
        boolean result = bobOrchestratorService.validateConfiguration();

        // Assert
        assertFalse(result);
    }

    @Test
    void testHealthCheck_Success() {
        // Act
        boolean result = bobOrchestratorService.healthCheck();

        // Assert
        assertTrue(result);
    }

    @Test
    void testGenerateJavaPatch_Success() {
        // Arrange
        String brokenJavaCode = """
                @Entity
                @Table(name = "users")
                public class User {
                    @Column(name = "phone")
                    private String phone;
                }
                """;

        String sqlChangeDescription = "ALTER TABLE users RENAME COLUMN phone TO mobile_number";

        String bobResponse = """
                {
                    "choices": [{
                        "message": {
                            "content": "```java\\n@Entity\\n@Table(name = \\"users\\")\\npublic class User {\\n    @Column(name = \\"mobile_number\\")\\n    private String mobileNumber;\\n}\\n```"
                        }
                    }]
                }
                """;

        ResponseEntity<String> responseEntity = new ResponseEntity<>(bobResponse, HttpStatus.OK);

        when(restTemplate.exchange(
                anyString(),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        )).thenReturn(responseEntity);

        // Act
        String result = bobOrchestratorService.generateJavaPatch(brokenJavaCode, sqlChangeDescription);

        // Assert
        assertNotNull(result);
        assertTrue(result.contains("choices"));
        verify(restTemplate, times(1)).exchange(
                anyString(),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        );
    }

    @Test
    void testGenerateJavaPatch_WithSystemPrompt() {
        // Arrange
        String brokenJavaCode = "public class User { }";
        String sqlChangeDescription = "ALTER TABLE users ADD COLUMN age INT";

        ArgumentCaptor<HttpEntity> entityCaptor = ArgumentCaptor.forClass(HttpEntity.class);
        ResponseEntity<String> responseEntity = new ResponseEntity<>("{\"code\":\"fixed\"}", HttpStatus.OK);

        when(restTemplate.exchange(
                anyString(),
                eq(HttpMethod.POST),
                entityCaptor.capture(),
                eq(String.class)
        )).thenReturn(responseEntity);

        // Act
        bobOrchestratorService.generateJavaPatch(brokenJavaCode, sqlChangeDescription);

        // Assert
        HttpEntity capturedEntity = entityCaptor.getValue();
        Map<String, Object> requestBody = (Map<String, Object>) capturedEntity.getBody();
        
        assertNotNull(requestBody);
        assertEquals("granite-code-enterprise", requestBody.get("model"));
        assertEquals(0.1, requestBody.get("temperature"));
        
        List<Map<String, String>> messages = (List<Map<String, String>>) requestBody.get("messages");
        assertEquals(2, messages.size());
        assertEquals("system", messages.get(0).get("role"));
        assertEquals("user", messages.get(1).get("role"));
        assertTrue(messages.get(0).get("content").contains("Principal Enterprise Java Architect"));
    }

    @Test
    void testGenerateJavaPatch_Error() {
        // Arrange
        String brokenJavaCode = "public class User { }";
        String sqlChangeDescription = "ALTER TABLE users RENAME COLUMN phone TO mobile_number";

        when(restTemplate.exchange(
                anyString(),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        )).thenThrow(new RuntimeException("API error"));

        // Act
        String result = bobOrchestratorService.generateJavaPatch(brokenJavaCode, sqlChangeDescription);

        // Assert
        assertNotNull(result);
        assertTrue(result.contains("error"));
        assertTrue(result.contains("Failed to generate patch"));
    }

    @Test
    void testSendPayloadAndGetReport_Success() throws Exception {
        // Arrange
        BobPayload payload = BobPayload.builder()
                .rawSqlChange("ALTER TABLE users RENAME COLUMN phone TO mobile_number")
                .targetJavaClassContent("public class User { }")
                .flaggedViolations(List.of("Column mismatch"))
                .build();

        String bobResponse = """
                {
                    "status": "FAILURE",
                    "violations": [{
                        "fileName": "User.java",
                        "lineNumber": 35,
                        "description": "Column name mismatch",
                        "severity": "CRITICAL",
                        "violationType": "COLUMN_MISMATCH",
                        "suggestedFix": "Update @Column annotation",
                        "originalCode": "@Column(name = \\"phone\\")",
                        "correctedCode": "@Column(name = \\"mobile_number\\")"
                    }]
                }
                """;

        ResponseEntity<String> responseEntity = new ResponseEntity<>(bobResponse, HttpStatus.OK);

        when(restTemplate.exchange(
                anyString(),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        )).thenReturn(responseEntity);

        // Act
        ValidationFailureReport report = bobOrchestratorService.sendPayloadAndGetReport(payload);

        // Assert
        assertNotNull(report);
        assertEquals("FAILURE", report.getStatus());
        assertEquals(1, report.getViolations().size());
        
        ValidationFailureReport.Violation violation = report.getViolations().get(0);
        assertEquals("User.java", violation.getFileName());
        assertEquals(35, violation.getLineNumber());
        assertEquals("CRITICAL", violation.getSeverity());
    }

    @Test
    void testSendPayloadAndGetReport_ParseError() {
        // Arrange
        BobPayload payload = BobPayload.builder()
                .rawSqlChange("ALTER TABLE users RENAME COLUMN phone TO mobile_number")
                .targetJavaClassContent("public class User { }")
                .flaggedViolations(new ArrayList<>())
                .build();

        ResponseEntity<String> responseEntity = new ResponseEntity<>("Invalid JSON", HttpStatus.OK);

        when(restTemplate.exchange(
                anyString(),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        )).thenReturn(responseEntity);

        // Act
        ValidationFailureReport report = bobOrchestratorService.sendPayloadAndGetReport(payload);

        // Assert
        assertNotNull(report);
        assertEquals("FAILURE", report.getStatus());
        assertFalse(report.getViolations().isEmpty());
    }

    @Test
    void testOrchestrateAutoRemediation_Success() throws Exception {
        // Arrange
        Path migrationFile = tempDir.resolve("V2__rename_phone_column.sql");
        Files.writeString(migrationFile, "ALTER TABLE users RENAME COLUMN phone TO mobile_number;");

        Path entityDir = tempDir.resolve("entities");
        Files.createDirectories(entityDir);
        Path userJavaFile = entityDir.resolve("User.java");
        String originalJavaCode = """
                package com.example;
                
                import jakarta.persistence.*;
                
                @Entity
                @Table(name = "users")
                public class User {
                    @Column(name = "phone")
                    private String phone;
                }
                """;
        Files.writeString(userJavaFile, originalJavaCode);

        String sqlContent = "ALTER TABLE users RENAME COLUMN phone TO mobile_number;";
        when(schemaParserService.parseSqlFile(migrationFile)).thenReturn(sqlContent);
        when(javaCodeScannerService.scanEntityFiles(anyString())).thenReturn(List.of(userJavaFile));
        when(javaCodeScannerService.parseJavaFile(userJavaFile)).thenReturn(Optional.of(new CompilationUnit()));
        when(javaCodeScannerService.readJavaFileContent(userJavaFile)).thenReturn(originalJavaCode);

        String bobResponse = """
                {
                    "choices": [{
                        "message": {
                            "content": "```java\\npackage com.example;\\n\\nimport jakarta.persistence.*;\\n\\n@Entity\\n@Table(name = \\"users\\")\\npublic class User {\\n    @Column(name = \\"mobile_number\\")\\n    private String mobileNumber;\\n}\\n```"
                        }
                    }]
                }
                """;

        ResponseEntity<String> responseEntity = new ResponseEntity<>(bobResponse, HttpStatus.OK);
        when(restTemplate.exchange(
                anyString(),
                eq(HttpMethod.POST),
                any(HttpEntity.class),
                eq(String.class)
        )).thenReturn(responseEntity);

        // Act
        String result = bobOrchestratorService.orchestrateAutoRemediation(
                migrationFile,
                entityDir.toString(),
                schemaParserService,
                javaCodeScannerService
        );

        // Assert
        assertNotNull(result);
        assertTrue(result.contains("Auto-remediation completed"));
        verify(schemaParserService, times(1)).parseSqlFile(migrationFile);
        verify(javaCodeScannerService, times(1)).scanEntityFiles(anyString());
    }

    @Test
    void testOrchestrateAutoRemediation_EmptySqlContent() throws Exception {
        // Arrange
        Path migrationFile = tempDir.resolve("V2__empty.sql");
        Files.writeString(migrationFile, "");

        when(schemaParserService.parseSqlFile(migrationFile)).thenReturn("");

        // Act
        String result = bobOrchestratorService.orchestrateAutoRemediation(
                migrationFile,
                tempDir.toString(),
                schemaParserService,
                javaCodeScannerService
        );

        // Assert
        assertNotNull(result);
        assertTrue(result.contains("ERROR"));
        assertTrue(result.contains("Could not read migration file"));
    }

    @Test
    void testOrchestrateAutoRemediation_NoAffectedEntities() throws Exception {
        // Arrange
        Path migrationFile = tempDir.resolve("V2__rename_phone_column.sql");
        Files.writeString(migrationFile, "ALTER TABLE products RENAME COLUMN price TO cost;");

        Path entityDir = tempDir.resolve("entities");
        Files.createDirectories(entityDir);

        String sqlContent = "ALTER TABLE products RENAME COLUMN price TO cost;";
        when(schemaParserService.parseSqlFile(migrationFile)).thenReturn(sqlContent);
        when(javaCodeScannerService.scanEntityFiles(anyString())).thenReturn(new ArrayList<>());

        // Act
        String result = bobOrchestratorService.orchestrateAutoRemediation(
                migrationFile,
                entityDir.toString(),
                schemaParserService,
                javaCodeScannerService
        );

        // Assert
        assertNotNull(result);
        assertTrue(result.contains("Auto-remediation completed"));
        assertTrue(result.contains("0 patches applied"));
    }

    @Test
    void testOrchestrateAutoRemediation_ExceptionHandling() throws Exception {
        // Arrange
        Path migrationFile = tempDir.resolve("V2__rename_phone_column.sql");
        Files.writeString(migrationFile, "ALTER TABLE users RENAME COLUMN phone TO mobile_number;");

        when(schemaParserService.parseSqlFile(migrationFile))
                .thenThrow(new RuntimeException("File read error"));

        // Act
        String result = bobOrchestratorService.orchestrateAutoRemediation(
                migrationFile,
                tempDir.toString(),
                schemaParserService,
                javaCodeScannerService
        );

        // Assert
        assertNotNull(result);
        assertTrue(result.contains("ERROR"));
        assertTrue(result.contains("Auto-remediation failed"));
    }
}

// Made with Bob