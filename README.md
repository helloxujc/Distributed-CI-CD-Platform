# CI/CD Pipeline System

A custom CI/CD system designed for local and remote pipeline execution with comprehensive validation, reporting, and Git integration. This project provides developers with a powerful command-line interface to manage, validate, and execute CI/CD pipelines defined in YAML configuration files.

## Project Overview

This system addresses the need for a flexible CI/CD solution that supports both local development workflows and remote execution. The project has evolved from a monolithic architecture to a distributed microservices system enabling scalable pipeline execution.

### Vision & Goals

- **Local-First Development**: Run complete CI/CD pipelines on developer machines without cloud dependencies
- **Git-Native**: All configuration lives in the repository, versioned alongside code
- **Developer-Friendly**: Clear error messages, intuitive CLI, and comprehensive validation
- **Flexible Deployment**: Seamless transition from local to remote execution
- **Microservices Architecture**: Independent, scalable services for execution and orchestration

### Development Phases

**Phase 1**: All system components run locally on the developer's machine ✅  
**Phase 2**: Distributed architecture with remote component execution and local CLI ✅

## Current Features ✅

### Pipeline Validation (`verify` command)

The system provides comprehensive validation of YAML pipeline configurations:

- **Multi-Level Validation**: YAML structure → Stages → Jobs → Dependencies
- **Precise Error Reporting**: IDE-friendly format with `filename:line:column: ERROR, message`
- **Multiple Error Collection**: See all issues at once instead of fix-one-at-a-time
- **Type Safety**: Validates data types to catch configuration mistakes early
- **Dependency Analysis**: Detects circular dependencies with complete cycle reporting
- **Repository Awareness**: Enforces `.pipelines/` directory structure
- **Directory Validation**: Validates all pipelines with duplicate name detection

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

### Pipeline Execution (`run` command)

Execute pipelines remotely through the microservices architecture:

```bash
# Run pipeline by name
cicd run --name default

# Run specific pipeline file
cicd run --file .pipelines/pipeline.yaml

# Run from specific branch
cicd run --name default --branch feature-x

# Run specific commit on branch
cicd run --name default --branch main --commit abc123
```

**Key Capabilities:**
- Execute pipelines using Docker containers via Execution Service
- Support for specific Git branches and commits with validation
- Sequential job execution with fail-fast behavior
- Real-time execution tracking with unique execution IDs
- Git state validation (branch/commit matching)
- Workspace preparation with repository cloning
- Comprehensive error handling and reporting

### Microservices Architecture

The system now operates as a distributed architecture with three main components:

**CLI (Command-Line Interface)**
- Local operations: `verify`, `dryrun` (direct pipeline library usage)
- Remote operations: `run` (HTTP communication with API Gateway)
- Git state validation and repository detection
- Pipeline configuration management

**API Gateway Service**
- Unified entry point for all CLI requests (port 8080)
- Request routing to backend services
- Input validation and error translation
- Reactive, non-blocking HTTP communication with Spring WebFlux

**Execution Service**
- Pipeline orchestration and job execution (port 8081)
- Git workspace preparation (clone, checkout)
- Docker-based container execution
- Sequential job processing with fail-fast behavior
- Comprehensive result tracking and reporting

## Planned Features (Future Sprints) 🚧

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
- Job output logs and exit codes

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

### System Architecture

The system uses a microservices architecture with clear separation of concerns:

**CLI Module** - Local command-line interface
- Path: `cli/`
- Direct pipeline library integration for validation and dry run
- HTTP client for remote execution via API Gateway
- Git state validation and repository management

**Pipeline Library** - Core validation and planning logic
- Path: `pipeline-lib/`
- YAML parsing with position tracking
- Multi-stage validation pipeline
- Execution plan generation with dependency resolution
- Shared by CLI and services

**API Gateway Service** - HTTP routing layer
- Path: `api-gateway/`
- Spring Boot + WebFlux (reactive)
- Request validation and error translation
- Routes to Execution Service

**Execution Service** - Pipeline orchestration
- Path: `execution-service/`
- Spring Boot application
- Git workspace management (JGit)
- Docker container execution
- Sequential job processing with fail-fast

### Project Structure

