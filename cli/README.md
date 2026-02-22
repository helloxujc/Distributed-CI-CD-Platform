# CLI Module

The CLI (Command-Line Interface) is the primary user interface for interacting with the CI/CD pipeline system. It provides commands for validating pipeline configurations, previewing execution plans, and triggering remote pipeline executions, and retrieving execution reports through the API Gateway.

## Overview

The CLI operates in two modes:

**Local Operations** - Commands that work directly with the pipeline library without network communication:
- `verify` - Validates pipeline YAML configurations
- `dryrun` - Generates execution plan previews

**Remote Operations** - Commands that communicate with the API Gateway via HTTP:
- `run` - Executes pipelines remotely
- `report` - Retrieves execution reports and history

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
│   └── ReportCommand.java              # Execution reports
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
│   ├── ApiGatewayClient.java           # HTTP client for execution
│   ├── PipelineReportClient.java       # Report client interface
│   ├── ApiGatewayReportClient.java     # HTTP client for reports
│   └── dtos/
│       ├── RunRequestDto.java          # Execution request model
│       └── RunResponseDto.java         # Execution response model
├── exceptions/
│   └── ReportNotFoundException.java  # Unchecked exception for HTTP 404
└── configs/
    └── CliConfig.java                  # Configuration management
```

### Command Flow

**Local Commands** (`verify`, `dryrun`):
1. Detect Git repository root
2. Validate and resolve input path
3. Delegate to pipeline library for validation/planning
4. Format and display results

**Remote Commands** (`run`, `report`):
1. Detect Git repository root
2. Validate Git state — branch/commit matching (`run` only)
3. Send HTTP request to API Gateway
4. Display response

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

**Endpoint**: `POST /api/v1/pipelines/execute`

**Exit Codes**:
- `0` - Pipeline execution started successfully
- `2` - Runtime execution error
- `3` - Git repository error (branch/commit mismatch)
- `10` - Invalid CLI arguments

### report

Retrieves execution reports and history from the API Gateway.

**Usage**:
```bash
# All runs for a pipeline
cicd report --pipeline default

# Specific run with stage summaries
cicd report --pipeline default --run 1

# Specific stage with job summaries
cicd report --pipeline default --run 1 --stage build

# Specific job
cicd report --pipeline default --run 1 --stage build --job compile
```

**Options**:
- `--pipeline` - Pipeline name matching `pipeline.name` in the YAML config file (required)
- `--run` - Run number to report on. Requires `--pipeline`
- `--stage` - Stage name to report on. Requires `--run`
- `--job` - Job name to report on. Requires `--stage`

**Output**: YAML-formatted report printed to stdout. The level of detail depends on which options are provided — from a summary of all runs down to a single job.

**API Gateway Endpoints**:

| CLI Options | Endpoint |
|-------------|----------|
| `--pipeline` | `GET /api/v1/report/pipelines/{name}` |
| `--pipeline --run` | `GET /api/v1/report/pipelines/{name}/runs/{n}` |
| `--pipeline --run --stage` | `GET /api/v1/report/pipelines/{name}/runs/{n}/stages/{s}` |
| `--pipeline --run --stage --job` | `GET /api/v1/report/pipelines/{name}/runs/{n}/stages/{s}/jobs/{j}` |

**Exit Codes**:
- `0` - Report retrieved and printed successfully
- `1` - Pipeline, run, stage, or job not found (HTTP 404)
- `2` - API Gateway unreachable
- `10` - Invalid CLI arguments (e.g. `--stage` without `--run`)



## Configuration

### API Gateway URL

Resolved in the following priority order:
1. System property: `-Dcicd.gateway.baseUrl=http://gateway:8080`
2. Environment variable: `CICD_GATEWAY_BASE_URL=http://gateway:8080`
3. Default: `http://localhost:8080`

## Exit Codes

| Code | Constant | Meaning |
|------|----------|---------|
| 0 | `OK` | Success |
| 1 | `CONFIG_VALIDATION_ERROR` | Invalid config, YAML errors, resource not found |
| 2 | `RUNTIME_EXECUTION_ERROR` | Execution failed, network errors |
| 3 | `GIT_REPOSITORY_ERROR` | Not in Git repo, branch/commit mismatch |
| 4 | `DOCKER_ERROR` | Container operations failed (future) |
| 5 | `DATABASE_ERROR` | Report storage/retrieval failed (future) |
| 10 | `INVALID_CLI_ARGUMENTS` | Missing required options, invalid arguments |

## Path Policy

All pipeline configuration paths must be:
1. **Relative** — absolute paths are rejected
2. **No traversal** — paths with `..` escaping repo root are rejected
3. **Under `.pipelines/`** — all configs must live in the `.pipelines/` directory
4. **Existing** — path must reference an existing file or directory

## Running the CLI

### Building

```bash
./gradlew :cli:build
./gradlew :cli:installDist
```

### Execution

```bash
# From installed distribution
./cli/build/install/cli/bin/cicd verify .pipelines/default.yaml

# Show help
cicd --help
cicd report --help
```

## Testing

### Unit Tests

```bash
./gradlew :cli:test
./gradlew :cli:test :cli:jacocoTestReport
```

### Integration Tests (BATS)

```bash
./gradlew :cli:installDist
bats tests/integration/verify.bats
bats tests/integration/dryrun.bats
bats tests/integration/run.bats
# report.bats — pending backend implementation
```

## Technology Stack

- **Picocli** 4.7.6 — command parsing and validation
- **JGit** — Git repository operations
- **Jackson** — JSON serialization for API Gateway communication
- **SnakeYAML** 2.3 — YAML output formatting for report command
- **Java HTTP Client** — standard library HTTP client
- **JUnit 5** + **Mockito** — unit testing
- **BATS** — integration testing
`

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
│   │   │       ├── exceptions/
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
│       ├── run.bats
│       └── report.bats 
└── build.gradle
```