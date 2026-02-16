# Execution Service

The Execution Service is the core orchestration component of the CI/CD pipeline system. It receives validated execution plans from the API Gateway, prepares Git workspaces, and executes pipeline jobs sequentially inside Docker containers with fail-fast behavior.

## Overview

As part of the microservices architecture (Phase 2), the Execution Service decouples pipeline execution logic from the API layer, allowing independent scaling and deployment. The service manages the complete lifecycle of pipeline execution, from workspace preparation through job execution to result reporting.

### Purpose

- **Pipeline Orchestration**: Sequential execution of jobs in topological order
- **Workspace Management**: Git repository cloning and checkout for each execution
- **Container Execution**: Isolated job execution in Docker containers
- **Fail-Fast Behavior**: Immediate pipeline termination on job failure
- **Result Tracking**: Comprehensive execution results with job-level details

## Architecture

### Component Structure

```
src/main/java/edu/northeastern/cs7580/cicd/executionservice/
├── ExecutionServiceApplication.java    # Spring Boot entry point
├── controller/
│   └── ExecutionController.java        # REST API endpoints
├── service/
│   ├── ExecutionService.java           # Pipeline orchestration
│   └── WorkspaceService.java           # Git workspace preparation
├── executor/
│   └── DockerExecutor.java             # Docker container execution
├── model/
│   ├── ExecutionResult.java            # Pipeline execution result
│   ├── JobResult.java                  # Job execution result
│   └── JobStatus.java                  # Job status enumeration
├── dto/
│   ├── PipelineExecutionRequest.java   # Execution request model
│   ├── PipelineExecutionResponse.java  # Execution response model
│   └── GitMetadata.java                # Git repository metadata
├── exception/
│   ├── DockerException.java            # Docker operation errors
│   └── WorkspaceException.java         # Workspace preparation errors
└── config/
    └── DockerClientConfiguration.java  # Docker client setup
```

### Execution Flow

The service implements a comprehensive execution pipeline:

1. **Request Reception**: Receive execution request from API Gateway
2. **Configuration Validation**: Write YAML to temp file and validate
3. **Plan Generation**: Create execution plan with topologically sorted jobs
4. **Workspace Preparation**: Clone Git repository and checkout commit
5. **Sequential Execution**: Execute jobs one-by-one using Docker
6. **Result Collection**: Aggregate job results into execution result
7. **Workspace Cleanup**: Remove temporary workspace directory
8. **Response**: Return execution response to API Gateway

## API Endpoints

### Execute Pipeline

**Endpoint**: `POST /api/v1/execution/execute`

Executes a complete pipeline with workspace preparation and Docker-based job execution.

**Request Body**:
```json
{
  "pipelineName": "default",
  "pipelineConfig": "pipeline:\n  name: default\n  stages:\n    - name: build\n      jobs:\n        - name: compile\n          image: maven:3.8\n          script:\n            - mvn clean install",
  "gitMetadata": {
    "repositoryUrl": "https://github.com/user/repo.git",
    "branch": "main",
    "commitHash": "abc123def456..."
  }
}
```

**Response** (HTTP 201 - Success):
```json
{
  "executionId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "pipelineName": "default",
  "runNumber": 42,
  "status": "SUCCESS",
  "message": "Pipeline completed successfully. All 5 jobs passed."
}
```

**Response** (HTTP 201 - Failed):
```json
{
  "executionId": "f7e8d9c0-b1a2-3456-789a-bcdef0123456",
  "pipelineName": "default",
  "runNumber": 43,
  "status": "FAILED",
  "message": "Pipeline failed at job 'test'"
}
```

**Response** (HTTP 400 - Validation Error):
```json
{
  "executionId": "uuid-string",
  "pipelineName": "default",
  "runNumber": 44,
  "status": "VALIDATION_FAILED",
  "message": "Pipeline validation failed: Circular dependency detected between jobs"
}
```

## Core Services

### ExecutionService

Orchestrates sequential pipeline execution with fail-fast behavior.

**Responsibilities**:
- Flatten jobs from all stages into topological order
- Execute jobs sequentially using DockerExecutor
- Track job status (COMPLETED, FAILED, SKIPPED)
- Mark remaining jobs as SKIPPED on failure
- Aggregate results into ExecutionResult

**Execution Rules**:
- Jobs execute in dependency order (topological sort)
- Each job waits for its dependencies to complete successfully
- First job failure stops all remaining jobs
- Skipped jobs receive SKIPPED status with informative message

### WorkspaceService

Prepares isolated workspace directories for pipeline execution.

**Responsibilities**:
- Create temporary workspace directory
- Clone Git repository from provided URL
- Checkout specified branch and commit
- Clean up workspace after execution

