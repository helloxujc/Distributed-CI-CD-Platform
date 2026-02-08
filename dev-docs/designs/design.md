# CI/CD System - Design Documentation

## Table of Contents

1. [Overview](#overview)
2. [Architecture Overview](#architecture-overview)
3. [System Components](#system-components)
4. [Data Model](#data-model)
5. [Key Workflows](#key-workflows)
6. [Configuration Validation](#configuration-validation)
7. [Error Handling](#error-handling)
8. [Deployment Models](#deployment-models)
9. [Java Implementation Guide](#java-implementation-guide)

---

## Overview

This document describes the design and architecture of a custom CI/CD system built with a **microservices architecture**. The system enables developers to run pipeline configurations locally and remotely, supporting YAML-based pipeline definitions, Docker container execution, and comprehensive reporting capabilities.

### Design Goals

- **Local-first execution**: Enable developers to run pipelines on their local machines
- **Git-native**: All configuration resides in the repository
- **Docker-based**: Jobs run in isolated Docker containers
- **Microservices architecture**: Scalable, independent services
- **Flexible reporting**: Track and query pipeline execution history
- **Phase-based development**: Support both local and remote execution

### Architecture Philosophy

This system uses a **microservices architecture** where:

- Each service has a single, well-defined responsibility
- Services communicate via REST APIs and message queues
- Services can be scaled independently
- Services can be developed and deployed independently
- CLI is a client tool, not a system component

**Development Phases:**

- **Phase 1**: All microservices run locally (localhost, different ports)
- **Phase 2**: All microservices run remotely (cloud/server, same architecture)

**Note:** The CLI is considered a client tool and runs on the developer's machine in both phases.

---

## Architecture Overview

### Phase 1: Local Microservices

All services run on the developer's machine, each on different ports.

```mermaid
graph TB
    subgraph "Developer Machine - localhost"
        CLI[CLI<br/>cicd command]
        Gateway[API Gateway<br/>:8080]

        subgraph "Microservices"
            Exec[Execution Service<br/>:8082]
            Report[Report Service<br/>:8083]
        end

        subgraph "Infrastructure"
            DB[(Database<br/>:5432)]
            Queue[Message Queue]
            Docker[Docker Engine]
        end

        subgraph "File System"
            FS[Local Files<br/>.pipelines/*.yaml]
            Git[Git Repository<br/>Committed versions]
        end

        CLI -->|1. verify/dryrun<br/>Read local files| FS
        CLI -->|Check status| Git
        CLI -->|2. run/report<br/>HTTP API| Gateway

        Gateway -->|Route /run| Exec
        Gateway -->|Route /report| Report

        Exec -->|Read committed configs<br/>git show HEAD:path| Git
        Exec -->|Pull & run containers| Docker
        Exec -->|Publish events| Queue

        Queue -->|Consume events| Report
        Report -->|Store/Query| DB
    end

    style CLI fill:#E1F5FF
    style Gateway fill:#e1f5ff
    style Exec fill:#ffe1f5
    style Report fill:#e1ffe1
    style DB fill:#d4f1f4
    style Queue fill:#fff4e1
    style FS fill:#fff9e1
    style Git fill:#e1ffe8
```

**Key Characteristics:**

- ✅ 2 core microservices (Execution + Report)
- ✅ CLI performs local validation (verify/dryrun)
- ✅ All services on localhost (different ports)
- ✅ Easy debugging (attach to any service)
- ✅ Fast development cycle
- ✅ No cloud/remote infrastructure needed

### Phase 2: Remote Microservices

Same architecture, deployed to remote infrastructure.

```mermaid
graph TB
    subgraph "Developer Machine"
        CLI[CLI<br/>cicd command<br/>Local verify/dryrun]
        LocalGit[Local Git Clone<br/>For verify/dryrun]
    end

    subgraph "Git Hosting (GitHub/GitLab)"
        RemoteGit[Git Repository<br/>Source of truth]
    end

    subgraph "Remote Server / Cloud"
        Gateway[API Gateway<br/>:8080]

        subgraph "Microservices"
            Exec[Execution Service<br/>:8082]
            Report[Report Service<br/>:8083]
        end

        subgraph "Infrastructure"
            DB[(Database)]
            Queue[Message Queue]
            Docker[Docker/K8s]
        end

        Gateway -->|Route /run| Exec
        Gateway -->|Route /report| Report

        Exec -->|git clone/pull<br/>Read committed configs| RemoteGit
        Exec -->|Pull & run containers| Docker
        Exec -->|Publish events| Queue
        Queue -->|Consume events| Report
        Report -->|Store/Query| DB
    end

    CLI -->|verify/dryrun<br/>Read local files| LocalGit
    CLI -->|HTTPS run/report| Gateway

    style CLI fill:#E1F5FF
    style LocalGit fill:#e1ffe8
    style RemoteGit fill:#c8f7c5
    style Gateway fill:#e1f5ff
    style Exec fill:#ffe1f5
    style Report fill:#e1ffe1
    style DB fill:#d4f1f4
    style Queue fill:#fff4e1
```

**Key Characteristics:**

- ✅ Same architecture as Phase 1
- ✅ CLI still performs local validation
- ✅ Deployed to cloud/remote servers
- ✅ Scalable infrastructure
- ✅ Production-ready monitoring
- ✅ Managed database and message queue

**Important:** The architecture doesn't change between Phase 1 and Phase 2. Only the deployment location changes.

---

## System Components

### 1. CLI (Command Line Client)

**Responsibility:** User-facing interface for all CI/CD operations

**Technology:** Java + Picocli

**Sub-commands:**

- `verify`: Validate pipeline configuration files (local execution)
- `dryrun`: Parse and display execution plan (local execution)
- `run`: Execute pipelines (calls Execution Service)
- `report`: Query execution history (calls Report Service)

**Local Operations:**

The CLI performs `verify` and `dryrun` operations locally:
- Reads files directly from the local filesystem
- Uses internal `config-validator` module for parsing and validation
- Provides immediate feedback without network calls
- Works offline

**Remote Operations:**

- Phase 1: Talks to API Gateway at `http://localhost:8080`
- Phase 2: Talks to API Gateway at `https://cicd.example.com`

---

### 2. API Gateway

**Responsibility:** Single entry point for all client requests, routes to appropriate services

**Technology:** Spring Cloud Gateway

**Port:** 8080 (local), 443/80 (remote)

**Key Functions:**

- Route requests to appropriate microservices
- Handle authentication/authorization (future)
- Rate limiting (future)
- Request/response logging
- API versioning

**Routing Table:**

| Endpoint                  | Routes To         | Purpose                  |
|---------------------------|-------------------|--------------------------|
| `POST /api/run`           | Execution Service | Start pipeline execution |
| `GET /api/status/{runId}` | Execution Service | Check execution status   |
| `GET /api/report/**`      | Report Service    | Query execution history  |

---

### 3. Execution Service

**Responsibility:** Execute pipelines by running jobs in Docker containers

**Technology:** Spring Boot + Docker Java Client + JGit

**Port:** 8082

**Database:** None (state managed through message queue events)

**Key Functions:**

- Read pipeline configurations from Git
- Validate configurations using internal `config-validator` module
- Orchestrate pipeline execution
- Manage Docker container lifecycle
- Execute jobs in stages
- Handle job dependencies
- Stream execution logs
- Publish execution events to message queue

**Scaling Characteristics:**

- ✅ Stateless (state managed through events)
- ✅ I/O-bound (Docker operations)
- ✅ High resource usage
- ✅ Can scale horizontally for parallel pipelines

---

### 4. Report Service

**Responsibility:** Persist and query pipeline execution history

**Technology:** Spring Boot + Spring Data JPA

**Port:** 8083

**Database:** PostgreSQL (owns the data)

**Key Functions:**

- Consume execution events from message queue (background worker)
- Store pipeline execution records
- Store stage and job execution details
- Provide query APIs for reports
- Manage run numbers
- Generate execution reports

**Components:**

- **REST API Controller**: Handles query requests from CLI
- **Event Consumer Worker**: Background job that consumes events from queue

**Scaling Characteristics:**

- ✅ Stateful (owns database)
- ✅ Read-heavy workload
- ✅ Can use read replicas
- ✅ Consider caching for reports
- ✅ Event processing can be scaled by adding consumer instances

---

## Data Model

### Entity Relationship Diagram

```mermaid
erDiagram
    PIPELINE ||--o{ PIPELINE_RUN: has
    PIPELINE_RUN ||--o{ STAGE_RUN: contains
    STAGE_RUN ||--o{ JOB_RUN: contains
    
    PIPELINE {
        string name PK
        string description
        datetime created_at
        datetime updated_at
    }
    
    PIPELINE_RUN {
        int id PK
        string pipeline_name FK
        int run_no
        string status
        string git_repo
        string git_branch
        string git_hash
        datetime start_time
        datetime end_time
    }
    
    STAGE_RUN {
        int id PK
        int pipeline_run_id FK
        string name
        int order
        string status
        datetime start_time
        datetime end_time
    }
    
    JOB_RUN {
        int id PK
        int stage_run_id FK
        string name
        string image
        text script
        string status
        text logs
        datetime start_time
        datetime end_time
    }
```

### Database Schema

```sql
-- Pipeline definition
CREATE TABLE pipelines (
    name VARCHAR(255) PRIMARY KEY,
    description TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Pipeline execution runs
CREATE TABLE pipeline_runs (
    id SERIAL PRIMARY KEY,
    pipeline_name VARCHAR(255) REFERENCES pipelines(name),
    run_no INTEGER NOT NULL,
    status VARCHAR(50) NOT NULL,
    git_repo VARCHAR(512) NOT NULL,
    git_branch VARCHAR(255) NOT NULL,
    git_hash VARCHAR(64) NOT NULL,
    start_time TIMESTAMP NOT NULL,
    end_time TIMESTAMP,
    UNIQUE(pipeline_name, run_no)
);

-- Stage execution within a pipeline run
CREATE TABLE stage_runs (
    id SERIAL PRIMARY KEY,
    pipeline_run_id INTEGER REFERENCES pipeline_runs(id),
    name VARCHAR(255) NOT NULL,
    stage_order INTEGER NOT NULL,
    status VARCHAR(50) NOT NULL,
    start_time TIMESTAMP NOT NULL,
    end_time TIMESTAMP
);

-- Job execution within a stage
CREATE TABLE job_runs (
    id SERIAL PRIMARY KEY,
    stage_run_id INTEGER REFERENCES stage_runs(id),
    name VARCHAR(255) NOT NULL,
    image VARCHAR(512) NOT NULL,
    script TEXT NOT NULL,
    status VARCHAR(50) NOT NULL,
    logs TEXT,
    start_time TIMESTAMP NOT NULL,
    end_time TIMESTAMP
);

-- Indexes for common queries
CREATE INDEX idx_pipeline_runs_name ON pipeline_runs(pipeline_name);
CREATE INDEX idx_stage_runs_pipeline ON stage_runs(pipeline_run_id);
CREATE INDEX idx_job_runs_stage ON job_runs(stage_run_id);
```

---

## Key Workflows

### 1. Verify Configuration (Local Operation)

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Validator as config-validator
    participant FS as Local Filesystem
    
    User->>CLI: cicd verify .pipelines/
    
    Note over CLI: Local operation - no network calls
    CLI->>FS: List YAML files
    FS-->>CLI: File list
    
    loop For each file
        CLI->>FS: Read file content
        FS-->>CLI: YAML content
        CLI->>Validator: Parse and validate
        Validator-->>CLI: ValidationResult
    end
    
    CLI->>CLI: Check uniqueness across files
    
    alt All Valid
        CLI-->>User: ✓ All configurations valid
    else Has Errors
        CLI-->>User: ✗ Validation errors with details<br/>(filename:line:column)
    end
```

**Key Points:**
- ✅ Completely local operation
- ✅ No network calls required
- ✅ Fast and works offline
- ✅ Direct filesystem access
- ✅ Detailed error reporting with line/column numbers

---

### 2. Dry Run (Local Operation)

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Validator as config-validator
    participant FS as Local Filesystem
    
    User->>CLI: cicd dryrun .pipelines/default.yaml
    
    Note over CLI: Local operation - no network calls
    CLI->>FS: Read file
    FS-->>CLI: YAML content
    
    CLI->>Validator: Parse and validate
    Validator-->>CLI: PipelineConfig
    
    CLI->>Validator: Generate execution plan
    Validator-->>CLI: ExecutionPlan
    
    CLI->>CLI: Format as YAML
    
    CLI-->>User: Display execution plan
```

**Key Points:**
- ✅ Completely local operation
- ✅ Shows execution order
- ✅ No actual execution
- ✅ Works offline

---

### 3. Run Pipeline (Distributed Operation)

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Gateway
    participant Exec as Execution Service
    participant Git
    participant Validator as config-validator
    participant Docker
    participant Queue as Message Queue
    participant Report
    participant DB
    
    User->>CLI: cicd run --name default
    CLI->>Gateway: POST /api/run
    Gateway->>Exec: POST /api/execution/run
    
    Note over Exec,Git: Read configuration from Git
    Exec->>Git: Read .pipelines/default.yaml
    Git-->>Exec: YAML content
    
    Exec->>Validator: Parse and validate
    Validator-->>Exec: PipelineConfig
    
    Note over Exec,Queue: Create all records (async)
    Exec->>Queue: PublishEvent: PipelineRunCreated
    Exec-->>Gateway: {runId, status: INITIALIZING}
    Gateway-->>CLI: Pipeline started (runId)
    
    Note over Queue,DB: Async processing
    Queue->>Report: ConsumeEvent: PipelineRunCreated
    Report->>DB: INSERT pipeline_runs, stage_runs, job_runs
    
    loop For each stage
        Note over Exec: Start stage (non-blocking)
        Exec->>Queue: PublishEvent: StageStarted
        
        par For each job
            Note over Exec: Start job (non-blocking)
            Exec->>Queue: PublishEvent: JobStarted
            Exec->>Docker: Pull image & create container
            Docker->>Docker: Execute script
            Docker-->>Exec: exit_code, logs
            Note over Exec: Job complete (non-blocking)
            Exec->>Queue: PublishEvent: JobCompleted
        end
        
        Note over Exec: Stage complete (non-blocking)
        Exec->>Queue: PublishEvent: StageCompleted
    end
    
    Note over Exec: Pipeline complete (non-blocking)
    Exec->>Queue: PublishEvent: PipelineRunCompleted
    
    Note over Queue,DB: Async updates processed independently
    Queue->>Report: ConsumeEvent: StageStarted
    Report->>DB: UPDATE stage_runs
    Queue->>Report: ConsumeEvent: JobCompleted
    Report->>DB: UPDATE job_runs
    Queue->>Report: ConsumeEvent: PipelineRunCompleted
    Report->>DB: UPDATE pipeline_runs
```

**Key Points:**
- ✅ Execution Service reads from Git
- ✅ Validates configuration before execution
- ✅ Asynchronous event-driven updates
- ✅ Non-blocking execution

---

### 4. Generate Report

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Gateway
    participant Report
    participant DB
    
    User->>CLI: cicd report --pipeline default --run 1
    CLI->>Gateway: GET /api/report?pipeline=default&run=1
    Gateway->>Report: GET /api/report/pipeline/default/run/1
    
    Note over Report,DB: Query execution data
    Report->>DB: SELECT FROM pipeline_runs
    DB-->>Report: PipelineRun data
    
    Report->>DB: SELECT FROM stage_runs
    DB-->>Report: StageRun[] data
    
    Report->>DB: SELECT FROM job_runs
    DB-->>Report: JobRun[] data
    
    Note over Report: Format as YAML
    Report->>Report: Build YAML report
    
    Report-->>Gateway: Report (YAML)
    Gateway-->>CLI: Report (YAML)
    CLI-->>User: Display report
```

---

## Configuration Validation

### Validation Architecture

Configuration validation is handled by an internal `config-validator` module that is shared between CLI and Execution Service. This module is developed as part of the CI/CD system and packaged as a reusable component.

**Important:** The `config-validator` is **internal component** developed as part of this project, not external third-party libraries. They are shared Gradle subprojects that multiple services can depend on.

```
config-validator (Internal Shared Module)
├── YamlParser: Parse YAML files into domain objects
├── ConfigValidator: Validate pipeline rules and constraints
├── CycleDetector: Detect dependency cycles in job dependencies
└── ExecutionPlanGenerator: Generate execution plans for dry runs
```

**Packaging:**
- Built as a Gradle subproject
- Compiled into a JAR
- Included as a dependency in CLI and Execution Service
- No separate deployment required

### Validation Rules

The validator enforces all requirements:

1. **Required fields**: pipeline.name, job.stage, job.image, job.script
2. **Uniqueness**: Pipeline names must be unique across files
3. **Reference validity**: Stages and jobs in `needs` must exist
4. **Dependency constraints**: `needs` must reference jobs in same stage
5. **Cycle detection**: No circular dependencies in job dependencies
6. **Non-empty stages**: Each defined stage must have at least one job

### Usage

**In CLI (local validation):**
```java
ConfigValidator validator = new ConfigValidator();
ValidationResult result = validator.validateFile(yamlContent);
```

**In Execution Service (runtime validation):**
```java
@Service
public class PipelineOrchestrator {
    private final ConfigValidator validator;
    
    public void executePipeline(String name) {
        String yaml = gitService.readFile(".pipelines/" + name + ".yaml");
        PipelineConfig config = validator.parse(yaml);
        ValidationResult validation = validator.validate(config);
        // ... execute
    }
}
```

### Internal Modules vs External Dependencies

This project uses **internal modules** for shared code:

**Internal Modules (Custom Code):**
- `domain`: Shared domain models (PipelineConfig, Events, DTOs)
- `config-validator`: YAML parsing and validation logic

**External Dependencies (Third-Party Libraries):**
- SnakeYAML: YAML parsing
- JGit: Git operations
- Docker Java Client: Docker operations
- Spring Boot: Web framework
- Picocli: CLI framework

**How Internal Modules Work:**
1. Developed as Gradle subprojects
2. Compiled into JARs
3. Included as `implementation project(':module-name')` dependencies
4. Code is packaged into the consuming application
5. Called directly like any other Java class (no network, no separate process)

---

## Error Handling

### Exit Codes

| Code | Meaning                        |
|------|--------------------------------|
| 0    | Success                        |
| 1    | Configuration validation error |
| 2    | Runtime execution error        |
| 3    | Git repository error           |
| 4    | Docker error                   |
| 5    | Database error                 |
| 10   | Invalid CLI arguments          |

### Error Reporting

Validation errors include:
- Filename
- Line number
- Column number
- Meaningful error message

Example: `.pipelines/default.yaml:3:10: ERROR, wrong type of value given for pipeline name. Expected String, given 3`

---

## Java Implementation Guide

### Project Structure

**Project Organization:**
- **Internal Modules**: Custom code developed for this project (domain, config-validator)
- **Services**: Microservices that run as independent processes
- **CLI**: Command-line client tool
- **External Dependencies**: Third-party libraries (Spring Boot, JGit, SnakeYAML, etc.)

```
cicd-system/
├── settings.gradle                  # Multi-project settings
├── build.gradle                     # Root build file
├── gradle/
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
├── gradlew                          # Gradle wrapper (Unix)
├── gradlew.bat                      # Gradle wrapper (Windows)
│
├── domain/                          # Shared Domain Models (Internal)
│   ├── src/main/java/
│   │   └── com/company/cicd/domain/
│   │       ├── config/
│   │       │   ├── PipelineConfig.java
│   │       │   ├── Stage.java
│   │       │   └── Job.java
│   │       ├── event/
│   │       │   ├── PipelineEvent.java
│   │       │   ├── PipelineRunCreated.java
│   │       │   ├── StageStarted.java
│   │       │   ├── JobCompleted.java
│   │       │   └── ...
│   │       └── dto/
│   └── build.gradle
│
├── config-validator/                # Internal Config Validation Module
│   ├── src/main/java/
│   │   └── com/company/cicd/validator/
│   │       ├── YamlParser.java
│   │       ├── ConfigValidator.java
│   │       ├── CycleDetector.java
│   │       └── ExecutionPlanGenerator.java
│   └── build.gradle
│
├── api-gateway/                     # API Gateway Service
│   ├── src/main/java/
│   │   └── com/company/cicd/gateway/
│   │       ├── ApiGatewayApplication.java
│   │       └── config/
│   │           └── GatewayConfig.java
│   ├── src/main/resources/
│   │   └── application.yml
│   └── build.gradle
│
├── execution-service/               # Execution Service
│   ├── src/main/java/
│   │   └── com/company/cicd/execution/
│   │       ├── ExecutionServiceApplication.java
│   │       │
│   │       ├── controller/
│   │       │   └── ExecutionController.java
│   │       │
│   │       ├── service/
│   │       │   ├── PipelineOrchestrator.java
│   │       │   ├── GitService.java          # Internal Git operations (uses JGit)
│   │       │   └── DockerExecutor.java
│   │       │
│   │       ├── publisher/
│   │       │   └── EventPublisher.java
│   │       │
│   │       └── config/
│   │           └── QueueConfig.java
│   │
│   ├── src/main/resources/
│   │   └── application.yml
│   └── build.gradle
│
├── report-service/                  # Report Service
│   ├── src/main/java/
│   │   └── com/company/cicd/report/
│   │       ├── ReportServiceApplication.java
│   │       │
│   │       ├── controller/
│   │       │   └── ReportController.java
│   │       │
│   │       ├── consumer/
│   │       │   └── PipelineEventConsumer.java
│   │       │
│   │       ├── service/
│   │       │   └── ReportService.java
│   │       │
│   │       ├── repository/
│   │       │   ├── PipelineRunRepository.java
│   │       │   ├── StageRunRepository.java
│   │       │   └── JobRunRepository.java
│   │       │
│   │       ├── entity/
│   │       │   ├── PipelineRun.java
│   │       │   ├── StageRun.java
│   │       │   └── JobRun.java
│   │       │
│   │       └── config/
│   │           ├── QueueConfig.java
│   │           └── SchedulerConfig.java
│   │
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── schema.sql
│   └── build.gradle
│
└── cli/                             # CLI Application
    ├── src/main/java/
    │   └── com/company/cicd/cli/
    │       ├── CicdCli.java
    │       └── commands/
    │           ├── VerifyCommand.java
    │           ├── DryRunCommand.java
    │           ├── RunCommand.java
    │           └── ReportCommand.java
    ├── src/main/resources/
    │   └── application.properties
    └── build.gradle
```

---

## Deployment Models

### Phase 1: Local Development

```bash
# Start infrastructure
docker-compose up -d  # PostgreSQL + Message Queue

# Start services
./gradlew :api-gateway:bootRun &
./gradlew :execution-service:bootRun &
./gradlew :report-service:bootRun &

# Use CLI (local operations - no services needed)
./gradlew :cli:run --args="verify .pipelines/"
./gradlew :cli:run --args="dryrun .pipelines/default.yaml"

# Use CLI (requires services running)
./gradlew :cli:run --args="run --name default"
./gradlew :cli:run --args="report --pipeline default --run 1"
```

**docker-compose.yml example:**
```yaml
version: '3.8'
services:
  postgres:
    image: postgres:15
    ports:
      - "5432:5432"
    environment:
      POSTGRES_DB: cicd
      POSTGRES_USER: cicd
      POSTGRES_PASSWORD: cicd123
  
  redis:  # Example: using Redis as message queue
    image: redis:7-alpine
    ports:
      - "6379:6379"
```

### Phase 2: Remote Deployment

Services deployed to cloud infrastructure:
- API Gateway: Load balanced, HTTPS
- Execution Service: Auto-scaling group
- Report Service: Auto-scaling group
- PostgreSQL: Managed database (RDS/Cloud SQL)
- Message Queue: Managed service (ElastiCache Redis/Kafka/RabbitMQ)

CLI still runs locally but connects to remote gateway.

---

## References

- [Spring Boot Documentation](https://spring.io/projects/spring-boot)
- [Spring Cloud Gateway](https://spring.io/projects/spring-cloud-gateway)
- [Gradle Build Tool](https://gradle.org/)
- [Gradle Multi-Project Builds](https://docs.gradle.org/current/userguide/multi_project_builds.html)
- [Docker Java Client](https://github.com/docker-java/docker-java)
- [JGit Documentation](https://www.eclipse.org/jgit/)
- [Picocli Documentation](https://picocli.info/)
- [Message Queue Options](https://redis.io/docs/data-types/streams/) (Redis Streams, Kafka, RabbitMQ)
- [PostgreSQL Documentation](https://www.postgresql.org/docs/)

---