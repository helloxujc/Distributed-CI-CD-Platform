# CI/CD Pipeline Library

A Java library for validating CI/CD pipeline configurations and generating execution plans with dependency resolution.

## Overview

The CI/CD Pipeline Library provides comprehensive validation and execution planning for pipeline configurations defined in YAML. It handles YAML parsing, structural validation, dependency analysis (including circular dependency detection), and execution plan generation with topological sorting.

## Features

### Validation
- ✅ YAML syntax and structure validation with precise error positions
- ✅ Required field validation (pipeline name, stages, jobs)
- ✅ Job dependency analysis and circular dependency detection
- ✅ Pipeline-wide duplicate job name detection
- ✅ Stage and job name uniqueness validation
- ✅ Type correctness for all configuration fields
- ✅ Multi-error collection (reports all issues, not just first)
- ✅ Directory-level validation with duplicate pipeline name detection

### Execution Planning
- ✅ Topological sorting of jobs by dependencies
- ✅ Stage grouping with dependency-aware ordering
- ✅ Job dependency map construction for parallel execution
- ✅ ExecutionPlan generation ready for sequential or parallel execution

### Error Reporting
- ✅ IDE-friendly error format: `filename:line:column: ERROR, message`
- ✅ Clean error messages (no internal stack traces)
- ✅ Multi-error aggregation for comprehensive feedback

## Installation

### Gradle
```gradle
dependencies {
    implementation project(':pipeline-lib')
    // or when published:
    // implementation 'edu.northeastern.cs7580:pipeline-lib:1.0.0'
}
```

### Maven
```xml
<dependency>
    <groupId>edu.northeastern.cs7580</groupId>
    <artifactId>pipeline-lib</artifactId>
    <version>1.0.0</version>
</dependency>
```

## Requirements

- Java 21 or higher
- Dependencies managed automatically:
  - SnakeYAML 2.2
  - SLF4J 2.0.17
  - Lombok 1.18.30 (compile-only)

## Quick Start

### Basic Validation

```java
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineServiceFactory;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Pipeline;
import edu.northeastern.cs7580.cicd.pipelinelib.exception.ValidationException;

// Create service instance
PipelineService service = PipelineServiceFactory.create();

// Validate a single pipeline file
try{
    Pipeline pipeline = service.validatePipeline(
        Path.of(".pipelines/default.yaml")
    );
    System.out.

    println("✓ Pipeline '"+pipeline.getPipeline().

    getName() +"' is valid");
    }catch(
    ValidationException e){
    System.err.

    println("Validation failed:");
    System.err.

    println(e.getMessage());
    // Output:
    // .pipelines/default.yaml:15:3: ERROR, Duplicate job name 'compile'
    // .pipelines/default.yaml:22:5: ERROR, Job 'test' references undefined job 'build'
    }
```

### Directory Validation
```java
PipelineService service = PipelineServiceFactory.create();

try {
    service.validateDirectory(Path.of(".pipelines"));
    System.out.println("✓ All pipelines are valid and names are unique");
} catch (ValidationException e) {
    System.err.println("Validation errors:");
    System.err.println(e.getMessage());
}
```

### Generate Execution Plan
```java
PipelineService service = PipelineServiceFactory.create();
ExecutionPlan plan = service.createExecutionPlan(Path.of(".pipelines/build.yaml"));

// Sequential execution pattern
List<Job> allJobs = plan.getStages().stream()
    .flatMap(stage -> stage.getJobs().stream())
    .collect(Collectors.toList());

for (Job job : allJobs) {
    System.out.println("Executing: " + job.getName());
    executeJob(job);
}
```

## API Reference

### Core Interface: PipelineService

The main entry point for all pipeline operations.
```java
public interface PipelineService {
    Pipeline validatePipeline(Path configFile) throws ValidationException;
    void validateDirectory(Path directory) throws ValidationException;
    ExecutionPlan createExecutionPlan(Path configFile) throws ValidationException;
}
```

### Factory: PipelineServiceFactory

Creates fully configured service instances.
```java
PipelineService service = PipelineServiceFactory.create();
```

### Models (DTOs)

**ExecutionPlan** - Execution plan with stages and dependency map
```java
public class ExecutionPlan {
    List<StageExecution> getStages();
    Map<String, List<String>> getJobDependencies();
}
```

**Pipeline** - Validated pipeline configuration
```java
public class Pipeline {
    PipelineMetadata getPipeline();
    List<String> getStages();
    Map<String, Job> getJobs();
}
```

**Job** - Job definition with dependencies
```java
public class Job {
    String getName();
    String getStage();
    String getImage();
    Object getScript();  // String or List<String>
    List<String> getNeeds();
}
```

**StageExecution** - Stage with topologically sorted jobs
```java
public class StageExecution {
    String getStageName();
    List<Job> getJobs();  // In dependency order
}
```

### Exception: ValidationException
```java
public class ValidationException extends RuntimeException {
    ValidationException(String message);
    ValidationException(String message, Throwable cause);
}
```

