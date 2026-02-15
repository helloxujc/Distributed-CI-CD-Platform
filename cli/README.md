# CLI Module

The CLI (Command-Line Interface) is the primary user interface for interacting with the CI/CD pipeline system. It provides commands for validating pipeline configurations, previewing execution plans, and triggering remote pipeline executions through the API Gateway.

## Overview

The CLI operates in two modes:

**Local Operations** - Commands that work directly with the pipeline library without network communication:
- `verify` - Validates pipeline YAML configurations
- `dryrun` - Generates execution plan previews

**Remote Operations** - Commands that communicate with the API Gateway via HTTP:
- `run` - Executes pipelines remotely
- `status` - Checks execution status (planned)
- `report` - Retrieves execution reports (planned)

### Purpose

- **Developer-Friendly Interface**: Intuitive command structure with comprehensive help
- **Fast Feedback**: Local validation catches errors before remote execution
- **Git Integration**: Enforces branch/commit matching to prevent execution confusion
- **Repository-Aware**: All operations are scoped to Git repository boundaries
- **Standardized Exit Codes**: Machine-readable success/failure indicators

## Architecture

### Component Structure

```
src/main/java/edu/northeastern/cs7580/cicd/cli/
├── CicdCli.java                        # Main entry point
├── commands/
│   ├── VerifyCommand.java              # Pipeline validation
│   ├── DryrunCommand.java              # Execution preview
│   ├── RunCommand.java                 # Remote execution
│   └── ReportCommand.java              # Execution reports (planned)
├── cores/
│   ├── RepoRootDetector.java           # Git repository detection
│   ├── PathPolicy.java                 # Path validation rules
│   ├── DefaultPathResolver.java        # Default path resolution
│   ├── GitStateValidator.java          # Git state validation interface
│   ├── DefaultGitStateValidator.java   # Git branch/commit validation
│   ├── GitStateException.java          # Git state validation errors
│   ├── OptionValidator.java            # CLI option validation
│   └── ExitCodes.java                  # Standard exit codes
├── formatters/
│   ├── DryrunFormatter.java            # Execution plan formatter interface
│   └── DefaultDryrunFormatter.java     # YAML-style formatter
├── clients/
│   ├── PipelineExecutionClient.java    # Execution client interface
│   ├── ApiGatewayClient.java           # HTTP client for API Gateway
│   └── dtos/
│       ├── RunRequestDto.java          # Execution request model
│       └── RunResponseDto.java         # Execution response model
└── configs/
    └── CliConfig.java                  # Configuration management
```

### Command Flow

**Local Commands** (`verify`, `dryrun`):
1. Detect Git repository root
2. Validate and resolve input path
3. Delegate to pipeline library for validation/planning
4. Format and display results

**Remote Commands** (`run`):
1. Detect Git repository root
2. Validate Git state (branch/commit matching)
3. Read pipeline configuration
4. Send HTTP request to API Gateway
5. Display execution response

## Commands

### verify

Validates pipeline YAML configuration files.

**Usage**:
```bash
# Validate default pipeline
cicd verify

# Validate specific file
cicd verify .pipelines/release.yaml

# Validate all pipelines in directory
cicd verify .pipelines/
```

**Validation Rules**:
- Must run from Git repository root
- Configuration must be under `.pipelines/` directory
- Validates YAML structure, stages, jobs, and dependencies
- Detects circular dependencies with complete cycle reporting
- Reports all errors at once with line/column precision

**Exit Codes**:
- `0` - Configuration is valid
- `1` - Configuration validation error
- `3` - Git repository error
- `10` - Invalid CLI arguments

### dryrun

Generates and displays execution plan preview without running the pipeline.

**Usage**:
```bash
# Preview execution order
cicd dryrun .pipelines/default.yaml
```

**Output Format**:
- YAML-style display of stages and jobs
- Jobs ordered by dependencies within each stage
- Shows image, script commands, and needs for each job
- Output is for display only (not a valid pipeline config)

**Exit Codes**:
- `0` - Validation and preview successful
- `1` - Configuration validation error
- `3` - Git repository error
- `10` - Invalid CLI arguments

### run

Executes a pipeline remotely through the API Gateway.

**Usage**:
```bash
# Execute by pipeline name
cicd run --name default

# Execute by file path
cicd run --file .pipelines/release.yaml

# Execute on specific branch
cicd run --name default --branch feature-x

# Execute specific commit on branch
cicd run --name default --branch main --commit abc123
```

