package com.guardrail.service;

import com.guardrail.model.ValidationFailureReport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JUnit tests for GitPatchGenerator.
 * Tests Git patch file generation and validation.
 */
class GitPatchGeneratorTest {

    private GitPatchGenerator gitPatchGenerator;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        gitPatchGenerator = new GitPatchGenerator();
        // Set the patch output directory to temp directory for testing
        ReflectionTestUtils.setField(gitPatchGenerator, "patchOutputDirectory", tempDir.toString());
    }

    @Test
    void testGeneratePatchFile_Success() throws IOException {
        // Arrange
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        violations.add(ValidationFailureReport.Violation.builder()
                .fileName("User.java")
                .lineNumber(35)
                .description("Column name mismatch")
                .severity("CRITICAL")
                .violationType("COLUMN_MISMATCH")
                .originalCode("    @Column(name = \"phone\", length = 20)")
                .correctedCode("    @Column(name = \"mobile_number\", length = 20)")
                .build());

        String targetFilePath = "src/main/java/com/example/User.java";

        // Act
        String patchFilePath = gitPatchGenerator.generatePatchFile(violations, targetFilePath);

        // Assert
        assertNotNull(patchFilePath);
        assertTrue(Files.exists(Path.of(patchFilePath)));
        
        String patchContent = Files.readString(Path.of(patchFilePath));
        assertTrue(patchContent.contains("IBM Bob Auto-Generated Patch"));
        assertTrue(patchContent.contains(targetFilePath));
        assertTrue(patchContent.contains("--- a/" + targetFilePath));
        assertTrue(patchContent.contains("+++ b/" + targetFilePath));
        assertTrue(patchContent.contains("-    @Column(name = \"phone\", length = 20)"));
        assertTrue(patchContent.contains("+    @Column(name = \"mobile_number\", length = 20)"));
        assertTrue(patchContent.contains("@@ -35,1 +35,1 @@"));
    }

    @Test
    void testGeneratePatchFile_MultipleViolations() throws IOException {
        // Arrange
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        violations.add(ValidationFailureReport.Violation.builder()
                .lineNumber(35)
                .originalCode("    @Column(name = \"phone\")")
                .correctedCode("    @Column(name = \"mobile_number\")")
                .build());
        violations.add(ValidationFailureReport.Violation.builder()
                .lineNumber(42)
                .originalCode("    private String phone;")
                .correctedCode("    private String mobileNumber;")
                .build());

        String targetFilePath = "User.java";

        // Act
        String patchFilePath = gitPatchGenerator.generatePatchFile(violations, targetFilePath);

        // Assert
        assertNotNull(patchFilePath);
        String patchContent = Files.readString(Path.of(patchFilePath));
        assertTrue(patchContent.contains("@@ -35,1 +35,1 @@"));
        assertTrue(patchContent.contains("@@ -42,1 +42,1 @@"));
    }

    @Test
    void testGeneratePatchFile_NullViolations() {
        // Arrange
        String targetFilePath = "User.java";

        // Act
        String patchFilePath = gitPatchGenerator.generatePatchFile(null, targetFilePath);

        // Assert
        assertNull(patchFilePath);
    }

    @Test
    void testGeneratePatchFile_EmptyViolations() {
        // Arrange
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        String targetFilePath = "User.java";

        // Act
        String patchFilePath = gitPatchGenerator.generatePatchFile(violations, targetFilePath);

        // Assert
        assertNull(patchFilePath);
    }

    @Test
    void testGeneratePatchFile_ViolationWithoutCodes() throws IOException {
        // Arrange
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        violations.add(ValidationFailureReport.Violation.builder()
                .lineNumber(35)
                .description("Some violation")
                .originalCode(null)
                .correctedCode(null)
                .build());

        String targetFilePath = "User.java";

        // Act
        String patchFilePath = gitPatchGenerator.generatePatchFile(violations, targetFilePath);

        // Assert
        assertNotNull(patchFilePath);
        String patchContent = Files.readString(Path.of(patchFilePath));
        // Should still create patch file but without the violation details
        assertTrue(patchContent.contains("IBM Bob Auto-Generated Patch"));
    }

    @Test
    void testGeneratePatchFile_CreatesDirectory() throws IOException {
        // Arrange
        Path newPatchDir = tempDir.resolve("new_patches");
        ReflectionTestUtils.setField(gitPatchGenerator, "patchOutputDirectory", newPatchDir.toString());
        
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        violations.add(ValidationFailureReport.Violation.builder()
                .lineNumber(10)
                .originalCode("old code")
                .correctedCode("new code")
                .build());

        // Act
        String patchFilePath = gitPatchGenerator.generatePatchFile(violations, "Test.java");

        // Assert
        assertNotNull(patchFilePath);
        assertTrue(Files.exists(newPatchDir));
        assertTrue(Files.isDirectory(newPatchDir));
    }

    @Test
    void testGenerateDetailedPatchFile_Success() throws IOException {
        // Arrange
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        violations.add(ValidationFailureReport.Violation.builder()
                .fileName("User.java")
                .lineNumber(5)
                .description("Column name mismatch")
                .originalCode("    @Column(name = \"phone\")")
                .correctedCode("    @Column(name = \"mobile_number\")")
                .build());

        String targetFilePath = "User.java";
        String fileContent = """
                package com.example;
                
                import jakarta.persistence.*;
                
                @Entity
                public class User {
                    @Column(name = "phone")
                    private String phone;
                }
                """;

        // Act
        String patchFilePath = gitPatchGenerator.generateDetailedPatchFile(violations, targetFilePath, fileContent);

        // Assert
        assertNotNull(patchFilePath);
        assertTrue(Files.exists(Path.of(patchFilePath)));
        
        String patchContent = Files.readString(Path.of(patchFilePath));
        assertTrue(patchContent.contains("IBM Bob Auto-Generated Detailed Patch"));
        assertTrue(patchContent.contains("Violations detected:"));
        assertTrue(patchContent.contains("Line 5: Column name mismatch"));
        assertTrue(patchContent.contains("--- a/" + targetFilePath));
        assertTrue(patchContent.contains("+++ b/" + targetFilePath));
    }

    @Test
    void testGenerateDetailedPatchFile_WithContext() throws IOException {
        // Arrange
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        violations.add(ValidationFailureReport.Violation.builder()
                .lineNumber(7)
                .originalCode("    @Column(name = \"phone\")")
                .correctedCode("    @Column(name = \"mobile_number\")")
                .build());

        String fileContent = """
                line 1
                line 2
                line 3
                line 4
                line 5
                line 6
                line 7 - target
                line 8
                line 9
                line 10
                """;

        // Act
        String patchFilePath = gitPatchGenerator.generateDetailedPatchFile(violations, "Test.java", fileContent);

        // Assert
        assertNotNull(patchFilePath);
        String patchContent = Files.readString(Path.of(patchFilePath));
        // Should include context lines (3 before and 3 after)
        assertTrue(patchContent.contains("@@"));
    }

    @Test
    void testGenerateDetailedPatchFile_NullViolations() {
        // Arrange
        String targetFilePath = "User.java";
        String fileContent = "public class User { }";

        // Act
        String patchFilePath = gitPatchGenerator.generateDetailedPatchFile(null, targetFilePath, fileContent);

        // Assert
        assertNull(patchFilePath);
    }

    @Test
    void testGenerateDetailedPatchFile_EmptyViolations() {
        // Arrange
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        String targetFilePath = "User.java";
        String fileContent = "public class User { }";

        // Act
        String patchFilePath = gitPatchGenerator.generateDetailedPatchFile(violations, targetFilePath, fileContent);

        // Assert
        assertNull(patchFilePath);
    }

    @Test
    void testGenerateDetailedPatchFile_MultipleViolations() throws IOException {
        // Arrange
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        violations.add(ValidationFailureReport.Violation.builder()
                .lineNumber(5)
                .description("First violation")
                .originalCode("old code 1")
                .correctedCode("new code 1")
                .build());
        violations.add(ValidationFailureReport.Violation.builder()
                .lineNumber(10)
                .description("Second violation")
                .originalCode("old code 2")
                .correctedCode("new code 2")
                .build());

        String fileContent = "line 1\nline 2\nline 3\nline 4\nline 5\nline 6\nline 7\nline 8\nline 9\nline 10\nline 11\nline 12";

        // Act
        String patchFilePath = gitPatchGenerator.generateDetailedPatchFile(violations, "Test.java", fileContent);

        // Assert
        assertNotNull(patchFilePath);
        String patchContent = Files.readString(Path.of(patchFilePath));
        assertTrue(patchContent.contains("First violation"));
        assertTrue(patchContent.contains("Second violation"));
    }

    @Test
    void testValidatePatch_ValidPatch() throws IOException {
        // Arrange
        Path patchFile = tempDir.resolve("valid.patch");
        String validPatchContent = """
                # IBM Bob Patch
                --- a/User.java
                +++ b/User.java
                @@ -35,1 +35,1 @@
                -old code
                +new code
                """;
        Files.writeString(patchFile, validPatchContent);

        // Act
        boolean isValid = gitPatchGenerator.validatePatch(patchFile.toString());

        // Assert
        assertTrue(isValid);
    }

    @Test
    void testValidatePatch_InvalidPatch_MissingMarkers() throws IOException {
        // Arrange
        Path patchFile = tempDir.resolve("invalid.patch");
        String invalidPatchContent = "This is not a valid patch file";
        Files.writeString(patchFile, invalidPatchContent);

        // Act
        boolean isValid = gitPatchGenerator.validatePatch(patchFile.toString());

        // Assert
        assertFalse(isValid);
    }

    @Test
    void testValidatePatch_InvalidPatch_MissingHunkHeader() throws IOException {
        // Arrange
        Path patchFile = tempDir.resolve("invalid.patch");
        String invalidPatchContent = """
                --- a/User.java
                +++ b/User.java
                -old code
                +new code
                """;
        Files.writeString(patchFile, invalidPatchContent);

        // Act
        boolean isValid = gitPatchGenerator.validatePatch(patchFile.toString());

        // Assert
        assertFalse(isValid);
    }

    @Test
    void testValidatePatch_NonExistentFile() {
        // Arrange
        String nonExistentPath = tempDir.resolve("nonexistent.patch").toString();

        // Act
        boolean isValid = gitPatchGenerator.validatePatch(nonExistentPath);

        // Assert
        assertFalse(isValid);
    }

    @Test
    void testValidatePatch_EmptyFile() throws IOException {
        // Arrange
        Path patchFile = tempDir.resolve("empty.patch");
        Files.createFile(patchFile);

        // Act
        boolean isValid = gitPatchGenerator.validatePatch(patchFile.toString());

        // Assert
        assertFalse(isValid);
    }

    @Test
    void testPatchFileNaming() throws IOException {
        // Arrange
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        violations.add(ValidationFailureReport.Violation.builder()
                .lineNumber(1)
                .originalCode("old")
                .correctedCode("new")
                .build());

        // Act
        String patchFilePath1 = gitPatchGenerator.generatePatchFile(violations, "Test.java");
        Thread.sleep(1000); // Wait to ensure different timestamp
        String patchFilePath2 = gitPatchGenerator.generatePatchFile(violations, "Test.java");

        // Assert
        assertNotNull(patchFilePath1);
        assertNotNull(patchFilePath2);
        assertNotEquals(patchFilePath1, patchFilePath2); // Different timestamps
        assertTrue(patchFilePath1.contains("bob_fix_"));
        assertTrue(patchFilePath1.endsWith(".patch"));
    }

    @Test
    void testGeneratePatchFile_WithInstructions() throws IOException {
        // Arrange
        List<ValidationFailureReport.Violation> violations = new ArrayList<>();
        violations.add(ValidationFailureReport.Violation.builder()
                .lineNumber(10)
                .originalCode("old")
                .correctedCode("new")
                .build());

        // Act
        String patchFilePath = gitPatchGenerator.generatePatchFile(violations, "Test.java");

        // Assert
        String patchContent = Files.readString(Path.of(patchFilePath));
        assertTrue(patchContent.contains("To apply this patch, run:"));
        assertTrue(patchContent.contains("git apply"));
        assertTrue(patchContent.contains("patch -p1"));
    }
}

// Made with Bob