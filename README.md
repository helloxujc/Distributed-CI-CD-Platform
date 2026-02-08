# CI/CD Pipeline System

A custom CI/CD system designed for local and remote pipeline execution with comprehensive validation, reporting, and Git integration. This project provides developers with a powerful command-line interface to manage, validate, and execute CI/CD pipelines defined in YAML configuration files.

## Project Overview

This system addresses the need for a flexible CI/CD solution that supports both local development workflows and remote execution. Unlike traditional CI/CD systems, this project prioritizes local execution capabilities while maintaining compatibility with remote deployment scenarios.

### Vision & Goals

- **Local-First Development**: Run complete CI/CD pipelines on developer machines without cloud dependencies
- **Git-Native**: All configuration lives in the repository, versioned alongside code
- **Developer-Friendly**: Clear error messages, intuitive CLI, and comprehensive validation
- **Flexible Deployment**: Seamless transition from local to remote execution

### Development Phases

**Phase 1**: All system components run locally on the developer's machine  
**Phase 2**: Distributed architecture with remote component execution and local CLI

## Current Features ✅

### Pipeline Validation (`verify` command)

The system provides comprehensive validation of YAML pipeline configurations:

- **Multi-Level Validation**: YAML structure → Stages → Jobs → Dependencies
- **Precise Error Reporting**: IDE-friendly format with `filename:line:column: ERROR, message`
- **Multiple Error Collection**: See all issues at once instead of fix-one-at-a-time
- **Type Safety**: Validates data types to catch configuration mistakes early
- **Dependency Analysis**: Detects circular dependencies with complete cycle reporting
- **Repository Awareness**: Enforces `.pipelines/` directory structure

#### Usage
```bash
# Verify a specific pipeline file
cicd verify .pipelines/default.yaml

# Verify all pipelines in directory
cicd verify .pipelines/
```

#### Example Output

**Valid Configuration:**
```bash
$ cicd verify .pipelines/default.yaml
OK: /path/to/repo/.pipelines/default.yaml
```

**Invalid Configuration:**
```bash
$ cicd verify .pipelines/bad-config.yaml
.pipelines/bad-config.yaml:2:9: ERROR, Wrong type for 'pipeline.name'. Expected String, got integer
.pipelines/bad-config.yaml:15:5: ERROR, Job 'deploy' references non-existent stage 'production'
.pipelines/bad-config.yaml:20:1: ERROR, Cycle detected in 'needs' requirements: job1 -> job2 -> job3 -> job1
```

### Dry Run (`dryrun` command)

Preview pipeline execution order without running:

```bash
cicd dryrun .pipelines/default.yaml
```

The `dryrun` command validates the configuration file and prints the execution order showing stages and their jobs with full job details.

#### Example Output
```yaml
build:
    compile:
        image: gradle:8.12-jdk21
        script:
        - ./gradlew classes
test:
    unittests:
        image: gradle:8.12-jdk21
        script:
        - ./gradlew test
    reports:
        image: gradle:8.12-jdk21
        script:
        - ./gradlew check
docs:
    javadoc:
        image: gradle:8.12-jdk21
        script:
        - ./gradlew javadoc
```

**Note**: The output of `dryrun` is valid YAML but not a valid pipeline configuration format. It shows the execution plan with jobs organized by stage in execution order, respecting job dependencies defined via `needs`.

## Planned Features (Future Sprints) 🚧

### Pipeline Execution (`run` command)

Execute pipelines locally or remotely with flexible Git integration:
```bash
# Run pipeline by name
cicd run --name default

# Run specific pipeline file
cicd run --file .pipelines/pipeline.yaml

# Run from specific branch/commit
cicd run --name default --branch feature-x
cicd run --name default --branch main --commit 61b1b60
```

**Key Capabilities:**
- Execute pipelines using Docker containers
- Support for specific Git branches and commits
- Stage-by-stage execution with dependency resolution
- Real-time progress reporting

### Pipeline Reporting (`report` command)

Track and analyze pipeline execution history:
```bash
# All runs for a pipeline
cicd report --pipeline default

# Specific run details
cicd report --pipeline default --run 1

# Stage-level details
cicd report --pipeline default --run 1 --stage build

# Job-level details
cicd report --pipeline default --run 1 --stage build --job compile
```

**Tracked Information:**
- Execution timestamps (start/end)
- Success/failure status
- Git context (branch, commit hash, repository)
- Run numbers and sequences
- Stage and job execution details

