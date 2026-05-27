# Schema and API Evolution Guardrail - Demo Guide

This guide provides step-by-step instructions to run and demonstrate the Schema and API Evolution Guardrail system powered by IBM Bob.

## 🎯 Demo Overview

This system automatically detects breaking changes when database schemas evolve and uses IBM Bob to generate corrected Java code, preventing runtime failures in enterprise applications.

## 📋 Prerequisites

1. **Java 17 or 21** installed
2. **Maven 3.6+** installed
3. **IBM Bob API credentials** (API key and endpoint)
4. **Git** (optional, for applying patches)

## 🚀 Quick Start Demo

### Step 1: Configure IBM Bob API

Edit `guardrail-core-engine/src/main/resources/application.properties`:

```properties
# IBM Bob API Configuration
bob.api.endpoint=https://api.ibm.com/bob/validate
bob.api.key=YOUR_IBM_BOB_API_KEY_HERE

# Patch Output Directory
guardrail.patch.output.directory=./patches

# Server Configuration
server.port=8080
```

**Note:** Replace `YOUR_IBM_BOB_API_KEY_HERE` with your actual IBM Bob API key.

### Step 2: Build the Project

```bash
# Navigate to project root
cd SchemaAndAPIEvolutionGuardrail

# Build both modules
mvn clean install
```

### Step 3: Start the Guardrail Service

```bash
# Navigate to guardrail-core-engine
cd guardrail-core-engine

# Run the Spring Boot application
mvn spring-boot:run
```

The service will start on `http://localhost:8080`

### Step 4: Verify Service Health

Open a new terminal and check the health endpoint:

```bash
curl http://localhost:8080/api/health
```

Expected response:
```json
{
  "status": "UP",
  "service": "Guardrail Core Engine",
  "bobApiConnectivity": "CONFIGURED"
}
```

## 🎬 Demo Scenario: Column Rename Detection

This demo shows how the system detects and fixes a breaking change when a database column is renamed.

### Scenario Setup

**Database Change:** Column `phone` renamed to `mobile_number` in the `users` table

**File:** `mock-target-enterprise-app/src/main/resources/db/migration/V2__rename_phone_column.sql`
```sql
ALTER TABLE users RENAME COLUMN phone TO mobile_number;
```

**Broken Java Code:** `mock-target-enterprise-app/src/main/java/com/example/target/entity/User.java`
```java
@Entity
@Table(name = "users")
public class User {
    @Column(name = "phone", length = 20)  // ❌ Still references old column name
    private String phone;
}
```

### Step 5: Run Validation

Send a POST request to validate the schema changes:

```bash
curl -X POST http://localhost:8080/api/validate \
  -H "Content-Type: application/json" \
  -d '{
    "sqlMigrationDirectory": "mock-target-enterprise-app/src/main/resources/db/migration",
    "javaEntityDirectory": "mock-target-enterprise-app/src/main/java/com/example/target/entity"
  }'
```

### Step 6: Review the Response

The API returns two actionable items:

#### 1️⃣ Validation Failure Report (JSON)

```json
{
  "status": "FAILURE",
  "message": "Validation completed",
  "sqlFilesAnalyzed": 1,
  "javaFilesAnalyzed": 1,
  "schemaChangesDetected": ["RENAME_COLUMN_DETECTED"],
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
    "timestamp": "2026-05-27T06:30:00.000",
    "patchFilePath": "./patches/bob_fix_detailed_20260527_063000.patch"
  },
  "patchFilePath": "./patches/bob_fix_detailed_20260527_063000.patch"
}
```

#### 2️⃣ Git Patch File

The system generates a Git patch file at `./patches/bob_fix_detailed_20260527_063000.patch`:

```diff
# IBM Bob Auto-Generated Detailed Patch
# Generated at: 2026-05-27T06:30:00
# Target file: mock-target-enterprise-app/src/main/java/com/example/target/entity/User.java
#
# Violations detected:
#   - Line 35: Column name mismatch: Database column 'mobile_number' does not match @Column(name="phone") annotation
#
# To apply this patch, run:
#   git apply bob_fix_detailed_20260527_063000.patch

--- a/mock-target-enterprise-app/src/main/java/com/example/target/entity/User.java
+++ b/mock-target-enterprise-app/src/main/java/com/example/target/entity/User.java
@@ -35,1 +35,1 @@
-    @Column(name = "phone", length = 20)
+    @Column(name = "mobile_number", length = 20)
```

### Step 7: Apply the Patch

Apply the IBM Bob-generated patch to fix the code:

```bash
# Navigate to project root
cd SchemaAndAPIEvolutionGuardrail

# Apply the patch
git apply ./patches/bob_fix_detailed_20260527_063000.patch

# Or use patch command
patch -p1 < ./patches/bob_fix_detailed_20260527_063000.patch
```

### Step 8: Verify the Fix

Check that the Java code is now corrected:

```java
@Entity
@Table(name = "users")
public class User {
    @Column(name = "mobile_number", length = 20)  // ✅ Fixed!
    private String mobileNumber;
}
```

## 🔄 Auto-Remediation Demo (Advanced)

For automatic remediation without manual API calls:

### Step 9: Use Auto-Remediation Orchestration