```
src/main/java/edu/northeastern/cs7580/cicd/
├── cli/
│   ├── CicdCli.java                    # ✅ Implemented
│   ├── commands/
│   │   ├── VerifyCommand.java          # ✅ Implemented
│   │   ├── DryRunCommand.java          # ✅ Implemented
│   │   ├── RunCommand.java             # ✅ Implemented
│   │   └── ReportCommand.java          # 🚧 Planned
│   ├── cores/
│   │   ├── DefaultPathResolver.java    # ✅ Implemented
│   │   ├── ExitCodes.java              # ✅ Implemented
│   │   ├── PathPolicy.java             # ✅ Implemented
│   │   ├── RepoRootDetector.java       # ✅ Implemented
│   │   ├── GitStateValidator.java      # ✅ Implemented
│   │   └── DefaultGitStateValidator.java # ✅ Implemented
│   ├── clients/
│   │   ├── ApiGatewayClient.java       # ✅ Implemented
│   │   └── dtos/                       # ✅ Implemented
│   └── formatters/
│       ├── DryrunFormatter.java        # ✅ Implemented
│       └── DefaultDryrunFormatter.java # ✅ Implemented
│   
├── pipelinelib/
│   ├── api/
│   │   ├── PipelineService.java        # ✅ Implemented
│   │   └── PipelineServiceFactory.java # ✅ Implemented
│   ├── model/
│   │   ├── ExecutionPlan.java          # ✅ Implemented
│   │   ├── Job.java                    # ✅ Implemented
│   │   ├── Pipeline.java               # ✅ Implemented
│   │   ├── PipelineMetadata.java       # ✅ Implemented
│   │   └── StageExecution.java         # ✅ Implemented
│   ├── exceptions/
│   │   └── ValidationException.java    # ✅ Implemented
│   └── internal/
│       ├── services/
│       │   ├── PipelineValidationService.java  # ✅ Implemented
│       │   └── PositionAwareYamlParser.java    # ✅ Implemented
│       ├── validators/
│       │   ├── YamlValidator.java      # ✅ Implemented
│       │   ├── StageValidator.java     # ✅ Implemented
│       │   ├── JobValidator.java       # ✅ Implemented
│       │   └── NeedValidator.java      # ✅ Implemented
│       └── builder/
│           └── ExecutionPlanBuilder.java # ✅ Implemented
│
├── apigateway/
│   ├── ApiGatewayApplication.java      # ✅ Implemented
│   ├── controllers/
│   │   └── PipelineController.java     # ✅ Implemented
│   ├── services/
│   │   └── ExecutionServiceClient.java # ✅ Implemented
│   ├── dtos/                           # ✅ Implemented
│   └── exceptions/
│       └── GlobalExceptionHandler.java # ✅ Implemented
│
└── executionservice/
    ├── ExecutionServiceApplication.java # ✅ Implemented
    ├── controller/
    │   └── ExecutionController.java    # ✅ Implemented
    ├── service/
    │   ├── ExecutionService.java       # ✅ Implemented
    │   └── WorkspaceService.java       # ✅ Implemented
    ├── executor/
    │   └── DockerExecutor.java         # ✅ Implemented
    ├── model/
    │   ├── ExecutionResult.java        # ✅ Implemented
    │   ├── JobResult.java              # ✅ Implemented
    │   └── JobStatus.java              # ✅ Implemented
    ├── dto/                            # ✅ Implemented
    └── exception/                      # ✅ Implemented

reporting/                               # 🚧 Planned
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

### Execution Architecture

The execution system implements sequential job processing with fail-fast behavior:

**Components:**
- `ExecutionService`: Orchestrates pipeline execution with topological job ordering
- `WorkspaceService`: Prepares Git workspaces (clone, checkout) for execution
- `DockerExecutor`: Executes jobs in isolated Docker containers
- `ExecutionResult`: Aggregates job results with success/failure status
- `JobResult`: Tracks individual job execution (status, output, exit code, time)

**Process:**
1. Validate pipeline configuration
2. Create execution plan with dependency-ordered jobs
3. Prepare workspace (clone repository, checkout commit)
4. Execute jobs sequentially in Docker containers
5. Stop on first failure (fail-fast)
6. Mark remaining jobs as SKIPPED
7. Clean up workspace and containers
8. Return aggregated results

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
- `2` (RUNTIME_EXECUTION_ERROR) - Pipeline execution failed
- `3` (GIT_REPOSITORY_ERROR) - Command not run from Git repository root or Git operations failed
- `4` (DOCKER_ERROR) - Container operations failed
- `5` (DATABASE_ERROR) - Storage/retrieval of execution history failed (future feature)

**User Input Errors (10+):**
- `10` (INVALID_CLI_ARGUMENTS) - Missing arguments, invalid path format, or malformed options

## Getting Started

### Prerequisites

- **Java**: 21 or higher
- **Gradle**: 8.x
- **Git**: Repository must be initialized
- **Docker**: Required for pipeline execution (daemon must be running)

### Installation
```bash
# Clone the repository
git clone <repository-url>
cd <project-directory>

# Build the entire project
./gradlew build

# Run tests
./gradlew test

# Create distributions
./gradlew assembleDist
```

### Starting Services

**For Remote Execution:**

```bash
# Terminal 1 - Start Execution Service
./gradlew :execution-service:bootRun
# Runs on http://localhost:8081

# Terminal 2 - Start API Gateway
./gradlew :api-gateway:bootRun
# Runs on http://localhost:8080

# Terminal 3 - Use CLI
./gradlew :cli:installDist
./cli/build/install/cli/bin/cicd run --name default
```

**For Local Operations Only:**
```bash
# Build CLI
./gradlew :cli:installDist

# Use verify and dryrun (no services needed)
./cli/build/install/cli/bin/cicd verify .pipelines/
./cli/build/install/cli/bin/cicd dryrun .pipelines/default.yaml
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

5. **Execute remotely (requires services running):**
```bash
cicd run --name default
```

### Project Requirements