## Pipeline Configuration Format

### Basic Structure
```yaml
pipeline:
  name: my-pipeline
  description: A sample CI/CD pipeline

stages:
  - build
  - test
  - deploy

jobs:
  compile:
    - stage: build
    - image: gradle:jdk21
    - script: gradle build

  unit-tests:
    - stage: test
    - image: gradle:jdk21
    - script: gradle test

  check-styles:
    - stage: test
    - image: gradle:jdk21
    - script: gradle checkstyleMain checkstyleTest 
    - needs: [unit-tests]

  deploy-prod:
    - stage: deploy
    - image: alpine:latest
    - script: ./deploy.sh
```

### Configuration Reference

#### Pipeline Metadata
| Key | Type | Required | Description |
|-----|------|----------|-------------|
| `pipeline.name` | String | ✅ | Unique pipeline identifier |
| `pipeline.description` | String | ⭕ | Optional pipeline description |

#### Stages
| Key | Type | Required | Description |
|-----|------|----------|-------------|
| `stages` | List[String] | ⭕ | Stage names in execution order. Defaults to `["build", "test", "docs"]` |

#### Jobs
| Key | Type | Required | Description |
|-----|------|----------|-------------|
| `<job-name>.stage` | String | ✅ | Stage assignment (must match defined stage) |
| `<job-name>.image` | String | ✅ | Docker image from DockerHub |
| `<job-name>.script` | String or List[String] | ✅ | Command(s) to execute |
| `<job-name>.needs` | List[String] | ⭕ | Job dependencies (same stage only) |

### Validation Rules

A valid pipeline configuration must satisfy:

1. **Stage Requirements**
   - At least one stage defined (or use defaults)
   - No empty stages (each stage must have ≥1 job)
   - Stage names must be unique

2. **Job Requirements**
   - Job names must be unique within pipeline
   - Required fields: `stage`, `image`, `script`
   - Stage reference must be valid
   - Script can be single string or list of strings

3. **Dependency Rules**
   - `needs` list cannot be empty if specified
   - Referenced jobs must exist in same stage
   - No circular dependencies allowed

### Example: Complex Pipeline
```yaml
pipeline:
  name: default
  description: Default build for nightly builds

stages:
  - build
  - test
  - doc
  - deploy

# Build Stage
compile:
  - stage: build
  - image: gradle:jdk21-corretto
  - script: 'gradle build'

# Test Stage - Multiple Jobs
statics:
  - stage: test
  - image: gradle:jdk21-corretto
  - script:
    - gradle checkstyleMain
    - gradle checkstyleTest
    - gradle spotbugsMain

tests:
  - stage: test
  - image: gradle:jdk21-corretto
  - needs: [statics]
  - script: 'gradle test jacocoTestReport'

# Documentation
docs:
  - stage: doc
  - image: gradle:jdk21-corretto
  - script: 'gradle javadoc'

# Deployment
package:
  - stage: deploy
  - image: gradle:jdk21-corretto
  - script: 'gradle assembleDist'
```

## Architecture

### Project Structure 

> **Current Architecture**: Monolithic (all components in single application)  
> **Future Plan**: Microservices architecture for distributed execution
```
src/main/java/edu/northeastern/cs7580/cicd/
├── cli/
│   ├── CicdCli.java                    # ✅ Implemented
│   ├── commands/
│   │   ├── VerifyCommand.java          # ✅ Implemented
│   │   ├── DryRunCommand.java          # ✅ Implemented
│   │   ├── RunCommand.java             # 🚧 Planned
│   │   └── ReportCommand.java          # 🚧 Planned
│   └── core/
│       ├── DefaultPathResolver.java    # ✅ Implemented
│       ├── ExitCodes.java              # ✅ Implemented
│       ├── PathPolicy.java             # ✅ Implemented
│       └── RepoRootDetector.java       # ✅ Implemented
├── common/
│   └── exceptions/
│       ├── ValidationException.java    # ✅ Implemented
│       ├── ValidationError.java        # ✅ Implemented
│       └── ValidationErrorCollector.java # ✅ Implemented
│   
├── pipeline/
│   ├── builder/
│   │   └── ExecutionPlanBuilder.java   # ✅ Implemented
│   ├── dryrun/
│   │   ├── DefaultDryrunFormatter.java # ✅ Implemented
│   │   └── DryrunFormatter.java        # ✅ Implemented
│   ├── entities/
│   │   ├── ExecutionPlan.java          # ✅ Implemented
│   │   ├── Job.java                    # ✅ Implemented
│   │   ├── Pipeline.java               # ✅ Implemented
│   │   ├── PipelineMetadata.java       # ✅ Implemented
│   │   └── StageExecution.java         # ✅ Implemented
│   ├── services/
│   │   ├── PipelineDryRunService.java  # ✅ Implemented
│   │   ├── PipelineValidationService.java  # ✅ Implemented
│   │   ├── PositionAwareYamlParser.java    # ✅ Implemented
│   │   ├── PipelineExecutionService.java   # 🚧 Planned
│   │   └── PipelineReportingService.java   # 🚧 Planned
│   └── validators/
│       ├── YamlValidator.java          # ✅ Implemented
│       ├── StageValidator.java         # ✅ Implemented
│       ├── JobValidator.java           # ✅ Implemented
│       └── NeedValidator.java          # ✅ Implemented
├── execution/                           # 🚧 Planned
│   ├── docker/
│   ├── orchestration/
│   └── runtime/
└── reporting/                           # 🚧 Planned
    ├── storage/
    └── formatters/
```

