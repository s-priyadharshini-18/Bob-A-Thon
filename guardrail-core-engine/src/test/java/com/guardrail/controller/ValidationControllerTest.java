package com.guardrail.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.javaparser.ast.CompilationUnit;
import com.guardrail.controller.ValidationController.ValidationRequest;
import com.guardrail.controller.ValidationController.ValidationResponse;
import com.guardrail.model.BobPayload;
import com.guardrail.model.ValidationFailureReport;
import com.guardrail.service.BobOrchestratorService;
import com.guardrail.service.GitPatchGenerator;
import com.guardrail.service.JavaCodeScannerService;
import com.guardrail.service.SchemaParserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * JUnit tests for ValidationController.
 * Tests REST endpoints for validation and health check.
 */
@ExtendWith(MockitoExtension.class)
class ValidationControllerTest {

    @Mock
    private SchemaParserService schemaParserService;

    @Mock
    private JavaCodeScannerService javaCodeScannerService;

    @Mock
    private BobOrchestratorService bobOrchestratorService;

    @Mock
    private GitPatchGenerator gitPatchGenerator;

    @InjectMocks
    private ValidationController validationController;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(validationController).build();
        objectMapper = new ObjectMapper();
    }

    @Test
    void testValidateSchemaChanges_Success() {
        // Arrange
        ValidationRequest request = new ValidationRequest();
        request.setSqlMigrationDirectory("mock-target-enterprise-app/src/main/resources/db/migration");
        request.setJavaEntityDirectory("mock-target-enterprise-app/src/main/java/com/example/target/entity");

        List<Path> sqlFiles = List.of(Paths.get("V2__rename_phone_column.sql"));
        List<Path> javaFiles = List.of(Paths.get("User.java"));
        String sqlContent = "ALTER TABLE users RENAME COLUMN phone TO mobile_number;";
        String javaContent = "public class User { @Column(name=\"phone\") private String phone; }";

        when(schemaParserService.readMigrationFiles(anyString())).thenReturn(sqlFiles);
        when(schemaParserService.parseSqlFile(any(Path.class))).thenReturn(sqlContent);
        when(schemaParserService.extractSchemaChanges(anyString())).thenReturn(List.of("RENAME_COLUMN_DETECTED"));
        when(javaCodeScannerService.scanEntityFiles(anyString())).thenReturn(javaFiles);
        when(javaCodeScannerService.readJavaFileContent(any(Path.class))).thenReturn(javaContent);
        when(javaCodeScannerService.parseJavaFile(any(Path.class))).thenReturn(Optional.of(new CompilationUnit()));
        when(javaCodeScannerService.extractFieldAnnotations(any(CompilationUnit.class))).thenReturn(List.of("phone -> @Column"));
        when(javaCodeScannerService.detectColumnMismatches(any(CompilationUnit.class), anyString())).thenReturn(new ArrayList<>());

        ValidationFailureReport mockReport = ValidationFailureReport.builder()
                .status("FAILURE")
                .violations(List.of(
                        ValidationFailureReport.Violation.builder()
                                .fileName("User.java")
                                .lineNumber(35)
                                .description("Column mismatch")
                                .build()
                ))
                .timestamp(LocalDateTime.now().toString())
                .build();

        when(bobOrchestratorService.sendPayloadAndGetReport(any(BobPayload.class))).thenReturn(mockReport);
        when(gitPatchGenerator.generateDetailedPatchFile(anyList(), anyString(), anyString()))
                .thenReturn("/patches/bob_fix_20260527.patch");

        // Act
        ResponseEntity<ValidationResponse> response = validationController.validateSchemaChanges(request);

        // Assert
        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("FAILURE", response.getBody().getStatus());
        assertEquals("Validation completed", response.getBody().getMessage());
        assertEquals(1, response.getBody().getSqlFilesAnalyzed());
        assertEquals(1, response.getBody().getJavaFilesAnalyzed());
        assertNotNull(response.getBody().getValidationFailureReport());
        assertNotNull(response.getBody().getPatchFilePath());

        verify(schemaParserService, times(1)).readMigrationFiles(anyString());
        verify(javaCodeScannerService, times(1)).scanEntityFiles(anyString());
        verify(bobOrchestratorService, times(1)).sendPayloadAndGetReport(any(BobPayload.class));
        verify(gitPatchGenerator, times(1)).generateDetailedPatchFile(anyList(), anyString(), anyString());
    }

    @Test
    void testValidateSchemaChanges_NoSqlFiles() {
        // Arrange
        ValidationRequest request = new ValidationRequest();
        request.setSqlMigrationDirectory("empty-directory");
        request.setJavaEntityDirectory("mock-target-enterprise-app/src/main/java");

        when(schemaParserService.readMigrationFiles(anyString())).thenReturn(new ArrayList<>());

        // Act
        ResponseEntity<ValidationResponse> response = validationController.validateSchemaChanges(request);

        // Assert
        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("WARNING", response.getBody().getStatus());
        assertTrue(response.getBody().getMessage().contains("No SQL migration files found"));

        verify(schemaParserService, times(1)).readMigrationFiles(anyString());
        verify(javaCodeScannerService, never()).scanEntityFiles(anyString());
    }

    @Test
    void testValidateSchemaChanges_NoJavaFiles() {
        // Arrange
        ValidationRequest request = new ValidationRequest();
        request.setSqlMigrationDirectory("mock-target-enterprise-app/src/main/resources/db/migration");
        request.setJavaEntityDirectory("empty-directory");

        List<Path> sqlFiles = List.of(Paths.get("V2__rename_phone_column.sql"));
        String sqlContent = "ALTER TABLE users RENAME COLUMN phone TO mobile_number;";

        when(schemaParserService.readMigrationFiles(anyString())).thenReturn(sqlFiles);
        when(schemaParserService.parseSqlFile(any(Path.class))).thenReturn(sqlContent);
        when(schemaParserService.extractSchemaChanges(anyString())).thenReturn(List.of("RENAME_COLUMN_DETECTED"));
        when(javaCodeScannerService.scanEntityFiles(anyString())).thenReturn(new ArrayList<>());

        // Act
        ResponseEntity<ValidationResponse> response = validationController.validateSchemaChanges(request);

        // Assert
        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("WARNING", response.getBody().getStatus());
        assertTrue(response.getBody().getMessage().contains("No Java entity files found"));

        verify(javaCodeScannerService, times(1)).scanEntityFiles(anyString());
        verify(bobOrchestratorService, never()).sendPayloadAndGetReport(any());
    }

    @Test
    void testValidateSchemaChanges_NoViolations() {
        // Arrange
        ValidationRequest request = new ValidationRequest();
        request.setSqlMigrationDirectory("mock-target-enterprise-app/src/main/resources/db/migration");
        request.setJavaEntityDirectory("mock-target-enterprise-app/src/main/java");

        List<Path> sqlFiles = List.of(Paths.get("V1__initial_schema.sql"));
        List<Path> javaFiles = List.of(Paths.get("User.java"));
        String sqlContent = "CREATE TABLE users (id INT PRIMARY KEY);";
        String javaContent = "public class User { }";

        when(schemaParserService.readMigrationFiles(anyString())).thenReturn(sqlFiles);
        when(schemaParserService.parseSqlFile(any(Path.class))).thenReturn(sqlContent);
        when(schemaParserService.extractSchemaChanges(anyString())).thenReturn(new ArrayList<>());
        when(javaCodeScannerService.scanEntityFiles(anyString())).thenReturn(javaFiles);
        when(javaCodeScannerService.readJavaFileContent(any(Path.class))).thenReturn(javaContent);
        when(javaCodeScannerService.parseJavaFile(any(Path.class))).thenReturn(Optional.of(new CompilationUnit()));
        when(javaCodeScannerService.extractFieldAnnotations(any(CompilationUnit.class))).thenReturn(new ArrayList<>());
        when(javaCodeScannerService.detectColumnMismatches(any(CompilationUnit.class), anyString())).thenReturn(new ArrayList<>());

        ValidationFailureReport mockReport = ValidationFailureReport.builder()
                .status("SUCCESS")
                .violations(new ArrayList<>())
                .timestamp(LocalDateTime.now().toString())
                .build();

        when(bobOrchestratorService.sendPayloadAndGetReport(any(BobPayload.class))).thenReturn(mockReport);

        // Act
        ResponseEntity<ValidationResponse> response = validationController.validateSchemaChanges(request);

        // Assert
        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("SUCCESS", response.getBody().getStatus());
        assertNull(response.getBody().getPatchFilePath()); // No patch generated when no violations

        verify(gitPatchGenerator, never()).generateDetailedPatchFile(anyList(), anyString(), anyString());
    }

    @Test
    void testValidateSchemaChanges_ExceptionHandling() {
        // Arrange
        ValidationRequest request = new ValidationRequest();
        request.setSqlMigrationDirectory("invalid-directory");
        request.setJavaEntityDirectory("invalid-directory");

        when(schemaParserService.readMigrationFiles(anyString()))
                .thenThrow(new RuntimeException("Directory not found"));

        // Act
        ResponseEntity<ValidationResponse> response = validationController.validateSchemaChanges(request);

        // Assert
        assertNotNull(response);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("ERROR", response.getBody().getStatus());
        assertTrue(response.getBody().getMessage().contains("Validation failed"));
    }

    @Test
    void testValidateSchemaChanges_WithMultipleFiles() {
        // Arrange
        ValidationRequest request = new ValidationRequest();
        request.setSqlMigrationDirectory("migrations");
        request.setJavaEntityDirectory("entities");

        List<Path> sqlFiles = List.of(
                Paths.get("V1__initial.sql"),
                Paths.get("V2__rename_column.sql"),
                Paths.get("V3__add_table.sql")
        );
        List<Path> javaFiles = List.of(
                Paths.get("User.java"),
                Paths.get("Product.java")
        );

        when(schemaParserService.readMigrationFiles(anyString())).thenReturn(sqlFiles);
        when(schemaParserService.parseSqlFile(any(Path.class))).thenReturn("ALTER TABLE users ADD COLUMN age INT;");
        when(schemaParserService.extractSchemaChanges(anyString())).thenReturn(List.of("ALTER_TABLE_DETECTED"));
        when(javaCodeScannerService.scanEntityFiles(anyString())).thenReturn(javaFiles);
        when(javaCodeScannerService.readJavaFileContent(any(Path.class))).thenReturn("public class User { }");
        when(javaCodeScannerService.parseJavaFile(any(Path.class))).thenReturn(Optional.of(new CompilationUnit()));
        when(javaCodeScannerService.extractFieldAnnotations(any(CompilationUnit.class))).thenReturn(new ArrayList<>());
        when(javaCodeScannerService.detectColumnMismatches(any(CompilationUnit.class), anyString())).thenReturn(new ArrayList<>());

        ValidationFailureReport mockReport = ValidationFailureReport.builder()
                .status("SUCCESS")
                .violations(new ArrayList<>())
                .timestamp(LocalDateTime.now().toString())
                .build();

        when(bobOrchestratorService.sendPayloadAndGetReport(any(BobPayload.class))).thenReturn(mockReport);

        // Act
        ResponseEntity<ValidationResponse> response = validationController.validateSchemaChanges(request);

        // Assert
        assertNotNull(response);
        assertEquals(3, response.getBody().getSqlFilesAnalyzed());
        assertEquals(2, response.getBody().getJavaFilesAnalyzed());
    }

    @Test
    void testHealthCheck_Success() {
        // Arrange
        when(bobOrchestratorService.healthCheck()).thenReturn(true);

        // Act
        ResponseEntity<Map<String, String>> response = validationController.healthCheck();

        // Assert
        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("UP", response.getBody().get("status"));
        assertEquals("Guardrail Core Engine", response.getBody().get("service"));
        assertEquals("CONFIGURED", response.getBody().get("bobApiConnectivity"));

        verify(bobOrchestratorService, times(1)).healthCheck();
    }

    @Test
    void testHealthCheck_BobApiNotConfigured() {
        // Arrange
        when(bobOrchestratorService.healthCheck()).thenReturn(false);

        // Act
        ResponseEntity<Map<String, String>> response = validationController.healthCheck();

        // Assert
        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("UP", response.getBody().get("status"));
        assertEquals("NOT_CONFIGURED", response.getBody().get("bobApiConnectivity"));
    }

    @Test
    void testHealthCheckEndpoint_Integration() throws Exception {
        // Arrange
        when(bobOrchestratorService.healthCheck()).thenReturn(true);

        // Act & Assert
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("Guardrail Core Engine"))
                .andExpect(jsonPath("$.bobApiConnectivity").value("CONFIGURED"));
    }

    @Test
    void testValidateEndpoint_Integration() throws Exception {
        // Arrange
        ValidationRequest request = new ValidationRequest();
        request.setSqlMigrationDirectory("migrations");
        request.setJavaEntityDirectory("entities");

        List<Path> sqlFiles = List.of(Paths.get("V1__test.sql"));
        List<Path> javaFiles = List.of(Paths.get("User.java"));

        when(schemaParserService.readMigrationFiles(anyString())).thenReturn(sqlFiles);
        when(schemaParserService.parseSqlFile(any(Path.class))).thenReturn("ALTER TABLE users ADD COLUMN age INT;");
        when(schemaParserService.extractSchemaChanges(anyString())).thenReturn(List.of("ALTER_TABLE_DETECTED"));
        when(javaCodeScannerService.scanEntityFiles(anyString())).thenReturn(javaFiles);
        when(javaCodeScannerService.readJavaFileContent(any(Path.class))).thenReturn("public class User { }");
        when(javaCodeScannerService.parseJavaFile(any(Path.class))).thenReturn(Optional.of(new CompilationUnit()));
        when(javaCodeScannerService.extractFieldAnnotations(any(CompilationUnit.class))).thenReturn(new ArrayList<>());
        when(javaCodeScannerService.detectColumnMismatches(any(CompilationUnit.class), anyString())).thenReturn(new ArrayList<>());

        ValidationFailureReport mockReport = ValidationFailureReport.builder()
                .status("SUCCESS")
                .violations(new ArrayList<>())
                .timestamp(LocalDateTime.now().toString())
                .build();

        when(bobOrchestratorService.sendPayloadAndGetReport(any(BobPayload.class))).thenReturn(mockReport);

        // Act & Assert
        mockMvc.perform(post("/api/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.message").value("Validation completed"));
    }

    @Test
    void testValidationRequest_GettersAndSetters() {
        // Arrange & Act
        ValidationRequest request = new ValidationRequest();
        request.setSqlMigrationDirectory("sql-dir");
        request.setJavaEntityDirectory("java-dir");

        // Assert
        assertEquals("sql-dir", request.getSqlMigrationDirectory());
        assertEquals("java-dir", request.getJavaEntityDirectory());
    }

    @Test
    void testValidationResponse_Builder() {
        // Arrange & Act
        ValidationResponse response = ValidationResponse.builder()
                .status("SUCCESS")
                .message("Test message")
                .sqlFilesAnalyzed(5)
                .javaFilesAnalyzed(10)
                .schemaChangesDetected(List.of("CHANGE1", "CHANGE2"))
                .patchFilePath("/path/to/patch")
                .build();

        // Assert
        assertEquals("SUCCESS", response.getStatus());
        assertEquals("Test message", response.getMessage());
        assertEquals(5, response.getSqlFilesAnalyzed());
        assertEquals(10, response.getJavaFilesAnalyzed());
        assertEquals(2, response.getSchemaChangesDetected().size());
        assertEquals("/path/to/patch", response.getPatchFilePath());
    }
}

// Made with Bob