Create a simple test or script to trigger auto-remediation:

```java
@Autowired
private BobOrchestratorService bobOrchestratorService;

@Autowired
private SchemaParserService schemaParserService;

@Autowired
private JavaCodeScannerService javaCodeScannerService;

public void runAutoRemediation() {
    Path migrationFile = Paths.get("mock-target-enterprise-app/src/main/resources/db/migration/V2__rename_phone_column.sql");
    String entityDirectory = "mock-target-enterprise-app/src/main/java/com/example/target/entity";
    
    String result = bobOrchestratorService.orchestrateAutoRemediation(
        migrationFile,
        entityDirectory,
        schemaParserService,
        javaCodeScannerService
    );
    
    System.out.println(result);
    // Output: "Auto-remediation completed: 1 patches applied, 0 errors encountered"
}
```

This will:
1. ✅ Read the SQL migration file
2. ✅ Parse the schema change
3. ✅ Find affected Java entities
4. ✅ Call IBM Bob to generate corrected code
5. ✅ Automatically write the fix back to User.java

## 🧪 Running Tests

### Run All Tests

```bash
mvn test
```

### Run Specific Test Suite

```bash
# Test Bob Orchestrator
mvn test -Dtest=BobOrchestratorServiceTest

# Test Schema Parser
mvn test -Dtest=SchemaParserServiceTest

# Test Java Scanner
mvn test -Dtest=JavaCodeScannerServiceTest

# Test Git Patch Generator
mvn test -Dtest=GitPatchGeneratorTest

# Test Controller
mvn test -Dtest=ValidationControllerTest
```

### View Test Coverage

```bash
mvn clean test jacoco:report
```

Open `target/site/jacoco/index.html` in a browser to view coverage report.

## 📊 Demo Presentation Flow

### 1. Introduction (2 minutes)
- Explain the problem: Database schema changes break Java applications
- Show the breaking change scenario (phone → mobile_number)

### 2. Live Demo (5 minutes)
- Start the service
- Show health check
- Send validation request
- Display the JSON response with violations
- Show the generated patch file
- Apply the patch
- Show the corrected code

### 3. Key Features Highlight (3 minutes)
- **Automated Detection:** Scans SQL migrations and Java entities
- **IBM Bob Integration:** Uses AI to generate correct code
- **Instant Patches:** Git-compatible patches ready to apply
- **Zero Downtime:** Catches issues before deployment

### 4. Architecture Overview (2 minutes)
- SchemaParserService → Reads SQL migrations
- JavaCodeScannerService → Parses Java entities with JavaParser
- BobOrchestratorService → Calls IBM Bob API
- GitPatchGenerator → Creates unified diff patches
- ValidationController → REST API for integration

## 🎯 Demo Tips

### For Best Results:

1. **Prepare the environment** before the demo
2. **Have the API key ready** and configured
3. **Test the demo flow** at least once beforehand
4. **Keep terminal windows organized** (one for service, one for curl commands)
5. **Use a JSON formatter** for pretty-printing responses
6. **Have backup slides** in case of network issues

### Common Issues:

**Issue:** IBM Bob API returns error
- **Solution:** Check API key and endpoint configuration
- **Fallback:** Demo uses mock responses when API is unavailable

**Issue:** Port 8080 already in use
- **Solution:** Change port in application.properties or kill existing process

**Issue:** Maven build fails
- **Solution:** Ensure Java 17+ is installed: `java -version`

## 🔗 API Endpoints Reference

### Health Check
```bash
GET http://localhost:8080/api/health
```

### Validate Schema Changes
```bash
POST http://localhost:8080/api/validate
Content-Type: application/json

{
  "sqlMigrationDirectory": "path/to/migrations",
  "javaEntityDirectory": "path/to/entities"
}
```

## 📝 Demo Script

```bash
# Terminal 1: Start the service
cd guardrail-core-engine
mvn spring-boot:run

# Terminal 2: Run demo commands
# 1. Health check
curl http://localhost:8080/api/health | jq

# 2. Validate schema changes
curl -X POST http://localhost:8080/api/validate \
  -H "Content-Type: application/json" \
  -d '{
    "sqlMigrationDirectory": "mock-target-enterprise-app/src/main/resources/db/migration",
    "javaEntityDirectory": "mock-target-enterprise-app/src/main/java/com/example/target/entity"
  }' | jq

# 3. List generated patches
ls -la ./patches/

# 4. View patch content
cat ./patches/bob_fix_detailed_*.patch

# 5. Apply patch
git apply ./patches/bob_fix_detailed_*.patch

# 6. Verify fix
cat mock-target-enterprise-app/src/main/java/com/example/target/entity/User.java
```

## 🎓 Additional Resources

- **IBM Bob Documentation:** [Link to IBM Bob docs]
- **JavaParser Documentation:** https://javaparser.org/
- **Spring Boot Documentation:** https://spring.io/projects/spring-boot
- **Flyway Migrations:** https://flywaydb.org/

## 🤝 Support

For issues or questions during the demo:
- Check logs in the terminal running the service
- Review `application.properties` configuration
- Ensure all dependencies are installed
- Verify IBM Bob API credentials

---

**Made with Bob** 🤖