## Usage Examples

### Example 1: Validate Before Execution
```java
PipelineService service = PipelineServiceFactory.create();

try {
    // Validate first
    Pipeline pipeline = service.validatePipeline(pipelineFile);
    
    // Generate execution plan
    ExecutionPlan plan = service.createExecutionPlan(pipelineFile);
    
    // Execute
    executePipeline(plan);
} catch (ValidationException e) {
    logger.error("Pipeline validation failed: {}", e.getMessage());
    System.exit(1);
}
```

### Example 2: Sequential Execution
```java
ExecutionPlan plan = service.createExecutionPlan(Path.of(".pipelines/build.yaml"));

// Flatten stages to get all jobs in topological order
List<Job> allJobs = plan.getStages().stream()
    .flatMap(stage -> stage.getJobs().stream())
    .collect(Collectors.toList());

// Execute jobs one by one
for (Job job : allJobs) {
    System.out.println("Running job: " + job.getName());
    JobResult result = executeJob(job);
    
    if (result.failed()) {
        System.err.println("Job failed, stopping pipeline");
        break;
    }
}
```

### Example 3: Parallel Execution with Dependencies
```java
ExecutionPlan plan = service.createExecutionPlan(configFile);
Map<String, List<String>> dependencies = plan.getJobDependencies();
Set<String> completed = new ConcurrentHashSet<>();
ExecutorService executor = Executors.newFixedThreadPool(4);

for (StageExecution stage : plan.getStages()) {
    for (Job job : stage.getJobs()) {
        List<String> jobDeps = dependencies.get(job.getName());
        
        // Wait until all dependencies are completed
        executor.submit(() -> {
            while (!completed.containsAll(jobDeps)) {
                Thread.sleep(100);
            }
            
            executeJob(job);
            completed.add(job.getName());
        });
    }
}

executor.shutdown();
executor.awaitTermination(1, TimeUnit.HOURS);
```

### Example 4: Inspect Dependencies
```java
ExecutionPlan plan = service.createExecutionPlan(configFile);
Map<String, List<String>> deps = plan.getJobDependencies();

// Display dependency information
for (Map.Entry<String, List<String>> entry : deps.entrySet()) {
    String jobName = entry.getKey();
    List<String> dependencies = entry.getValue();
    
    if (dependencies.isEmpty()) {
        System.out.println(jobName + " - no dependencies");
    } else {
        System.out.println(jobName + " depends on: " 
            + String.join(", ", dependencies));
    }
}

// Output:
// compile - no dependencies
// test depends on: compile
// deploy depends on: test
```

### Example 5: Integration with Dependency Injection

**Spring Framework:**
```java
@Configuration
public class PipelineConfig {
    @Bean
    public PipelineService pipelineService() {
        return PipelineServiceFactory.create();
    }
}

@Service
public class PipelineExecutor {
    private final PipelineService pipelineService;
    
    @Autowired
    public PipelineExecutor(PipelineService pipelineService) {
        this.pipelineService = pipelineService;
    }
    
    public void execute(Path configFile) {
        ExecutionPlan plan = pipelineService.createExecutionPlan(configFile);
        // ... execution logic
    }
}
```

## YAML Configuration Format

The library validates YAML pipeline configurations with the following structure:
```yaml
pipeline:
  name: my-pipeline
  description: Optional description

stages:
  - build
  - test
  - deploy

compile:
  - stage: build
  - image: maven:3.8-jdk21
  - script: mvn clean compile

unit-tests:
  - stage: test
  - image: maven:3.8-jdk21
  - script:
      - mvn test
      - mvn jacoco:report
  - needs: [compile]

deploy-app:
  - stage: deploy
  - image: kubectl:latest
  - script: kubectl apply -f deployment.yaml
  - needs: [unit-tests]
```

## Error Messages

The library provides clear, actionable error messages with file positions:
```
.pipelines/build.yaml:15:3: ERROR, Duplicate job name 'compile'
.pipelines/build.yaml:22:5: ERROR, Job 'test' references undefined job 'build'
.pipelines/build.yaml:30:7: ERROR, Circular dependency detected: job1 -> job2 -> job1
.pipelines/test.yaml:0:0: ERROR, Duplicate pipeline name 'default'
```

## Architecture

### Package Structure
```
edu.northeastern.cs7580.cicd.pipelinelib
├── api/                    (PUBLIC - exported)
│   ├── PipelineService
│   └── PipelineServiceFactory
├── model/                  (PUBLIC - exported)
│   ├── ExecutionPlan
│   ├── Pipeline
│   ├── Job
│   ├── StageExecution
│   └── PipelineMetadata
├── exceptions/             (PUBLIC - exported)
│   └── ValidationException
└── internal/               (INTERNAL - not exported)
    ├── services/
    ├── validators/
    ├── builder/
    └── parser/
```

### Module System Encapsulation

The library uses Java's module system to enforce API boundaries. Only packages explicitly exported in `module-info.java` are accessible to consumers:

**Exported (accessible):**
- `edu.northeastern.cs7580.cicd.pipelinelib.api`
- `edu.northeastern.cs7580.cicd.pipelinelib.model`
- `edu.northeastern.cs7580.cicd.pipelinelib.exception`

**Internal (hidden):**
- `edu.northeastern.cs7580.cicd.pipelinelib.internal.*`

Attempting to import internal classes will result in a compile-time error:
```
error: package edu.northeastern.cs7580.cicd.pipelinelib.internal.service is not visible
```

## Thread Safety

- ✅ **PipelineService** instances are thread-safe for concurrent validation operations
- ✅ **ExecutionPlan** and **Pipeline** objects are immutable after creation
- ✅ Collections returned by getters are unmodifiable views
- ⚠️ Do not share ExecutionPlan instances across threads during modification

## Testing

Run the test suite:
```bash
./gradlew :pipeline-lib:test
```

Generate coverage report:
```bash
./gradlew :pipeline-lib:jacocoTestReport
open build/reports/jacoco/test/html/index.html
```

## Building

Build the library:
```bash
./gradlew :pipeline-lib:build
```

Generate Javadoc:
```bash
./gradlew :pipeline-lib:javadoc
open build/docs/javadoc/index.html
```

Publish to Maven Local (for local testing):
```bash
./gradlew :pipeline-lib:publishToMavenLocal
```

## Code Quality

The library maintains high code quality standards:

- **Checkstyle:** Google Java Style Guide
- **SpotBugs:** Static analysis for bug detection
- **JaCoCo:** >70% code coverage
- **Javadoc:** Comprehensive documentation for all public APIs

Run quality checks:
```bash
./gradlew :pipeline-lib:check
```

## Design Principles

### 1. Defensive Programming
All public model classes use defensive copying to prevent external modification:
```java
// Getters return unmodifiable views
public List<StageExecution> getStages() {
    return Collections.unmodifiableList(stages);
}

// Setters create defensive copies
public void setJobs(Map<String, Job> jobs) {
    this.jobs = new HashMap<>(jobs);
}
```

### 2. Error Collection
Validation collects multiple errors before throwing, providing comprehensive feedback:
```java
// Bad: Fail-fast approach (user sees one error at a time)
if (missingField) {
    throw new ValidationException("Missing field");
}

// Good: Error collection (user sees all errors at once)
if (missingField) {
    errorCollector.addError(position, "Missing field");
}
// ... more validation ...
errorCollector.throwIfHasErrors();
```

### 3. Position-Aware Parsing
All validation errors include precise file locations for easy navigation:
```java
.pipelines/build.yaml:15:3: ERROR, Duplicate job name 'compile'
                      ↑  ↑
                   line  column
```

### 4. Clean Public API
External code only depends on interfaces and models, never implementation:

```java
// ✅ Good - depends on interface

import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;

// ❌ Bad - cannot import internal classes (enforced by module system)
import edu.northeastern.cs7580.cicd.pipelinelib.internal.service.PipelineValidationService;
// Compile error: package is not visible
```


## Validation Rules

The library enforces the following rules:

1. **Pipeline Section:** Required, must be a map with `name` field
2. **Stages:** At least one stage must have jobs assigned. If this key is not present then the default stages are assumed. The default stages are `build`, `test`, `docs`.
3. **Jobs:** Must have `stage`, `image`, and `script` fields
4. **Job Names:** Must be unique across entire pipeline
5. **Stage References:** Jobs must reference defined stages
6. **Dependencies:** Referenced jobs must exist and be in same stage
7. **Circular Dependencies:** Not allowed (detected via topological sort)
8. **Pipeline Names:** Must be unique within a directory

## Error Examples
```yaml
# Duplicate job name
compile:
  - stage: build
  - image: maven
compile:  # ← Error: line X
  - stage: test

# Missing required field
test-job:
  - stage: test
  # ← Error: Missing 'image' field

# Circular dependency
job1:
  - needs: [job2]
job2:
  - needs: [job1]  # ← Error: Circular dependency

# Undefined stage
deploy:
  - stage: production  # ← Error: Stage 'production' not defined
```

## Contributing

### Running Tests
```bash
# Run all tests
./gradlew :pipeline-lib:test

# Run specific test class
./gradlew :pipeline-lib:test --tests "*PipelineServiceTest"

# Run with coverage
./gradlew :pipeline-lib:test jacocoTestReport
```

### Code Style

The project follows Google Java Style Guide. Run Checkstyle:
```bash
./gradlew :pipeline-lib:checkstyleMain
```

### Static Analysis

Run SpotBugs to detect potential bugs:
```bash
./gradlew :pipeline-lib:spotbugsMain
```

## License

This library is part of the CS7580 DevOps course project at Northeastern University.

## Version History

### 1.0.0 (Current)
- Initial release
- Comprehensive validation with position-aware error reporting
- Execution plan generation with dependency map
- Java module system encapsulation
- Duplicate job name detection
- Clean exception handling with user-friendly messages