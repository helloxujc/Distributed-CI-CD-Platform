# API Gateway Service

The API Gateway is the unified entry point for all CLI requests in the CI/CD pipeline system. It serves as a routing layer that forwards requests to appropriate backend microservices while providing request validation, error handling, and consistent logging.

## Overview

As part of the microservices architecture (Phase 2), the API Gateway decouples the CLI from backend services, allowing independent scaling and deployment of execution and reporting capabilities. The gateway handles HTTP communication using Spring WebFlux for reactive, non-blocking I/O operations.

### Purpose

- **Unified API**: Single entry point for all CLI operations
- **Service Routing**: Intelligent forwarding to Execution and Report services
- **Request Validation**: Input validation before forwarding to backend services
- **Error Translation**: Consistent error formatting across all operations
- **Non-blocking I/O**: Efficient resource utilization for concurrent pipeline executions

## Architecture

### Component Structure

```
src/main/java/edu/northeastern/cs7580/cicd/apigateway/
├── ApiGatewayApplication.java          # Spring Boot entry point
├── controllers/
│   └── PipelineController.java         # REST API endpoints
├── services/
│   └── ExecutionServiceClient.java     # Backend service communication
├── dtos/
│   ├── PipelineExecutionRequest.java   # Execution request model
│   ├── PipelineExecutionResponse.java  # Execution response model
│   └── GitMetadata.java                # Git repository metadata
└── exceptions/
    └── GlobalExceptionHandler.java     # Centralized error handling
```

### Service Communication

The API Gateway communicates with backend services via HTTP:

- **Execution Service** (`/api/v1/executions`) - Handles pipeline execution requests
- **Report Service** (planned) - Handles execution report queries

Communication is implemented using Spring WebClient for reactive, non-blocking operations with configurable timeouts and error handling.

## API Endpoints

### Execute Pipeline

**Endpoint**: `POST /api/v1/pipelines/execute`

Initiates a pipeline execution by forwarding the request to the Execution Service.

**Request Body**:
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

**Response** (HTTP 201):
```json
{
  "executionId": "uuid-string",
  "pipelineName": "default",
  "runNumber": 42,
  "status": "QUEUED",
  "message": "Pipeline queued for execution"
}
```

**Response** (HTTP 500 on error):
```json
{
  "executionId": null,
  "pipelineName": null,
  "runNumber": null,
  "status": "FAILED",
  "message": "Failed to execute pipeline: error details"
}
```

### Health Check

**Endpoint**: `GET /api/v1/pipelines/health`

Returns API Gateway health status.

**Response** (HTTP 200):
```
API Gateway is healthy
```

## Configuration

### Application Properties

The API Gateway uses Spring Boot's configuration system with support for environment variables:

**Key Properties**:
- `server.port` - HTTP server port (default: 8080)
- `services.execution.url` - Execution Service base URL (default: http://localhost:8081)
- `services.report.url` - Report Service base URL (planned)

### Environment Variables

For flexible deployments, configuration can be overridden via environment variables:

```bash
# API Gateway port
SERVER_PORT=8080

# Backend service URLs
EXECUTION_SERVICE_URL=http://execution-service:8081
REPORT_SERVICE_URL=http://report-service:8082
```

### Configuration Examples

**Local Development**:
```properties
server.port=8080
services.execution.url=http://localhost:8081
```

## Data Models

### Request Models

**PipelineExecutionRequest**: Contains pipeline configuration and Git context
- `pipelineName` (required): Pipeline identifier from `.pipelines/` directory
- `pipelineConfig` (required): Complete YAML configuration
- `gitMetadata` (required): Repository, branch, and commit information

**GitMetadata**: Git repository context
- `repository` (required): Git repository URL
- `branch` (required): Git branch name
- `commitHash` (required): Full Git commit SHA-1 hash

### Response Models

**PipelineExecutionResponse**: Execution tracking information
- `executionId`: Unique identifier for tracking execution
- `pipelineName`: Name of executed pipeline
- `runNumber`: Sequential run number for this pipeline
- `status`: Execution status (QUEUED, RUNNING, SUCCESS, FAILED)
- `message`: Human-readable status message or error details

## Error Handling

The API Gateway implements comprehensive error handling with consistent error formatting:

### Backend Service Errors

When backend services return error responses, the gateway propagates the status code and formats the error for CLI consumption:

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Backend service error: Invalid pipeline configuration"
}
```

### Internal Errors

Unexpected errors are caught and returned with HTTP 500 status:

```json
{
  "status": 500,
  "error": "Internal Server Error",
  "message": "Unexpected error details"
}
```

### Validation Errors

Request validation errors are caught by Spring's validation framework and returned with appropriate status codes and messages.

## Running the Service

### Prerequisites

- **Java**: 21 or higher
- **Spring Boot**: 3.x
- **Backend Services**: Execution Service must be running

### Local Development

```bash
# Build the service
./gradlew :api-gateway:build

# Run locally (default port 8080)
./gradlew :api-gateway:bootRun

# Run with custom port
./gradlew :api-gateway:bootRun --args='--server.port=9090'

# Run with custom backend URL
./gradlew :api-gateway:bootRun --args='--services.execution.url=http://localhost:8081'
```

The service starts on http://localhost:8080 by default.

## Testing

### Unit Tests

Run unit tests with coverage:

```bash
# Run all tests
./gradlew :api-gateway:test

# Generate coverage report
./gradlew :api-gateway:jacocoTestReport