- CLI must run from Git repository root (directory containing `.git/`)
- Pipeline configs must be in `.pipelines/` directory at repo root
- All paths must be relative to repository root
- For `run` command: current branch/commit must match execution parameters
- Docker daemon must be running for pipeline execution

## Development

### Running Tests
```bash
# Run all tests
./gradlew test

# Run tests for specific module
./gradlew :cli:test
./gradlew :pipeline-lib:test
./gradlew :api-gateway:test
./gradlew :execution-service:test

# Generate coverage report
./gradlew test jacocoTestReport

# Build and run integration tests
./gradlew installDist
bats tests/integration/verify.bats
bats tests/integration/dryrun.bats
bats tests/integration/run.bats

# Run all checks (unit tests, integration tests, code quality)
./gradlew check
```

### Code Quality

The project maintains high code quality standards:

- **Checkstyle**: Enforces coding standards
- **SpotBugs**: Static analysis for bug detection
- **JaCoCo**: Test coverage reporting (>70% target)
- **Javadoc**: Comprehensive documentation
- **BATS**: Integration testing for CLI behavior
```bash
# Run code quality checks
./gradlew check

# Generate all reports
./gradlew checkstyleMain checkstyleTest spotbugsMain javadoc
```

### Adding New Features

1. **Add Validator:**
   - Create validator in `pipeline-lib/internal/validators/`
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
   - Use Spring Boot dependency injection
   - Follow validation patterns
   - Add integration tests

4. **Add Microservice:**
   - Create Spring Boot application
   - Define REST API with controllers
   - Implement service layer logic
   - Configure in application.properties
   - Add comprehensive tests
   - Update docker-compose if needed

## Technology Stack

### Core Dependencies

- **SnakeYAML**: YAML parsing with position tracking
- **Picocli**: Command-line interface framework
- **Lombok**: Reduce boilerplate code
- **SLF4J + Logback**: Logging infrastructure

### Microservices Stack

- **Spring Boot**: Application framework for services
- **Spring WebFlux**: Reactive web framework (API Gateway)
- **Spring Web**: REST API support (Execution Service)
- **Jackson**: JSON serialization for HTTP communication
- **Docker Java**: Docker API client library
- **JGit**: Git repository operations

### Testing

- **JUnit 5**: Testing framework
- **AssertJ**: Fluent assertions
- **Mockito**: Mocking framework
- **BATS**: Bash Automated Testing System for integration tests
- **Spring Test**: Spring Boot test support

### Planned Dependencies

- **PostgreSQL**: Pipeline execution history (Report Service)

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

### Sprint 3 - Microservices Architecture ✅

**Completed:**
- ✅ `run` command in CLI with Git state validation
- ✅ API Gateway service with Spring WebFlux
- ✅ Execution Service with Docker integration
- ✅ Git workspace management (clone, checkout)
- ✅ Sequential job execution with fail-fast behavior
- ✅ HTTP communication between services
- ✅ Comprehensive error handling and logging
- ✅ Service health endpoints

**Key Achievements:**
- Transitioned from monolithic to microservices architecture
- Remote pipeline execution via HTTP API
- Docker-based job isolation and execution
- Branch/commit validation for execution safety
- Real-time execution tracking with unique IDs
- Workspace preparation with automatic cleanup

### Sprint 4 - Reporting & Persistence 🚧

**Planned:**
- 🚧 Report Service implementation
- 🚧 PostgreSQL database integration
- 🚧 Execution history storage
- 🚧 `report` command in CLI
- 🚧 Query execution history by pipeline/run/stage/job
- 🚧 Performance metrics and analytics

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

**Error: "Branch mismatch: requested 'X' but current branch is 'Y'"**
- Checkout the correct branch: `git checkout X`
- Or run without `--branch` to use current branch

**Error: "Connection refused: API Gateway not reachable"**
- Ensure API Gateway is running: `./gradlew :api-gateway:bootRun`
- Check API Gateway URL (default: http://localhost:8080)
- Verify no firewall blocking port 8080

**Error: "Execution Service unavailable"**
- Start Execution Service: `./gradlew :execution-service:bootRun`
- Verify Docker daemon is running: `docker ps`
- Check service logs for error details

**Error: "Docker daemon not running"**
- Start Docker Desktop (macOS/Windows) or daemon (Linux)
- Verify with `docker ps` command
- Check Docker socket permissions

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
- Maintain test coverage above 70%
- Follow checkstyle rules

### Testing Requirements

- Unit tests for all new validators and services
- Integration tests for command flows
- Test fixtures for validation scenarios
- Minimum 70% code coverage
- BATS tests for CLI behavior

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
- [Spring Boot Documentation](https://spring.io/projects/spring-boot)
- [Docker Java Library](https://github.com/docker-java/docker-java)

## License

This project was created as coursework for CS7580 DevOps at Northeastern University.

**Academic Use Only** - Not licensed for redistribution or commercial use.

For questions about usage, please contact the authors.

## Acknowledgments

Built as part of CS7580 DevOps course at Northeastern University.

---

**Current Status**: Sprint 3 Complete - Microservices architecture with remote pipeline execution  
**Next Milestone**: Sprint 4 - Implement reporting service with execution history persistence