### Current Validation Architecture

The validation system uses a four-stage pipeline:

1. **YamlValidator**: Basic YAML structure and required fields
2. **StageValidator**: Stage rules and requirements
3. **JobValidator**: Job definitions and constraints
4. **NeedValidator**: Dependency validation and cycle detection

**Error Reporting System:**
- `PositionAwareYamlParser`: Tracks precise line/column positions using SnakeYAML's Composer API
- `ValidationErrorCollector`: Accumulates errors during validation
- `ValidationError`: Immutable error records with location data

This architecture enables:
- Reporting multiple errors simultaneously
- Exact file locations for each error
- IDE-friendly error message formatting (`file:line:column: message`)

### Dry Run Architecture

The dry run system builds an execution plan from validated pipeline configurations:

**Components:**
- `ExecutionPlanBuilder`: Constructs execution plans with topological sorting for job dependencies
- `ExecutionPlan`: Contains ordered stages with their jobs respecting `needs` dependencies
- `StageExecution`: Represents a stage with its ordered jobs
- `DryrunFormatter`: Interface for formatting execution plans
- `DefaultDryrunFormatter`: YAML-based formatter for execution plan output

**Process:**
1. Parse and validate pipeline configuration
2. Build execution plan with dependency resolution
3. Format execution plan showing stage-by-stage job execution order

### CLI Framework