# Run with verbose output
./gradlew :api-gateway:test --info
```

### Integration Tests

Test the full request flow with backend services:

```bash
# Start backend services first (Execution Service on port 8081)
# Then run integration tests
./gradlew :api-gateway:integrationTest
```

### Manual Testing

Test endpoints using curl:

```bash
# Health check
curl http://localhost:8080/api/v1/pipelines/health

# Execute pipeline
curl -X POST http://localhost:8080/api/v1/pipelines/execute \
  -H "Content-Type: application/json" \
  -d '{
    "pipelineName": "default",
    "pipelineConfig": "pipeline:\n  name: default\n...",
    "gitMetadata": {
      "repository": "git@github.com:user/repo.git",
      "branch": "main",
      "commitHash": "abc123"
    }
  }'
```

## Technology Stack

### Core Dependencies

- **Spring Boot** 3.x: Application framework
- **Spring WebFlux**: Reactive web framework for non-blocking I/O
- **Spring Validation**: Request validation with Jakarta Bean Validation
- **Lombok**: Reduce boilerplate code
- **SLF4J + Logback**: Logging infrastructure

### Testing

- **JUnit 5**: Testing framework
- **Spring Test**: Integration testing support
- **MockWebServer**: Backend service mocking

## Logging

The API Gateway implements structured logging for observability:

**Log Levels**:
- `INFO`: Service startup, successful operations, execution tracking
- `DEBUG`: Request/response details, routing decisions
- `ERROR`: Backend service errors, unexpected exceptions

**Key Log Messages**:
- Gateway initialization with service URLs
- Incoming execution requests
- Backend service communication
- Error conditions with stack traces

**Example Log Output**:
```
INFO  ApiGatewayApplication - Starting ApiGatewayApplication
INFO  ExecutionServiceClient - Execution Service client initialized with URL: http://localhost:8081
INFO  PipelineController - Received pipeline execution request for: default
INFO  PipelineController - Pipeline execution initiated: default (ID: abc-123-def)
ERROR GlobalExceptionHandler - Backend service error: 400 - Invalid pipeline configuration
```

## Monitoring

### Health Checks

The `/api/v1/pipelines/health` endpoint can be used by:
- Load balancers for availability checks
- Monitoring systems for uptime tracking
- Service orchestration platforms for health monitoring

### Metrics (Planned)

Future releases will include:
- Request rate and latency metrics
- Backend service response times
- Error rate tracking
- Circuit breaker status

## Security Considerations

### Current Implementation

- Input validation on all request fields
- Backend service URL validation
- Request timeout enforcement (30 seconds)
- Structured error messages without sensitive details

### Future Enhancements

- API authentication/authorization
- Rate limiting
- Request signing for backend communication
- TLS/SSL for service-to-service communication

## Integration with CLI

The CLI communicates with the API Gateway via HTTP:

```bash
# CLI sends execution request
cicd run --name default --branch main

# CLI receives execution ID
# Execution ID: abc-123-def
# Status: QUEUED
# Run Number: 42
```

The CLI is responsible for:
- Reading pipeline configurations from `.pipelines/` directory
- Resolving Git metadata (repository, branch, commit)
- Formatting requests according to API Gateway expectations
- Parsing responses and displaying results to users

## Troubleshooting

### Common Issues

**Connection Refused to Backend Service**
- Verify Execution Service is running on configured port (default: 8081)
- Check `services.execution.url` configuration in application properties
- Ensure network connectivity between services
- Check firewall rules if running on different machines

**Request Timeout**
- Default timeout is 30 seconds
- Check backend service logs for slow operations
- Consider increasing timeout for complex pipelines
- Verify backend service is responding to requests

**Validation Errors**
- Ensure all required fields are provided in request
- Verify Git metadata format (full commit hash required)
- Check pipeline configuration is valid YAML
- Review error messages for specific field issues

**Port Already in Use**
- Another service is using port 8080
- Stop the conflicting service or change API Gateway port
- Use `--server.port=<port>` to specify alternative port

**Backend Service Not Found**
- Verify Execution Service URL is correct
- Check that backend service is running and accessible
- Test backend service health endpoint directly

## Development Guidelines

### Adding New Endpoints

1. Define request/response DTOs in `dtos/` package
2. Add validation annotations to DTOs
3. Create controller method in `PipelineController`
4. Implement error handling in method
5. Write unit tests for controller
6. Write integration tests with mock backend
7. Update API documentation

### Service Client Integration

1. Create client class in `services/` package
2. Configure service URL via application properties
3. Implement WebClient operations with proper error handling
4. Add timeout handling (default 30 seconds)
5. Write unit tests with MockWebServer
6. Write integration tests with real backend

### Code Quality Standards

- Follow Spring Boot best practices
- Write comprehensive Javadoc for all public methods
- Maintain test coverage above 70%
- Use Lombok to reduce boilerplate
- Follow existing code patterns and structure
- Run Checkstyle and SpotBugs before committing

## Project Structure

```
api-gateway/
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── edu/northeastern/cs7580/cicd/apigateway/
│   │   │       ├── ApiGatewayApplication.java
│   │   │       ├── controllers/
│   │   │       ├── services/
│   │   │       ├── dtos/
│   │   │       └── exceptions/
│   │   └── resources/
│   │       └── application.properties
│   └── test/
│       ├── java/
│       │   └── edu/northeastern/cs7580/cicd/apigateway/
│       └── resources/
└── build.gradle
```

## Contributing

Follow the project's development guidelines:

1. Write comprehensive Javadoc for all classes and methods
2. Maintain test coverage above 70%
3. Follow Spring Boot best practices and conventions
4. Update integration tests for new endpoints
5. Document configuration changes in README
6. Run all checks before submitting: `./gradlew check`

---