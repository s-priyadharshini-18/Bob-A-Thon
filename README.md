# IBM Bob DB Guardrail

A multi-module Maven workspace for database schema and API evolution guardrail system.

## Project Structure

```
ibm-bob-db-guardrail/
├── pom.xml (parent POM)
├── guardrail-core-engine/
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/guardrail/
│       │   ├── GuardrailApplication.java
│       │   ├── controller/
│       │   │   └── ValidationController.java
│       │   ├── model/
│       │   │   └── BobPayload.java
│       │   └── service/
│       │       ├── BobOrchestratorService.java
│       │       ├── JavaCodeScannerService.java
│       │       └── SchemaParserService.java
│       └── resources/
│           └── application.properties
└── mock-target-enterprise-app/
    ├── pom.xml
    └── src/main/
        ├── java/com/example/target/entity/
        │   └── User.java
        └── resources/db/migration/
            └── V2__rename_phone_column.sql
```

## Components

### 1. Guardrail Core Engine

A Spring Boot application that provides database schema and API evolution guardrail capabilities.

**Key Features:**
- Parses SQL migration files to detect schema changes
- Scans Java entity files using JavaParser to analyze JPA annotations
- Detects mismatches between database schema and Java entity mappings
- Sends validation payloads to IBM Bob API for analysis
- **Generates two actionable outputs when mismatches are detected:**
  1. **Validation Failure Report**: JSON payload with file name, line number, and breaking change description
  2. **Git Patch File**: Auto-generated .patch file with corrected code that can be applied instantly

**Dependencies:**
- Spring Boot Starter Web
- Lombok
- JavaParser Core (v3.25.10)
- Jackson (for JSON processing)

**Endpoints:**
- `POST /api/validate` - Validates schema changes and returns failure report + patch file
- `GET /api/health` - Health check endpoint

### 2. Mock Target Enterprise App

A mock enterprise application for testing the guardrail functionality.

**Contents:**
- **User.java**: JPA entity with `@Column(name = "phone")` annotation
- **V2__rename_phone_column.sql**: Flyway migration that renames `phone` to `mobile_number`

This intentional mismatch demonstrates the guardrail's ability to detect schema-entity inconsistencies.

## Building the Project

```bash
# Build all modules
mvn clean install

# Build specific module
cd guardrail-core-engine
mvn clean install
```

## Running the Guardrail Core Engine

```bash
cd guardrail-core-engine
mvn spring-boot:run
```

The application will start on port 8080.

## Configuration

Edit `guardrail-core-engine/src/main/resources/application.properties`:

```properties
# IBM Bob API Configuration
bob.api.endpoint=https://api.ibm.com/bob/validate
bob.api.key=YOUR_API_KEY_HERE

# File paths
guardrail.sql.migration.path=../mock-target-enterprise-app/src/main/resources/db/migration
guardrail.java.entity.path=../mock-target-enterprise-app/src/main/java/com/example/target/entity
```

## Usage Example

Send a validation request:

```bash
curl -X POST http://localhost:8080/api/validate \
  -H "Content-Type: application/json" \
  -d '{
    "sqlMigrationDirectory": "../mock-target-enterprise-app/src/main/resources/db/migration",
    "javaEntityDirectory": "../mock-target-enterprise-app/src/main/java/com/example/target/entity"
  }'
```

### Example Response

When IBM Bob detects a mismatch, the response includes two actionable items:

```json
{
  "status": "FAILURE",
  "message": "Validation completed",
  "sqlFilesAnalyzed": 1,
  "javaFilesAnalyzed": 1,
  "schemaChangesDetected": ["ALTER_TABLE_DETECTED", "RENAME_COLUMN_DETECTED"],
  "validationFailureReport": {
    "status": "FAILURE",
    "violations": [
      {
        "fileName": "User.java",
        "lineNumber": 35,
        "description": "Column name mismatch: Database column 'mobile_number' does not match @Column(name=\"phone\") annotation",
        "severity": "CRITICAL",
        "violationType": "COLUMN_MISMATCH",
        "suggestedFix": "Update @Column annotation to match the renamed database column",
        "originalCode": "    @Column(name = \"phone\", length = 20)",
        "correctedCode": "    @Column(name = \"mobile_number\", length = 20)"
      }
    ],
    "patchFilePath": "./patches/bob_fix_detailed_20260527_053015.patch",
    "timestamp": "2026-05-27T05:30:15"
  },
  "patchFilePath": "./patches/bob_fix_detailed_20260527_053015.patch"
}
```

### Applying the Generated Patch

The system automatically generates a Git patch file that can be applied instantly:

```bash
# Navigate to your project root
cd mock-target-enterprise-app

# Apply the patch
git apply ../guardrail-core-engine/patches/bob_fix_detailed_20260527_053015.patch

# Or use patch command
patch -p1 < ../guardrail-core-engine/patches/bob_fix_detailed_20260527_053015.patch
```

The patch file contains the corrected code:

```diff
# IBM Bob Auto-Generated Detailed Patch
# Generated at: 2026-05-27T05:30:15
# Target file: mock-target-enterprise-app/src/main/java/com/example/target/entity/User.java
#
# Violations detected:
#   - Line 35: Column name mismatch: Database column 'mobile_number' does not match @Column(name="phone") annotation
#
# To apply this patch, run:
#   git apply bob_fix_detailed_20260527_053015.patch

--- a/mock-target-enterprise-app/src/main/java/com/example/target/entity/User.java
+++ b/mock-target-enterprise-app/src/main/java/com/example/target/entity/User.java
@@ -32,7 +32,7 @@
      * but the database migration V2__rename_phone_column.sql renames it to "mobile_number".
      * This mismatch should be detected by the guardrail system.
      */
-    @Column(name = "phone", length = 20)
+    @Column(name = "mobile_number", length = 20)
     private String phone;
```

## Development Notes

- All services include comprehensive logging for debugging
- The JavaCodeScannerService uses JavaParser to analyze Java code structure
- The SchemaParserService reads and parses SQL migration files
- The BobOrchestratorService handles communication with IBM Bob API and parses responses
- The GitPatchGenerator creates unified diff format patches with context lines
- The ValidationController orchestrates the entire validation workflow and outputs both reports and patches
- Patch files are stored in `./patches` directory by default (configurable via `guardrail.patch.output.directory`)

## Key Components

### ValidationFailureReport
A structured model containing:
- Overall validation status
- List of violations with file name, line number, description, severity
- Original and corrected code snippets
- Path to generated patch file
- Timestamp

### GitPatchGenerator
Service that generates Git-compatible patch files:
- Creates unified diff format patches
- Includes context lines for better readability
- Adds metadata and application instructions
- Validates patch file format

### BobOrchestratorService
Enhanced to:
- Send payloads to IBM Bob API
- Parse JSON responses into structured reports
- Create mock reports for demonstration (when Bob API is unavailable)
- Extract violation details including corrected code

## Next Steps

1. Implement detailed column mismatch detection logic in `JavaCodeScannerService`
2. Enhance SQL parsing to extract specific DDL operations
3. Configure actual IBM Bob API credentials
4. Add comprehensive unit and integration tests
5. Implement CI/CD pipeline
6. Add support for multiple file patches in a single operation
7. Implement patch preview functionality
8. Add rollback mechanism for applied patches

## License

Copyright © 2026 IBM Corporation