**Workspace Lifecycle**:
1. Create unique temporary directory with prefix `cicd-workspace-`
2. Clone repository from specified URL
3. Checkout requested branch and commit
4. Return workspace path for Docker bind-mount
5. Recursively delete directory after execution

### DockerExecutor

Executes individual jobs inside Docker containers.

**Responsibilities**:
- Pull Docker images if not present locally
- Create and start containers with workspace bind-mount
- Execute job script steps sequentially
- Capture combined stdout/stderr output
- Track execution time and exit codes
- Clean up containers after execution

**Container Configuration**:
- Image: Specified in job configuration
- Working Directory: `/workspace`
- Volume Mount: Host workspace → `/workspace`
- Command: Shell execution of script steps
- Network: Default (future: isolated networks)

**Execution Steps**:
1. Pull image if not cached locally
2. Create container with workspace bind-mount at `/workspace`
3. Start container with long-running tail process
4. Execute each script step via `docker exec`
5. Capture combined stdout/stderr from each step
6. Check exit code after each step
7. Stop execution on first non-zero exit code
8. Stop and remove container (cleanup)

## Data Models

### Domain Models

**ExecutionResult**: Complete pipeline execution outcome
- `jobResults`: All job results in execution order
- `success`: Overall pipeline success flag
- `failedJobName`: Name of first failed job, or null

**JobResult**: Individual job execution outcome
- `jobName`: Job identifier
- `status`: COMPLETED, FAILED, or SKIPPED
- `output`: Combined stdout/stderr logs
- `exitCode`: Process exit code (0 = success)
- `executionTime`: Wall-clock execution duration

**JobStatus**: Job execution state enumeration
- `PENDING`: Queued (future use)
- `RUNNING`: Executing (future use)
- `COMPLETED`: Success (exit code 0)
- `FAILED`: Failure (non-zero exit code)
- `SKIPPED`: Not executed due to dependency failure

### Request/Response Models

**PipelineExecutionRequest**: Inbound execution request
- `pipelineName` (required): Pipeline identifier
- `pipelineConfig` (required): Complete YAML configuration
- `gitMetadata` (required): Repository, branch, commit

**GitMetadata**: Git repository context
- `repositoryUrl` (required): Git clone URL
- `branch` (required): Branch name
- `commitHash` (required): Full commit SHA-1

**PipelineExecutionResponse**: Execution tracking response
- `executionId`: Unique UUID for this execution
- `pipelineName`: Pipeline identifier
- `runNumber`: Sequential run counter
- `status`: SUCCESS, FAILED, or VALIDATION_FAILED
- `message`: Human-readable outcome description

## Configuration

### Application Properties

The Execution Service uses Spring Boot configuration:

**Key Properties**:
- `server.port` - HTTP server port (default: 8081)
- `spring.application.name` - Service name (execution-service)

### Environment Variables

Override configuration via environment:

```bash
# Service port
SERVER_PORT=8081

# Docker host (if not using default)
DOCKER_HOST=unix:///var/run/docker.sock
```

### Configuration Examples

**Local Development**:
```properties
server.port=8081
spring.application.name=execution-service
```

**Production**:
```properties
server.port=8081
spring.application.name=execution-service
logging.level.edu.northeastern=INFO
```

### Docker Requirements

**Prerequisites**:
- Docker daemon running and accessible
- Default: `unix:///var/run/docker.sock`
- Remote: `tcp://docker-host:2375`
- Docker API version: 1.41+

**Permissions**:
- Service user must have Docker socket access
- On Linux: Add user to `docker` group
- On macOS/Windows: Docker Desktop handles permissions

## Error Handling

### Validation Errors

Pipeline configuration validation failures return HTTP 400 with details about what's invalid in the configuration.

**Common Validation Errors**:
- Circular dependencies between jobs
- References to non-existent jobs
- Invalid stage or job names
- Missing required fields

### Workspace Errors

Git operations (clone, checkout) failures throw `WorkspaceException`:

**Common Workspace Errors**:
- Repository not found or unreachable
- Invalid branch or commit
- Authentication failures
- Network timeouts
- Insufficient disk space

### Docker Errors

Container operations failures throw `DockerException`:

**Common Docker Errors**:
- Image not found or pull failed
- Container creation failed
- Insufficient resources (CPU, memory)
- Docker daemon unreachable
- Volume mount failures

### Job Execution Failures

Job failures are captured in JobResult with FAILED status, including:
- Exit code from failed command
- Complete output logs (stdout/stderr)
- Execution time before failure
- Error messages from container

## Running the Service

### Prerequisites

- **Java**: 21 or higher
- **Spring Boot**: 3.x
- **Docker**: Running daemon with accessible socket
- **Git**: Available on system PATH (for JGit operations)