**Options**:
- `--name` - Pipeline name from `.pipelines/` directory (mutually exclusive with `--file`)
- `--file` - Path to pipeline YAML file (mutually exclusive with `--name`)
- `--branch` - Git branch name (default: `main`)
- `--commit` - Git commit hash or `latest` (default: `latest`)

**Git State Validation**:
- Requested branch must match current branch (detached HEAD rejected)
- Requested commit must match current HEAD (when not `latest`)
- Prevents execution confusion by ensuring CLI context matches request

**Exit Codes**:
- `0` - Pipeline execution started successfully
- `2` - Runtime execution error
- `3` - Git repository error (branch/commit mismatch)
- `10` - Invalid CLI arguments

### report

*(Planned)* Retrieves execution reports and history.

**Planned Usage**:
```bash
# List all runs for a pipeline
cicd report --pipeline default

# Get details for specific run
cicd report --pipeline default --run 42

# Get stage details
cicd report --pipeline default --run 42 --stage build

# Get job details
cicd report --pipeline default --run 42 --stage build --job compile
```

## Configuration

### API Gateway URL

The CLI communicates with the API Gateway for remote operations. The base URL can be configured via:

**Resolution Order**:
1. System property: `-Dcicd.gateway.baseUrl=http://gateway:8080`
2. Environment variable: `CICD_GATEWAY_BASE_URL=http://gateway:8080`
3. Default: `http://localhost:8080`

**Examples**:

```bash
# Using environment variable
export CICD_GATEWAY_BASE_URL=http://api-gateway:8080
cicd run --name default

# Using system property
java -Dcicd.gateway.baseUrl=http://api-gateway:8080 -jar cli.jar run --name default
```

### Default Paths

**Pipeline Configuration Default**: `.pipelines/pipeline.yaml`

When no path is provided to `verify`, this default path is used relative to the repository root.

## Exit Codes

The CLI uses standardized exit codes for consistent error handling:

### Success
- **0 (OK)** - Command completed successfully

### Operational Errors (1-5)
- **1 (CONFIG_VALIDATION_ERROR)** - Invalid pipeline configuration, YAML errors, circular dependencies
- **2 (RUNTIME_EXECUTION_ERROR)** - Pipeline execution failed, network errors
- **3 (GIT_REPOSITORY_ERROR)** - Not in Git repository, branch/commit mismatch
- **4 (DOCKER_ERROR)** - Container operations failed (future)
- **5 (DATABASE_ERROR)** - Report storage/retrieval failed (future)

### User Input Errors (10+)
- **10 (INVALID_CLI_ARGUMENTS)** - Missing required options, invalid paths, malformed arguments

**Usage in Scripts**:
```bash
#!/bin/bash
cicd verify .pipelines/default.yaml
if [ $? -eq 0 ]; then
  echo "Validation passed"
  cicd run --name default
else
  echo "Validation failed"
  exit 1
fi
```

## Path Policy

The CLI enforces strict path validation rules:

### Rules
1. **Relative Paths Only** - Absolute paths are rejected
2. **No Path Traversal** - Paths with `..` that escape repository root are rejected
3. **Under .pipelines/** - All configurations must be in `.pipelines/` directory
4. **Must Exist** - Path must reference an existing file or directory

### Examples

**Valid Paths**:
```bash
cicd verify .pipelines/default.yaml
cicd verify .pipelines/prod/release.yaml
cicd verify .pipelines/
```

**Invalid Paths**:
```bash
cicd verify /home/user/pipeline.yaml           # Absolute path
cicd verify .pipelines/../../config.yaml       # Path traversal
cicd verify config/pipeline.yaml               # Not under .pipelines/
cicd verify .pipelines/nonexistent.yaml        # File not found
```

## Git Repository Requirements

All CLI commands must be executed from within a Git repository:

### Repository Detection
- CLI searches upward from current directory for `.git/` folder
- Operations are scoped to the repository containing `.git/`
- All paths are resolved relative to repository root

### Git State Validation (for `run` command)

The `run` command validates that the current Git state matches execution parameters:

**Branch Validation**:
- If `--branch` is specified, current branch must match
- Detached HEAD is rejected when branch is required
- Provides clear error messages for mismatches

**Commit Validation**:
- If `--commit` is specified (and not `latest`), HEAD must match
- Accepts full SHA-1 hash or prefix
- Keyword `latest` skips commit validation

**Error Examples**:
```
Branch mismatch: requested 'feature-x' but current branch is 'main'.
Commit mismatch: requested 'abc123' but current HEAD is 'def456'.
Detached HEAD at abc123; expected branch 'main'.
```

## Running the CLI

### Prerequisites

- **Java**: 21 or higher
- **Git**: Repository must be initialized
- **API Gateway**: Required for remote operations (default: http://localhost:8080)

### Building

```bash
# Build the CLI
./gradlew :cli:build

# Create distribution
./gradlew :cli:assembleDist

# Install locally
./gradlew :cli:installDist
```

### Execution

```bash
# Run from build
./gradlew :cli:run --args='verify .pipelines/default.yaml'

# Run from installed distribution
./cli/build/install/cli/bin/cicd verify .pipelines/default.yaml

# Show help
cicd --help
cicd verify --help
```

### Common Workflows

**Local Validation Before Commit**:
```bash
# Validate all pipelines
cicd verify .pipelines/

# Preview execution
cicd dryrun .pipelines/default.yaml

# Commit if valid
git add .pipelines/
git commit -m "Add pipeline configuration"
```

**Remote Execution**:
```bash
# Execute on current branch
cicd run --name default

# Execute on specific branch
git checkout feature-x
cicd run --name default --branch feature-x

# Execute specific commit
git checkout main
cicd run --name default --branch main --commit abc123
```

## Testing

### Unit Tests

```bash
# Run all CLI tests
./gradlew :cli:test

# Run specific test class
./gradlew :cli:test --tests VerifyCommandTest

# Generate coverage report
./gradlew :cli:test :cli:jacocoTestReport
```

### Integration Tests

```bash
# Build and install CLI
./gradlew :cli:installDist

# Run BATS integration tests
bats tests/integration/verify.bats
bats tests/integration/dryrun.bats
bats tests/integration/run.bats
```

### Manual Testing

```bash
# Test verify command
cd /path/to/git/repo
cicd verify .pipelines/default.yaml

# Test with invalid config
cicd verify .pipelines/broken.yaml

# Test dryrun
cicd dryrun .pipelines/default.yaml

# Test run (requires API Gateway)
cicd run --name default
```

## Technology Stack

### Core Dependencies

- **Picocli** 4.7.5: Command-line interface framework
  - Command parsing and validation
  - Automatic help generation
  - Subcommand architecture
  - Type-safe option handling

- **JGit**: Git repository operations
  - Repository detection and traversal
  - Branch and commit resolution
  - HEAD validation

- **Jackson**: JSON serialization for API Gateway communication
  - Request/response serialization
  - HTTP client integration

- **Java HTTP Client**: Standard library HTTP client for API Gateway requests

### Testing

- **JUnit 5** 5.10.1: Testing framework
- **AssertJ** 3.24.2: Fluent assertions
- **Mockito** 5.8.0: Mocking framework
- **BATS**: Bash Automated Testing System for integration tests

### Integration

**Pipeline Library**: Local validation and execution planning
- `PipelineService` - Validates configurations and creates execution plans
- `PipelineServiceFactory` - Factory for service instances
- Exception handling for validation errors

## Integration with Services

### API Gateway Communication

The CLI communicates with the API Gateway for remote operations:

**Request Flow**:
1. CLI validates local Git state
2. Reads pipeline configuration from `.pipelines/`
3. Constructs JSON request with pipeline config and Git metadata
4. Sends HTTP POST to API Gateway
5. Displays response (execution ID, status, message)

**Request Format**:
```json
{
  "pipelineName": "default",
  "pipelineConfig": "pipeline:\n  name: default\n...",
  "gitMetadata": {
    "repository": "git@github.com:user/repo.git",
    "branch": "main",
    "commitHash": "abc123def456..."
  }
}
```

**Response Format**:
```json
{
  "executionId": "uuid-string",
  "pipelineName": "default",
  "runNumber": 42,
  "status": "QUEUED",
  "message": "Pipeline queued for execution"
}
```

### Pipeline Library Integration

Local commands (`verify`, `dryrun`) use the pipeline library directly:

**Validation Flow**:
1. CLI resolves and validates file path
2. Delegates to `PipelineService.validatePipeline()`
3. Catches `ValidationException` with detailed error messages
4. Formats errors for CLI output with file:line:column

**Execution Plan Flow**:
1. CLI validates pipeline configuration
2. Calls `PipelineService.createExecutionPlan()`
3. Uses `DryrunFormatter` to convert plan to YAML-style output
4. Displays formatted execution preview

## Error Handling

### Validation Errors

Configuration validation errors include precise locations:

```
.pipelines/bad-config.yaml:2:9: ERROR, Wrong type for 'pipeline.name'. Expected String, got integer
.pipelines/bad-config.yaml:15:5: ERROR, Job 'deploy' references non-existent stage 'production'
.pipelines/bad-config.yaml:20:1: ERROR, Cycle detected in 'needs' requirements: job1 -> job2 -> job3 -> job1
```

### Git Errors

Git-related errors are clear and actionable:

```
Error: cicd must be run from within a Git repository
Branch mismatch: requested 'feature-x' but current branch is 'main'
Commit mismatch: requested 'abc123' but current HEAD is 'def456'
```

### Network Errors

Remote operation errors include HTTP details:

```
Execution request failed: HTTP 400 - Invalid pipeline configuration
Execution request failed: HTTP 500 - Internal server error
Connection refused: API Gateway not reachable at http://localhost:8080
```

## Troubleshooting

### Common Issues

**"Error: cicd must be run from within a Git repository"**
- Ensure current directory is within a Git repository
- Check that `.git/` directory exists in repository root
- Run `git init` if starting a new repository

**"absolute paths are not allowed"**
- Use repository-relative paths only
- Example: Use `.pipelines/default.yaml` instead of `/home/user/repo/.pipelines/default.yaml`

**"configuration files must be located under .pipelines/"**
- All pipeline configs must be in `.pipelines/` directory at repo root
- Create directory: `mkdir -p .pipelines`
- Move configuration files to `.pipelines/`

**"Branch mismatch: requested 'X' but current branch is 'Y'"**
- Checkout the correct branch: `git checkout X`
- Or run without `--branch` to use current branch
- Use `git branch` to verify current branch

**"Commit mismatch: requested 'X' but current HEAD is 'Y'"**
- Checkout the correct commit: `git checkout X`
- Or use `--commit latest` to skip validation
- Use `git log --oneline` to find commit hashes

**"Connection refused: API Gateway not reachable"**
- Verify API Gateway is running: `curl http://localhost:8080/api/v1/pipelines/health`
- Check API Gateway URL configuration
- Ensure firewall allows connection to API Gateway port

**"Invalid options: --name and --file are mutually exclusive"**
- Use either `--name` OR `--file`, not both
- `--name` for pipelines in `.pipelines/`
- `--file` for specific pipeline file path

## Development Guidelines

### Adding New Commands

1. Create command class in `commands/` package
2. Implement `Callable<Integer>` interface
3. Add Picocli `@Command` annotation
4. Implement validation and error handling
5. Register command in `CicdCli` subcommands
6. Write unit tests for command logic
7. Add BATS integration tests for CLI behavior
8. Update help documentation

### Adding New Validators

1. Create validator in `cores/` package
2. Implement clear validation rules
3. Throw specific exceptions with helpful messages
4. Write comprehensive unit tests
5. Document validation rules in Javadoc
6. Integrate with command execution flow

### Code Quality Standards

- Follow existing code patterns and structure
- Write comprehensive Javadoc for all public classes/methods
- Maintain test coverage above 70%
- Use Picocli best practices for command definition
- Provide clear, actionable error messages
- Run all checks before committing: `./gradlew check`

## Project Structure

```
cli/
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── edu/northeastern/cs7580/cicd/cli/
│   │   │       ├── CicdCli.java
│   │   │       ├── commands/
│   │   │       ├── cores/
│   │   │       ├── formatters/
│   │   │       ├── clients/
│   │   │       └── configs/
│   │   └── resources/
│   │       └── logback.xml
│   └── test/
│       ├── java/
│       │   └── edu/northeastern/cs7580/cicd/cli/
│       └── resources/
│           └── test-fixtures/
├── tests/
│   └── integration/
│       ├── verify.bats
│       ├── dryrun.bats
│       └── run.bats
└── build.gradle
```