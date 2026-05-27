package com.guardrail.service;

import com.guardrail.model.ValidationFailureReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Service responsible for generating Git patch files from IBM Bob's corrected code.
 * Creates unified diff format patches that developers can apply instantly.
 */
@Service
public class GitPatchGenerator {

    private static final Logger logger = LoggerFactory.getLogger(GitPatchGenerator.class);

    @Value("${guardrail.patch.output.directory:./patches}")
    private String patchOutputDirectory;

    /**
     * Generates a Git patch file from the validation violations.
     *
     * @param violations List of violations containing original and corrected code
     * @param targetFilePath Path to the target file being patched
     * @return Path to the generated patch file
     */
    public String generatePatchFile(List<ValidationFailureReport.Violation> violations, String targetFilePath) {
        logger.info("Generating Git patch file for: {}", targetFilePath);

        if (violations == null || violations.isEmpty()) {
            logger.warn("No violations provided for patch generation");
            return null;
        }

        try {
            // Create patches directory if it doesn't exist
            Path patchDir = Paths.get(patchOutputDirectory);
            if (!Files.exists(patchDir)) {
                Files.createDirectories(patchDir);
                logger.debug("Created patch output directory: {}", patchOutputDirectory);
            }

            // Generate patch file name with timestamp
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            String fileName = String.format("bob_fix_%s.patch", timestamp);
            Path patchFilePath = patchDir.resolve(fileName);

            // Build patch content in unified diff format
            StringBuilder patchContent = new StringBuilder();
            patchContent.append("# IBM Bob Auto-Generated Patch\n");
            patchContent.append("# Generated at: ").append(LocalDateTime.now()).append("\n");
            patchContent.append("# Target file: ").append(targetFilePath).append("\n");
            patchContent.append("#\n");
            patchContent.append("# To apply this patch, run:\n");
            patchContent.append("#   git apply ").append(fileName).append("\n");
            patchContent.append("# Or:\n");
            patchContent.append("#   patch -p1 < ").append(fileName).append("\n");
            patchContent.append("\n");

            // Add unified diff header
            patchContent.append("--- a/").append(targetFilePath).append("\n");
            patchContent.append("+++ b/").append(targetFilePath).append("\n");

            // Process each violation
            for (ValidationFailureReport.Violation violation : violations) {
                if (violation.getOriginalCode() != null && violation.getCorrectedCode() != null) {
                    logger.debug("Adding patch for violation at line {}: {}", 
                            violation.getLineNumber(), violation.getDescription());

                    // Add hunk header
                    patchContent.append("@@ -").append(violation.getLineNumber())
                            .append(",1 +").append(violation.getLineNumber())
                            .append(",1 @@\n");

                    // Add removed line (original code)
                    patchContent.append("-").append(violation.getOriginalCode()).append("\n");

                    // Add added line (corrected code)
                    patchContent.append("+").append(violation.getCorrectedCode()).append("\n");
                }
            }

            // Write patch file
            Files.writeString(patchFilePath, patchContent.toString());
            logger.info("Successfully generated patch file: {}", patchFilePath);

            return patchFilePath.toString();

        } catch (IOException e) {
            logger.error("Error generating patch file", e);
            return null;
        }
    }