Built with [Picocli](https://picocli.info/) for:
- Command parsing and validation
- Automatic help generation
- Type-safe option handling
- Subcommand architecture

**Exit Codes:**
The CLI uses standardized exit codes to indicate different failure conditions:

**Success:**
- `0` (OK) - Command completed successfully

**Operational Errors (1-5):**
- `1` (CONFIG_VALIDATION_ERROR) - Invalid YAML structure, missing fields, circular dependencies, or validation errors
- `2` (RUNTIME_EXECUTION_ERROR) - Pipeline execution failed (future feature)
- `3` (GIT_REPOSITORY_ERROR) - Command not run from Git repository root or Git operations failed
- `4` (DOCKER_ERROR) - Container operations failed (future feature)
- `5` (DATABASE_ERROR) - Storage/retrieval of execution history failed (future feature)

**User Input Errors (10+):**
- `10` (INVALID_CLI_ARGUMENTS) - Missing arguments, invalid path format, or malformed options

## Getting Started

### Prerequisites

- **Java**: 21 or higher
- **Gradle**: 8.x
- **Git**: Repository must be initialized
- **Docker**: Required for pipeline execution (future feature)

### Installation
```bash
# Clone the repository
git clone <repository-url>
cd <project-directory>

# Build the project
./gradlew build

# Run tests
./gradlew test

# Create distribution
./gradlew assembleDist
```

### Quick Start

1. **Initialize your repository:**
```bash
git init
mkdir .pipelines
```

2. **Create a pipeline configuration:**
```yaml
# .pipelines/default.yaml
pipeline:
  name: default
  description: My first pipeline

stages:
  - build
  - test

jobs:
  compile:
    - stage: build
    - image: gradle:jdk21
    - script: gradle build
```

3. **Validate the configuration:**
```bash
cicd verify .pipelines/default.yaml
```

4. **Preview execution order:**
```bash
cicd dryrun .pipelines/default.yaml
```

### Project Requirements

- CLI must run from Git repository root (directory containing `.git/`)
- Pipeline configs must be in `.pipelines/` directory at repo root
- All paths must be relative to repository root
- Only committed code is considered (uncommitted changes ignored)

## Development

### Running Tests
```bash
# Run all tests
./gradlew test

# Run specific test class
./gradlew test --tests PipelineValidationServiceTest

# Generate coverage report
./gradlew test jacocoTestReport

# Build the project and run integration tests
./gradlew installDist
bats tests/integration/verify.bats

# Run all checks (unit tests, integration tests, code quality)
./gradlew check
```

### Code Quality

The project maintains high code quality standards:

- **Checkstyle**: Enforces coding standards
- **SpotBugs**: Static analysis for bug detection
- **JaCoCo**: Test coverage reporting
- **Javadoc**: Comprehensive documentation
- **BATS**: Integration testing for CLI behavior
```bash
# Run code quality checks
./gradlew check

# Generate all reports
./gradlew checkstyleMain checkstyleTest spotbugsMain javadoc
```

### Test Organization
```
src/test/
├── java/edu/northeastern/cs7580/cicd/
│   ├── cli/
│   │   ├── commands/
│   │   │   ├── DryRunCommandTest.java
│   │   │   └── VerifyCommandTest.java
│   │   └── core/
│   │       ├── DefaultPathResolverTest.java
│   │       ├── PathPolicyTest.java
│   │       └── RepoRootDetectorTest.java
│   ├── common/exceptions/
│   │   ├── ValidationErrorCollectorTest.java
│   │   ├── ValidationErrorTest.java
│   │   └── ValidationExceptionTest.java
│   └── pipeline/
│       ├── builder/
│       │   └── ExecutionPlanBuilderTest.java
│       ├── dryrun/
│       │   └── DefaultDryrunFormatterTest.java
│       ├── entities/
│       │   ├── ExecutionPlanTest.java
│       │   ├── JobTest.java
│       │   ├── PipelineMetadataTest.java
│       │   ├── PipelineTest.java
│       │   └── StageExecutionTest.java
│       ├── services/
│       │   ├── PipelineDryRunServiceTest.java
│       │   ├── PipelineValidationServiceTest.java
│       │   └── PositionAwareYamlParserTest.java
│       └── validators/
│           ├── JobValidatorTest.java
│           ├── NeedValidatorTest.java
│           ├── StageValidatorTest.java
│           └── YamlValidatorTest.java
└── resources/
    └── test-fixtures/
        ├── valids/
        │   ├── valid-basic.yaml
        │   ├── valid-custom-stages.yaml
        │   ├── valid-with-needs.yaml
        │   └── [various valid scenarios]
        └── invalid-*/
            └── [various error scenarios]

tests/integration/
├── dryrun.bats                    # BATS integration tests for dryrun
└── verify.bats                    # BATS integration tests for verify
```

**Test Coverage**: 
- **Unit Tests**: All passing with comprehensive coverage
- **Integration Tests**: BATS scenarios for verify and dryrun commands

### Adding New Features

1. **Add Validator:**
   - Create validator in `pipeline/validators/`
   - Implement error collection pattern
   - Integrate with `PipelineValidationService`
   - Write comprehensive unit tests
   - Update BATS tests if CLI behavior changes

2. **Add CLI Command:**
   - Create command in `cli/commands/`
   - Extend `Callable<Integer>`
   - Add Picocli annotations
   - Register in main CLI class
   - Add BATS integration tests

3. **Add Service:**
   - Create service in appropriate package
   - Use dependency injection
   - Follow validation patterns
   - Add integration tests

## Technology Stack

### Core Dependencies

- **SnakeYAML** `2.0`: YAML parsing with position tracking
- **Picocli** `4.7.5`: Command-line interface framework
- **Lombok** `1.18.30`: Reduce boilerplate code
- **SLF4J + Logback**: Logging infrastructure

### Testing

- **JUnit 5** `5.10.1`: Testing framework
- **AssertJ** `3.24.2`: Fluent assertions
- **Mockito** `5.8.0`: Mocking framework
- **BATS** `1.10+`: Bash Automated Testing System for integration tests

### Planned Dependencies

- **JGit**: Git operations
- **PostgreSQL**: Pipeline execution history

## Sprint Progress

### Sprint 1 - Validation Foundation ✅

**Completed:**
- ✅ Initial design plan for the project
- ✅ Tech stacks to be used for the project
- ✅ YAML parser with position tracking
- ✅ Four-stage validation pipeline
- ✅ Comprehensive error collection system
- ✅ IDE-friendly error formatting
- ✅ CLI framework and `verify` command
- ✅ Repository structure enforcement
- ✅ Complete test suite with comprehensive coverage

**Key Achievements:**
- Multi-error reporting in single validation pass
- Precise file:line:column error locations
- Circular dependency detection with full cycle paths
- Type safety validation for YAML fields

### Sprint 2 - Dry Run Implementation ✅

**Completed:**
- ✅ `dryrun` command implementation
- ✅ Execution plan builder with dependency resolution
- ✅ Topological sorting for job ordering within stages
- ✅ YAML-based execution plan formatter
- ✅ Integration with validation system
- ✅ Comprehensive unit and integration tests

**Key Achievements:**
- Jobs ordered by dependencies within each stage
- Clean YAML output format showing execution plan
- Reuses validation infrastructure for consistency
- Stage-by-stage execution preview

## Configuration Examples

### Simple Build Pipeline
```yaml
pipeline:
  name: simple-build
  description: Basic build and test

jobs:
  build:
    - stage: build
    - image: gradle:jdk21
    - script: gradle build

  test:
    - stage: test
    - image: gradle:jdk21
    - script: gradle test
```

### Complex Multi-Stage Pipeline
```yaml
pipeline:
  name: full-pipeline
  description: Complete CI/CD workflow

stages:
  - lint
  - build
  - test
  - security
  - deploy

jobs:
  code-style:
    - stage: lint
    - image: gradle:jdk21
    - script: gradle checkstyleMain

  compile:
    - stage: build
    - image: gradle:jdk21
    - script: gradle compileJava

  unit-tests:
    - stage: test
    - image: gradle:jdk21
    - needs: [compile]
    - script: gradle test

  integration-tests:
    - stage: test
    - image: gradle:jdk21
    - needs: [unit-tests]
    - script: gradle integrationTest

  security-scan:
    - stage: security
    - image: aquasec/trivy:latest
    - script: trivy image gradle:jdk21

  deploy-staging:
    - stage: deploy
    - image: alpine:latest
    - script: ./deploy.sh staging
```

## Troubleshooting

### Common Issues

**Error: "must be run from the root of a Git repository"**
- Ensure you're in a directory containing `.git/`
- Run `git init` if starting a new repository

**Error: "path must be under .pipelines/ directory"**
- All pipeline configs must be in `.pipelines/` at repo root
- Create directory: `mkdir -p .pipelines`

**Error: "Cycle detected in 'needs' requirements"**
- Check job dependencies within each stage
- Dependencies can only reference jobs in the same stage
- Remove circular references

**Validation errors with line/column numbers:**
- Error messages point to exact location in YAML
- Format: `file:line:column: ERROR, message`
- Many IDEs support clicking these to jump to location

## Contributing

### Development Workflow

1. Create feature branch from `main`
2. Implement feature with tests
3. Ensure all tests pass: `./gradlew test`
4. Run code quality checks: `./gradlew check`
5. Update documentation as needed
6. Submit pull request

### Code Style

- Follow existing code patterns
- Write comprehensive Javadoc
- Use Lombok to reduce boilerplate
- Maintain test coverage
- Follow checkstyle rules

### Testing Requirements

- Unit tests for all new validators and services
- Integration tests for command flows
- Test fixtures for validation scenarios
- Minimum 70% code coverage

## Team

- Blake Yang
- Jiachen Xu
- Lelin Zheng

## Resources & References

- [SnakeYAML Documentation](https://bitbucket.org/snakeyaml/snakeyaml/wiki/Home)
- [Picocli Documentation](https://picocli.info/)
- [YAML 1.2 Specification](https://yaml.org/spec/1.2.2/)
- [Docker Documentation](https://docs.docker.com/)
- [JGit Documentation](https://www.eclipse.org/jgit/)
- [BATS Documentation](https://bats-core.readthedocs.io/)

## License

This project was created as coursework for CS7580 DevOps at Northeastern University.

**Academic Use Only** - Not licensed for redistribution or commercial use.

For questions about usage, please contact the authors.

## Acknowledgments

Built as part of CS7580 DevOps course at Northeastern University.

---

**Current Status**: Sprint 2 Complete - Validation and dry run functionality implemented  
**Next Milestone**: Sprint 3 - Implement pipeline execution and refactor current monolithic design into microservices