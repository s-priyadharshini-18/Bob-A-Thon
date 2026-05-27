package com.guardrail.service;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Service responsible for scanning and analyzing Java entity files using JavaParser.
 * Detects JPA annotations, field mappings, and potential mismatches with database schema.
 */
@Service
public class JavaCodeScannerService {

    private static final Logger logger = LoggerFactory.getLogger(JavaCodeScannerService.class);
    private final JavaParser javaParser;

    public JavaCodeScannerService() {
        this.javaParser = new JavaParser();
    }

    /**
     * Scans Java entity files in the specified directory.
     *
     * @param entityDirectory Path to the directory containing Java entity files
     * @return List of Java file paths
     */
    public List<Path> scanEntityFiles(String entityDirectory) {
        logger.info("Scanning Java entity files from directory: {}", entityDirectory);
        
        try (Stream<Path> paths = Files.walk(Paths.get(entityDirectory))) {
            List<Path> javaFiles = paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .collect(Collectors.toList());
            
            logger.info("Found {} Java files", javaFiles.size());
            return javaFiles;
        } catch (IOException e) {
            logger.error("Error scanning entity files from directory: {}", entityDirectory, e);
            return new ArrayList<>();
        }
    }

    /**
     * Parses a Java file and returns its content as a string.
     *
     * @param javaFilePath Path to the Java file
     * @return Java file content as a string
     */
    public String readJavaFileContent(Path javaFilePath) {
        logger.info("Reading Java file: {}", javaFilePath);
        
        try {
            String content = Files.readString(javaFilePath);
            logger.debug("Successfully read Java file with {} characters", content.length());
            return content;
        } catch (IOException e) {
            logger.error("Error reading Java file: {}", javaFilePath, e);
            return "";
        }
    }

    /**
     * Parses a Java file using JavaParser and extracts the compilation unit.
     *
     * @param javaFilePath Path to the Java file
     * @return Optional CompilationUnit if parsing is successful
     */
    public Optional<CompilationUnit> parseJavaFile(Path javaFilePath) {
        logger.info("Parsing Java file with JavaParser: {}", javaFilePath);
        
        try {
            ParseResult<CompilationUnit> parseResult = javaParser.parse(javaFilePath);
            
            if (parseResult.isSuccessful() && parseResult.getResult().isPresent()) {
                logger.debug("Successfully parsed Java file");
                return parseResult.getResult();
            } else {
                logger.warn("Failed to parse Java file: {}", parseResult.getProblems());
                return Optional.empty();
            }
        } catch (IOException e) {
            logger.error("Error parsing Java file: {}", javaFilePath, e);
            return Optional.empty();
        }
    }

    /**
     * Extracts field annotations from a Java entity class.
     * This is a stub method to detect @Column annotations and their mappings.
     *
     * @param compilationUnit Parsed compilation unit
     * @return List of field-annotation mappings
     */
    public List<String> extractFieldAnnotations(CompilationUnit compilationUnit) {
        logger.info("Extracting field annotations from compilation unit");
        
        List<String> fieldAnnotations = new ArrayList<>();
        
        // Find all class declarations
        compilationUnit.findAll(ClassOrInterfaceDeclaration.class).forEach(classDecl -> {
            logger.debug("Analyzing class: {}", classDecl.getNameAsString());
            
            // Find all field declarations
            classDecl.findAll(FieldDeclaration.class).forEach(field -> {
                String fieldName = field.getVariables().get(0).getNameAsString();
                
                // Check for @Column annotation
                field.getAnnotations().forEach(annotation -> {
                    String annotationName = annotation.getNameAsString();
                    logger.debug("Found annotation @{} on field: {}", annotationName, fieldName);
                    fieldAnnotations.add(String.format("%s -> @%s", fieldName, annotationName));
                });
            });
        });
        
        logger.info("Extracted {} field annotations", fieldAnnotations.size());
        return fieldAnnotations;
    }

    /**
     * Detects potential mismatches between database column names and Java field annotations.
     * This is a stub method that should be enhanced with actual mismatch detection logic.
     *
     * @param compilationUnit Parsed compilation unit
     * @param sqlColumnName Column name from SQL schema change
     * @return List of detected violations
     */
    public List<String> detectColumnMismatches(CompilationUnit compilationUnit, String sqlColumnName) {
        logger.info("Detecting column mismatches for SQL column: {}", sqlColumnName);
        
        List<String> violations = new ArrayList<>();
        
        // TODO: Implement logic to compare SQL column names with @Column annotations
        // Example: Check if a renamed column in SQL still matches the @Column(name="...") in Java
        
        compilationUnit.findAll(FieldDeclaration.class).forEach(field -> {
            field.getAnnotations().forEach(annotation -> {
                if (annotation.getNameAsString().equals("Column")) {
                    // Extract column name from annotation
                    // Compare with sqlColumnName
                    // Add to violations if mismatch detected
                    logger.debug("Checking field annotation: {}", annotation);
                }
            });
        });
        
        logger.info("Detected {} potential violations", violations.size());
        return violations;
    }
}

// Made with Bob