### Local Development

```bash
# Build the service
./gradlew :execution-service:build

# Run locally (default port 8081)
./gradlew :execution-service:bootRun

# Run with custom port
./gradlew :execution-service:bootRun --args='--server.port=8082'

# Run with debug logging
./gradlew :execution-service:bootRun --args='--logging.level.edu.northeastern=DEBUG'
```

The service starts on http://localhost:8081 by default.

### Docker Compose

Start with supporting services:

```bash
# Start Postgres, Redis, RabbitMQ
docker-compose up -d

# Start execution service
./gradlew :execution-service:bootRun
```

## Testing

### Unit Tests

Run unit tests with coverage:

```bash
# Run all tests
./gradlew :execution-service:test

# Generate coverage report
./gradlew :execution-service:jacocoTestReport

# View coverage report
open execution-service/build/reports/jacoco/test/html/index.html
```

### Integration Tests

Test with real Docker daemon:

```bash
# Requires Docker running
./gradlew :execution-service:integrationTest
```

### Manual Testing

Test execution endpoint using curl:

```bash
# Health check
curl http://localhost:8081/actuator/health

# Execute simple pipeline
curl -X POST http://localhost:8081/api/v1/execution/execute \
  -H "Content-Type: application/json" \
  -d '{
    "pipelineName": "test",
    "pipelineConfig": "pipeline:\n  name: test\n  stages:\n    - name: build\n      jobs:\n        - name: hello\n          image: alpine:latest\n          script:\n            - echo \"Hello World\"",
    "gitMetadata": {
      "repositoryUrl": "https://github.com/user/repo.git",
      "branch": "main",
      "commitHash": "abc123def456"
    }
  }'
```

## Technology Stack

### Core Dependencies

- **Spring Boot** 3.x: Application framework
- **Spring Web**: REST API support
- **Spring Validation**: Request validation with Jakarta Bean Validation
- **Docker Java**: Docker API client library
- **JGit**: Git operations (clone, checkout)
- **Lombok**: Reduce boilerplate code
- **SLF4J + Logback**: Logging infrastructure

### Docker Integration

- **docker-java**: Docker API client library
- **Apache HttpClient 5**: Docker HTTP transport
- **Container Lifecycle**: Create, start, exec, stop, remove
- **Image Management**: Pull, inspect

### Testing

- **JUnit 5**: Testing framework
- **Spring Test**: Integration testing support
- **Mockito**: Mocking framework for unit tests
- **Testcontainers** (future): Docker-based integration tests

## Logging

The Execution Service implements comprehensive logging for observability:

**Log Levels**:
- `INFO`: Service startup, execution lifecycle, job completions
- `DEBUG`: Detailed execution flow, Docker operations
- `ERROR`: Failures, exceptions with stack traces

**Key Log Messages**:
- Service initialization with Docker client status
- Incoming execution requests with metadata
- Workspace preparation (clone, checkout)
- Pipeline execution start with job count
- Individual job execution status
- Docker operations (pull, create, exec, cleanup)
- Pipeline completion with final status
- Error conditions with detailed context

**Example Log Output**:
```
INFO  ExecutionServiceApplication - Starting ExecutionServiceApplication
INFO  ExecutionController - Received execution request (ID: abc-123): pipeline=default
INFO  WorkspaceService - Preparing workspace for repo=https://github.com/user/repo.git
INFO  ExecutionService - Starting pipeline execution: 5 jobs
INFO  ExecutionService - Executing job: build
INFO  DockerExecutor - Pulling image: maven:3.8
INFO  ExecutionService - Job 'build' finished with status: COMPLETED
ERROR ExecutionService - Job 'test' failed with exit code 1, skipping 2 remaining jobs
INFO  ExecutionController - Pipeline execution completed (ID: abc-123)
```

## Monitoring

### Health Endpoints

Spring Boot Actuator provides monitoring endpoints:

```bash
# Overall health
curl http://localhost:8081/actuator/health

# Detailed health with components
curl http://localhost:8081/actuator/health/diskSpace
```

### Metrics (Future)

Planned monitoring capabilities:
- Execution rate and latency
- Docker operation metrics
- Workspace preparation times
- Job success/failure rates
- Resource utilization (CPU, memory, disk)
- Container lifecycle metrics

## Security Considerations

### Current Implementation

- Input validation on all request fields
- Git URL validation before cloning
- Docker image name validation
- Workspace isolation (unique temp directories)
- Container cleanup (always removes containers)
- No privileged container access

### Docker Security

- Containers run with default user (non-root where possible)
- No privileged mode enabled
- No host network access
- Bind mounts are scoped to workspace only
- Resource limits enforced (future)

