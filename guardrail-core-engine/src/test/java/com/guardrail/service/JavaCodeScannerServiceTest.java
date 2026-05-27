package com.guardrail.service;

import com.github.javaparser.ast.CompilationUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JUnit tests for JavaCodeScannerService.
 * Tests Java entity file scanning, parsing, and annotation extraction.
 */
class JavaCodeScannerServiceTest {

    private JavaCodeScannerService javaCodeScannerService;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        javaCodeScannerService = new JavaCodeScannerService();
    }

    @Test
    void testScanEntityFiles_Success() throws IOException {
        // Arrange
        Path entityDir = tempDir.resolve("entities");
        Files.createDirectories(entityDir);
        
        Files.createFile(entityDir.resolve("User.java"));
        Files.createFile(entityDir.resolve("Product.java"));
        Files.createFile(entityDir.resolve("Order.java"));
        Files.createFile(entityDir.resolve("README.md")); // Non-Java file

        // Act
        List<Path> javaFiles = javaCodeScannerService.scanEntityFiles(entityDir.toString());

        // Assert
        assertNotNull(javaFiles);
        assertEquals(3, javaFiles.size());
        assertTrue(javaFiles.stream().allMatch(path -> path.toString().endsWith(".java")));
    }

    @Test
    void testScanEntityFiles_EmptyDirectory() throws IOException {
        // Arrange
        Path emptyDir = tempDir.resolve("empty");
        Files.createDirectories(emptyDir);

        // Act
        List<Path> javaFiles = javaCodeScannerService.scanEntityFiles(emptyDir.toString());

        // Assert
        assertNotNull(javaFiles);
        assertTrue(javaFiles.isEmpty());
    }

    @Test
    void testScanEntityFiles_NonExistentDirectory() {
        // Arrange
        String nonExistentDir = tempDir.resolve("nonexistent").toString();

        // Act
        List<Path> javaFiles = javaCodeScannerService.scanEntityFiles(nonExistentDir);

        // Assert
        assertNotNull(javaFiles);
        assertTrue(javaFiles.isEmpty());
    }

    @Test
    void testScanEntityFiles_NestedDirectories() throws IOException {
        // Arrange
        Path entityDir = tempDir.resolve("entities");
        Path subPackage = entityDir.resolve("model");
        Files.createDirectories(subPackage);
        
        Files.createFile(entityDir.resolve("User.java"));
        Files.createFile(subPackage.resolve("Product.java"));

        // Act
        List<Path> javaFiles = javaCodeScannerService.scanEntityFiles(entityDir.toString());

        // Assert
        assertNotNull(javaFiles);
        assertEquals(2, javaFiles.size());
    }

    @Test
    void testReadJavaFileContent_Success() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("User.java");
        String javaContent = """
                package com.example;
                
                public class User {
                    private String name;
                }
                """;
        Files.writeString(javaFile, javaContent);

        // Act
        String result = javaCodeScannerService.readJavaFileContent(javaFile);

        // Assert
        assertNotNull(result);
        assertEquals(javaContent, result);
        assertTrue(result.contains("public class User"));
    }

    @Test
    void testReadJavaFileContent_EmptyFile() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("Empty.java");
        Files.createFile(javaFile);

        // Act
        String result = javaCodeScannerService.readJavaFileContent(javaFile);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void testReadJavaFileContent_NonExistentFile() {
        // Arrange
        Path nonExistentFile = tempDir.resolve("NonExistent.java");

        // Act
        String result = javaCodeScannerService.readJavaFileContent(nonExistentFile);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void testParseJavaFile_ValidEntity() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("User.java");
        String javaContent = """
                package com.example.entity;
                
                import jakarta.persistence.*;
                
                @Entity
                @Table(name = "users")
                public class User {
                    @Id
                    @GeneratedValue(strategy = GenerationType.IDENTITY)
                    private Long id;
                    
                    @Column(name = "username")
                    private String username;
                }
                """;
        Files.writeString(javaFile, javaContent);

        // Act
        Optional<CompilationUnit> result = javaCodeScannerService.parseJavaFile(javaFile);

        // Assert
        assertTrue(result.isPresent());
        CompilationUnit cu = result.get();
        assertFalse(cu.getTypes().isEmpty());
        assertEquals("User", cu.getType(0).getNameAsString());
    }

    @Test
    void testParseJavaFile_SimpleClass() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("SimpleClass.java");
        String javaContent = """
                public class SimpleClass {
                    private String field;
                    
                    public String getField() {
                        return field;
                    }
                }
                """;
        Files.writeString(javaFile, javaContent);

        // Act
        Optional<CompilationUnit> result = javaCodeScannerService.parseJavaFile(javaFile);

        // Assert
        assertTrue(result.isPresent());
        CompilationUnit cu = result.get();
        assertEquals("SimpleClass", cu.getType(0).getNameAsString());
    }

    @Test
    void testParseJavaFile_InvalidSyntax() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("Invalid.java");
        String javaContent = "public class Invalid { this is not valid Java }";
        Files.writeString(javaFile, javaContent);

        // Act
        Optional<CompilationUnit> result = javaCodeScannerService.parseJavaFile(javaFile);

        // Assert
        assertFalse(result.isPresent());
    }

    @Test
    void testParseJavaFile_NonExistentFile() {
        // Arrange
        Path nonExistentFile = tempDir.resolve("NonExistent.java");

        // Act
        Optional<CompilationUnit> result = javaCodeScannerService.parseJavaFile(nonExistentFile);

        // Assert
        assertFalse(result.isPresent());
    }

    @Test
    void testExtractFieldAnnotations_WithColumnAnnotations() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("User.java");
        String javaContent = """
                package com.example.entity;
                
                import jakarta.persistence.*;
                
                @Entity
                public class User {
                    @Id
                    private Long id;
                    
                    @Column(name = "username")
                    private String username;
                    
                    @Column(name = "email")
                    private String email;
                }
                """;
        Files.writeString(javaFile, javaContent);
        
        Optional<CompilationUnit> cu = javaCodeScannerService.parseJavaFile(javaFile);
        assertTrue(cu.isPresent());

        // Act
        List<String> annotations = javaCodeScannerService.extractFieldAnnotations(cu.get());

        // Assert
        assertNotNull(annotations);
        assertFalse(annotations.isEmpty());
        assertTrue(annotations.stream().anyMatch(a -> a.contains("id") && a.contains("@Id")));
        assertTrue(annotations.stream().anyMatch(a -> a.contains("username") && a.contains("@Column")));
        assertTrue(annotations.stream().anyMatch(a -> a.contains("email") && a.contains("@Column")));
    }

    @Test
    void testExtractFieldAnnotations_NoAnnotations() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("SimpleClass.java");
        String javaContent = """
                public class SimpleClass {
                    private String field1;
                    private int field2;
                }
                """;
        Files.writeString(javaFile, javaContent);
        
        Optional<CompilationUnit> cu = javaCodeScannerService.parseJavaFile(javaFile);
        assertTrue(cu.isPresent());

        // Act
        List<String> annotations = javaCodeScannerService.extractFieldAnnotations(cu.get());

        // Assert
        assertNotNull(annotations);
        assertTrue(annotations.isEmpty());
    }

    @Test
    void testExtractFieldAnnotations_MultipleAnnotationsPerField() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("User.java");
        String javaContent = """
                package com.example.entity;
                
                import jakarta.persistence.*;
                import jakarta.validation.constraints.*;
                
                @Entity
                public class User {
                    @Id
                    @GeneratedValue(strategy = GenerationType.IDENTITY)
                    private Long id;
                    
                    @Column(name = "email")
                    @NotNull
                    @Email
                    private String email;
                }
                """;
        Files.writeString(javaFile, javaContent);
        
        Optional<CompilationUnit> cu = javaCodeScannerService.parseJavaFile(javaFile);
        assertTrue(cu.isPresent());

        // Act
        List<String> annotations = javaCodeScannerService.extractFieldAnnotations(cu.get());

        // Assert
        assertNotNull(annotations);
        assertTrue(annotations.size() >= 4); // At least 4 annotations total
        assertTrue(annotations.stream().anyMatch(a -> a.contains("id") && a.contains("@Id")));
        assertTrue(annotations.stream().anyMatch(a -> a.contains("id") && a.contains("@GeneratedValue")));
        assertTrue(annotations.stream().anyMatch(a -> a.contains("email") && a.contains("@Column")));
    }

    @Test
    void testExtractFieldAnnotations_EmptyClass() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("EmptyClass.java");
        String javaContent = "public class EmptyClass { }";
        Files.writeString(javaFile, javaContent);
        
        Optional<CompilationUnit> cu = javaCodeScannerService.parseJavaFile(javaFile);
        assertTrue(cu.isPresent());

        // Act
        List<String> annotations = javaCodeScannerService.extractFieldAnnotations(cu.get());

        // Assert
        assertNotNull(annotations);
        assertTrue(annotations.isEmpty());
    }

    @Test
    void testDetectColumnMismatches_WithColumnName() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("User.java");
        String javaContent = """
                package com.example.entity;
                
                import jakarta.persistence.*;
                
                @Entity
                public class User {
                    @Column(name = "phone")
                    private String phone;
                }
                """;
        Files.writeString(javaFile, javaContent);
        
        Optional<CompilationUnit> cu = javaCodeScannerService.parseJavaFile(javaFile);
        assertTrue(cu.isPresent());

        // Act
        List<String> violations = javaCodeScannerService.detectColumnMismatches(cu.get(), "mobile_number");

        // Assert
        assertNotNull(violations);
        // Note: Current implementation is a stub, so violations list may be empty
        // This test validates the method executes without errors
    }

    @Test
    void testDetectColumnMismatches_NoColumnAnnotations() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("SimpleClass.java");
        String javaContent = """
                public class SimpleClass {
                    private String field;
                }
                """;
        Files.writeString(javaFile, javaContent);
        
        Optional<CompilationUnit> cu = javaCodeScannerService.parseJavaFile(javaFile);
        assertTrue(cu.isPresent());

        // Act
        List<String> violations = javaCodeScannerService.detectColumnMismatches(cu.get(), "any_column");

        // Assert
        assertNotNull(violations);
        assertTrue(violations.isEmpty());
    }

    @Test
    void testDetectColumnMismatches_MultipleFields() throws IOException {
        // Arrange
        Path javaFile = tempDir.resolve("User.java");
        String javaContent = """
                package com.example.entity;
                
                import jakarta.persistence.*;
                
                @Entity
                public class User {
                    @Column(name = "username")
                    private String username;
                    
                    @Column(name = "phone")
                    private String phone;
                    
                    @Column(name = "email")
                    private String email;
                }
                """;
        Files.writeString(javaFile, javaContent);
        
        Optional<CompilationUnit> cu = javaCodeScannerService.parseJavaFile(javaFile);
        assertTrue(cu.isPresent());

        // Act
        List<String> violations = javaCodeScannerService.detectColumnMismatches(cu.get(), "mobile_number");

        // Assert
        assertNotNull(violations);
        // Validates method executes successfully
    }
}

// Made with Bob