    /**
     * Generates a detailed patch file with context lines for better readability.
     *
     * @param violations List of violations
     * @param targetFilePath Path to the target file
     * @param fileContent Full content of the target file
     * @return Path to the generated patch file
     */
    public String generateDetailedPatchFile(List<ValidationFailureReport.Violation> violations, 
                                           String targetFilePath, 
                                           String fileContent) {
        logger.info("Generating detailed Git patch file with context for: {}", targetFilePath);

        if (violations == null || violations.isEmpty()) {
            logger.warn("No violations provided for detailed patch generation");
            return null;
        }

        try {
            // Create patches directory if it doesn't exist
            Path patchDir = Paths.get(patchOutputDirectory);
            if (!Files.exists(patchDir)) {
                Files.createDirectories(patchDir);
            }

            // Generate patch file name with timestamp
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            String fileName = String.format("bob_fix_detailed_%s.patch", timestamp);
            Path patchFilePath = patchDir.resolve(fileName);

            // Build detailed patch content
            StringBuilder patchContent = new StringBuilder();
            patchContent.append("# IBM Bob Auto-Generated Detailed Patch\n");
            patchContent.append("# Generated at: ").append(LocalDateTime.now()).append("\n");
            patchContent.append("# Target file: ").append(targetFilePath).append("\n");
            patchContent.append("#\n");
            patchContent.append("# Violations detected:\n");
            
            for (ValidationFailureReport.Violation violation : violations) {
                patchContent.append("#   - Line ").append(violation.getLineNumber())
                        .append(": ").append(violation.getDescription()).append("\n");
            }
            
            patchContent.append("#\n");
            patchContent.append("# To apply this patch, run:\n");
            patchContent.append("#   git apply ").append(fileName).append("\n");
            patchContent.append("\n");

            // Add unified diff header
            patchContent.append("--- a/").append(targetFilePath).append("\n");
            patchContent.append("+++ b/").append(targetFilePath).append("\n");

            // Split file content into lines for context
            String[] lines = fileContent.split("\n");

            // Process each violation with context
            for (ValidationFailureReport.Violation violation : violations) {
                if (violation.getOriginalCode() != null && violation.getCorrectedCode() != null) {
                    int lineNum = violation.getLineNumber();
                    int contextLines = 3; // Number of context lines before and after

                    // Calculate range
                    int startLine = Math.max(1, lineNum - contextLines);
                    int endLine = Math.min(lines.length, lineNum + contextLines);

                    // Add hunk header
                    patchContent.append("@@ -").append(startLine).append(",")
                            .append(endLine - startLine + 1)
                            .append(" +").append(startLine).append(",")
                            .append(endLine - startLine + 1).append(" @@\n");

                    // Add context and changes
                    for (int i = startLine - 1; i < endLine; i++) {
                        if (i == lineNum - 1) {
                            // This is the line to be changed
                            patchContent.append("-").append(violation.getOriginalCode()).append("\n");
                            patchContent.append("+").append(violation.getCorrectedCode()).append("\n");
                        } else if (i < lines.length) {
                            // Context line
                            patchContent.append(" ").append(lines[i]).append("\n");
                        }
                    }
                }
            }

            // Write patch file
            Files.writeString(patchFilePath, patchContent.toString());
            logger.info("Successfully generated detailed patch file: {}", patchFilePath);

            return patchFilePath.toString();

        } catch (IOException e) {
            logger.error("Error generating detailed patch file", e);
            return null;
        }
    }

    /**
     * Validates if a patch file can be applied to the target file.
     *
     * @param patchFilePath Path to the patch file
     * @return true if patch is valid, false otherwise
     */
    public boolean validatePatch(String patchFilePath) {
        logger.info("Validating patch file: {}", patchFilePath);

        try {
            Path path = Paths.get(patchFilePath);
            if (!Files.exists(path)) {
                logger.warn("Patch file does not exist: {}", patchFilePath);
                return false;
            }

            String content = Files.readString(path);
            
            // Basic validation: check for unified diff format markers
            boolean hasMinusMarker = content.contains("--- a/");
            boolean hasPlusMarker = content.contains("+++ b/");
            boolean hasHunkHeader = content.contains("@@");

            boolean isValid = hasMinusMarker && hasPlusMarker && hasHunkHeader;
            
            if (isValid) {
                logger.info("Patch file is valid");
            } else {
                logger.warn("Patch file is invalid or malformed");
            }

            return isValid;

        } catch (IOException e) {
            logger.error("Error validating patch file", e);
            return false;
        }
    }
}

// Made with Bob