### Future Enhancements

- API authentication/authorization
- Rate limiting per pipeline/user
- Signed Docker images only
- Network isolation between jobs
- Mandatory resource limits (CPU, memory, disk)
- Audit logging for all executions
- Secret management for credentials

## Troubleshooting

### Common Issues

**Docker Daemon Not Running**
- **Symptom**: Connection refused errors
- **Solution**: Start Docker daemon
    - Linux: `sudo systemctl start docker`
    - macOS/Windows: Start Docker Desktop
- **Verification**: `docker ps` should work without errors

**Docker Permission Denied**
- **Symptom**: Permission denied accessing Docker socket
- **Solution**: Add user to docker group
    - `sudo usermod -aG docker $USER`
    - Log out and back in
    - Or run with sudo (not recommended for production)

**Git Clone Failures**
- **Symptom**: Workspace preparation fails with clone errors
- **Solutions**:
    - Verify repository URL is accessible
    - Check SSH keys for git@ URLs
    - Try HTTPS URL instead of SSH
    - Check network/firewall rules
    - Verify authentication credentials

**Image Pull Failures**
- **Symptom**: Image not found errors
- **Solutions**:
    - Verify image exists: `docker pull <image>`
    - Check image name spelling
    - Ensure Docker Hub or registry is accessible
    - Use fully qualified image names
    - Check registry authentication

**Port Already in Use**
- **Symptom**: Web server failed to start
- **Solutions**:
    - Stop other service using port 8081
    - Change port: `--server.port=8082`
    - Find process: `lsof -i :8081` (macOS/Linux)
    - Kill process: `kill <PID>`

**Out of Disk Space**
- **Symptom**: Workspace creation or Docker operations fail
- **Solutions**:
    - Clean up old workspaces in `/tmp`
    - Remove unused Docker images: `docker image prune -a`
    - Remove unused containers: `docker container prune`
    - Remove unused volumes: `docker volume prune`
    - Increase available disk space

**Slow Job Execution**
- **Symptom**: Jobs taking longer than expected
- **Possible Causes**:
    - Large repository clone
    - Slow Docker image pull
    - Resource contention
    - Network latency
- **Solutions**:
    - Cache Docker images locally
    - Use smaller base images
    - Optimize repository structure
    - Check system resource usage

## Development Guidelines

### Adding New Features

1. Update domain models in `model/` package
2. Extend service logic in `service/` package
3. Modify Docker executor if container changes needed
4. Update DTOs for API changes
5. Add comprehensive Javadoc for all public methods
6. Write unit tests (target: 70%+ coverage)
7. Write integration tests for end-to-end flows
8. Update this README with new features

### Code Quality Standards

- Follow Spring Boot best practices and conventions
- Write comprehensive Javadoc for all public APIs
- Maintain test coverage above 70%
- Use Lombok to reduce boilerplate code
- Run quality checks before committing: `./gradlew check`
- Pass Checkstyle and SpotBugs validation
- Follow existing code patterns and structure

### Testing Best Practices

- Mock external dependencies (Docker, Git) in unit tests
- Use Testcontainers for integration tests
- Test all error handling paths
- Verify cleanup logic (workspaces, containers)
- Test with various pipeline configurations
- Validate edge cases (empty jobs, missing dependencies)
- Test concurrent executions

## Future Enhancements

### Parallel Execution

Execute independent jobs concurrently:
- Identify jobs without dependencies
- Execute in parallel thread pool
- Wait for dependencies before starting
- Aggregate results from concurrent execution
- Respect resource limits

### Asynchronous Execution

Return immediately and track status separately:
- Queue execution requests
- Return execution ID immediately
- Provide status polling endpoint
- Store execution state in database
- Send notifications on completion
- Support cancellation

### Persistence

Store execution history and artifacts:
- PostgreSQL for execution records
- Track all executions with metadata
- Query by pipeline, branch, commit, date
- Historical performance metrics
- Execution artifact storage (logs, reports)
- Retention policies

### Advanced Docker Features

- Multi-stage builds support
- Docker Compose services
- Custom networks per execution
- Volume persistence between jobs
- Resource limits (CPU, memory, disk I/O)
- Security scanning of images
- Private registry authentication

### Observability

- Distributed tracing with OpenTelemetry
- Prometheus metrics export
- Grafana dashboards
- Log aggregation (ELK stack)
- Real-time execution monitoring
- Performance profiling

## Integration with Other Services

### API Gateway Integration

The Execution Service receives requests from the API Gateway:
- API Gateway forwards validated requests
- Execution Service processes and executes
- Returns detailed execution results
- API Gateway formats for CLI consumption

---