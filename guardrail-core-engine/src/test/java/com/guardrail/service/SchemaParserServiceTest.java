package com.guardrail.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JUnit tests for SchemaParserService.
 * Tests SQL migration file parsing and schema change extraction.
 */
class SchemaParserServiceTest {

    private SchemaParserService schemaParserService;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        schemaParserService = new SchemaParserService();
    }

    @Test
    void testReadMigrationFiles_Success() throws IOException {
        // Arrange
        Path migrationDir = tempDir.resolve("migrations");
        Files.createDirectories(migrationDir);
        
        Files.createFile(migrationDir.resolve("V1__initial_schema.sql"));
        Files.createFile(migrationDir.resolve("V2__rename_column.sql"));
        Files.createFile(migrationDir.resolve("V3__add_table.sql"));
        Files.createFile(migrationDir.resolve("README.md")); // Non-SQL file

        // Act
        List<Path> sqlFiles = schemaParserService.readMigrationFiles(migrationDir.toString());

        // Assert
        assertNotNull(sqlFiles);
        assertEquals(3, sqlFiles.size());
        assertTrue(sqlFiles.stream().allMatch(path -> path.toString().endsWith(".sql")));
    }

    @Test
    void testReadMigrationFiles_EmptyDirectory() throws IOException {
        // Arrange
        Path emptyDir = tempDir.resolve("empty");
        Files.createDirectories(emptyDir);

        // Act
        List<Path> sqlFiles = schemaParserService.readMigrationFiles(emptyDir.toString());

        // Assert
        assertNotNull(sqlFiles);
        assertTrue(sqlFiles.isEmpty());
    }

    @Test
    void testReadMigrationFiles_NonExistentDirectory() {
        // Arrange
        String nonExistentDir = tempDir.resolve("nonexistent").toString();

        // Act
        List<Path> sqlFiles = schemaParserService.readMigrationFiles(nonExistentDir);

        // Assert
        assertNotNull(sqlFiles);
        assertTrue(sqlFiles.isEmpty());
    }

    @Test
    void testReadMigrationFiles_NestedDirectories() throws IOException {
        // Arrange
        Path migrationDir = tempDir.resolve("migrations");
        Path subDir = migrationDir.resolve("archive");
        Files.createDirectories(subDir);
        
        Files.createFile(migrationDir.resolve("V1__schema.sql"));
        Files.createFile(subDir.resolve("V2__old_migration.sql"));

        // Act
        List<Path> sqlFiles = schemaParserService.readMigrationFiles(migrationDir.toString());

        // Assert
        assertNotNull(sqlFiles);
        assertEquals(2, sqlFiles.size());
    }

    @Test
    void testParseSqlFile_Success() throws IOException {
        // Arrange
        Path sqlFile = tempDir.resolve("test_migration.sql");
        String sqlContent = "ALTER TABLE users RENAME COLUMN phone TO mobile_number;";
        Files.writeString(sqlFile, sqlContent);

        // Act
        String result = schemaParserService.parseSqlFile(sqlFile);

        // Assert
        assertNotNull(result);
        assertEquals(sqlContent, result);
    }

    @Test
    void testParseSqlFile_MultilineContent() throws IOException {
        // Arrange
        Path sqlFile = tempDir.resolve("complex_migration.sql");
        String sqlContent = """
                -- Migration script
                ALTER TABLE users ADD COLUMN age INT;
                ALTER TABLE users ADD COLUMN city VARCHAR(100);
                
                -- Create index
                CREATE INDEX idx_users_age ON users(age);
                """;
        Files.writeString(sqlFile, sqlContent);

        // Act
        String result = schemaParserService.parseSqlFile(sqlFile);

        // Assert
        assertNotNull(result);
        assertTrue(result.contains("ALTER TABLE users ADD COLUMN age INT"));
        assertTrue(result.contains("CREATE INDEX"));
    }

    @Test
    void testParseSqlFile_EmptyFile() throws IOException {
        // Arrange
        Path sqlFile = tempDir.resolve("empty.sql");
        Files.createFile(sqlFile);

        // Act
        String result = schemaParserService.parseSqlFile(sqlFile);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void testParseSqlFile_NonExistentFile() {
        // Arrange
        Path nonExistentFile = tempDir.resolve("nonexistent.sql");

        // Act
        String result = schemaParserService.parseSqlFile(nonExistentFile);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void testExtractSchemaChanges_AlterTable() {
        // Arrange
        String sqlContent = "ALTER TABLE users ADD COLUMN email VARCHAR(255);";

        // Act
        List<String> changes = schemaParserService.extractSchemaChanges(sqlContent);

        // Assert
        assertNotNull(changes);
        assertFalse(changes.isEmpty());
        assertTrue(changes.contains("ALTER_TABLE_DETECTED"));
    }

    @Test
    void testExtractSchemaChanges_RenameColumn() {
        // Arrange
        String sqlContent = "ALTER TABLE users RENAME COLUMN phone TO mobile_number;";

        // Act
        List<String> changes = schemaParserService.extractSchemaChanges(sqlContent);

        // Assert
        assertNotNull(changes);
        assertEquals(2, changes.size());
        assertTrue(changes.contains("ALTER_TABLE_DETECTED"));
        assertTrue(changes.contains("RENAME_COLUMN_DETECTED"));
    }

    @Test
    void testExtractSchemaChanges_MultipleStatements() {
        // Arrange
        String sqlContent = """
                ALTER TABLE users ADD COLUMN age INT;
                ALTER TABLE products RENAME COLUMN price TO cost;
                CREATE TABLE orders (id INT PRIMARY KEY);
                """;

        // Act
        List<String> changes = schemaParserService.extractSchemaChanges(sqlContent);

        // Assert
        assertNotNull(changes);
        assertTrue(changes.contains("ALTER_TABLE_DETECTED"));
        assertTrue(changes.contains("RENAME_COLUMN_DETECTED"));
    }

    @Test
    void testExtractSchemaChanges_CaseInsensitive() {
        // Arrange
        String sqlContent = "alter table users rename column phone to mobile_number;";

        // Act
        List<String> changes = schemaParserService.extractSchemaChanges(sqlContent);

        // Assert
        assertNotNull(changes);
        assertTrue(changes.contains("ALTER_TABLE_DETECTED"));
        assertTrue(changes.contains("RENAME_COLUMN_DETECTED"));
    }

    @Test
    void testExtractSchemaChanges_NoChanges() {
        // Arrange
        String sqlContent = "SELECT * FROM users;";

        // Act
        List<String> changes = schemaParserService.extractSchemaChanges(sqlContent);

        // Assert
        assertNotNull(changes);
        assertTrue(changes.isEmpty());
    }

    @Test
    void testExtractSchemaChanges_EmptyContent() {
        // Arrange
        String sqlContent = "";

        // Act
        List<String> changes = schemaParserService.extractSchemaChanges(sqlContent);

        // Assert
        assertNotNull(changes);
        assertTrue(changes.isEmpty());
    }

    @Test
    void testExtractSchemaChanges_WithComments() {
        // Arrange
        String sqlContent = """
                -- This is a comment
                ALTER TABLE users RENAME COLUMN phone TO mobile_number;
                /* Multi-line comment
                   spanning multiple lines */
                ALTER TABLE products ADD COLUMN description TEXT;
                """;

        // Act
        List<String> changes = schemaParserService.extractSchemaChanges(sqlContent);

        // Assert
        assertNotNull(changes);
        assertTrue(changes.contains("ALTER_TABLE_DETECTED"));
        assertTrue(changes.contains("RENAME_COLUMN_DETECTED"));
    }
}

// Made with Bob