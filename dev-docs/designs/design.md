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
- **Asynchronous execution**: Non-blocking pipeline execution
- **Simple and maintainable**: Avoid unnecessary complexity
- **Flexible reporting**: Track and query pipeline execution history
- **Phase-based development**: Support both local and remote execution

### Architecture Philosophy

This system uses a **microservices architecture** where:

- Each service has a single, well-defined responsibility
- Services communicate via REST APIs
- Services can be scaled independently
- Services can be developed and deployed independently
- CLI is a client tool, not a system component
- **Asynchronous execution**: Pipeline execution happens in background workers, APIs return immediately
- **Shared database**: Both Execution and Report services access the same PostgreSQL database
- **Clear data ownership**: Execution Service writes data, Report Service reads data
- **Simplicity over complexity**: Direct database access for better performance

**Development Phases:**

- **Phase 1**: All microservices run locally (localhost, different ports)
- **Phase 2**: All microservices run remotely (cloud/server, same architecture)

**Note:** The CLI is considered a client tool and runs on the developer's machine in both phases.

---

## Architecture Overview

### Phase 1: Local Microservices

```mermaid
graph TB
    subgraph UserMachine ["User Machine - localhost"]
        subgraph CLI[CLI<br/>cicd command]
            VerificationLibInCLI["Verification Library<br/> (Verify / Dryrun)"]
        end
        Gateway[API Gateway<br/>:8080]

        subgraph FileSystem ["File System"]
            FS[Local Files<br/>.pipelines/*.yaml]
            Git[Git Repository<br/>Committed versions]
        end

        subgraph Exec ["Execution Service :8082"]
            subgraph Worker ["Worker Components"]
                ExecWorker[Pipeline Executor<br/>Thread Pool<br/>]
            end

            subgraph VerificationLibInExec["Verification Library<br/> (Verify / Dryrun)"]
            end
        end

        subgraph Report ["Report Service :8083"]
        end

        subgraph Infrastructure ["Infrastructure"]
            Queue[Task Queue<br/>:6379]
            Docker[Docker Engine]
            DB[(PostgreSQL<br/>:5432)]
        end

        CLI -->|run/report<br/>HTTP API| Gateway
        VerificationLibInCLI -->|Validate branch/commit<br/>for run command| Git
        VerificationLibInCLI -->|verify/dryrun<br/>Read local files| FS

        Gateway -->|Route /run| Exec
        Gateway -->|Route /report| Report

        Exec -->|Publish task| Queue

        Queue -->|Subscribe & consume| ExecWorker
        VerificationLibInExec -->|<br/><br/>verify/dryrun<br/>Read committed configs<br/><br/><br/><br/>| Git
        Exec -->|<br/><br/>Pull & run containers<br/>| Docker
        Exec -->|<br/>INSERT/UPDATE<br/>Database operations| DB

        Report -->|<br/><br/>Read report data| DB
    end

    style CLI fill:#E1F5FF, color: #666
    style Gateway fill:#e1f5ff
    style Exec fill:#ffe1f5, color: #666
    style Report fill:#e1ffe1
    style ExecWorker fill:#ffd4e1
    style DB fill:#d4f1f4
    style FS fill:#fff9e1
    style Git fill:#e1ffe8
```

**Key Characteristics:**

- ✅ 2 core microservices (Execution + Report)
- ✅ CLI performs local validation (verify/dryrun)
- ✅ **Asynchronous execution**: API returns immediately, execution happens in background
- ✅ **Shared database**: Both services access PostgreSQL
- ✅ **Clear data ownership**: Execution writes, Report reads
- ✅ **External Task Queue**: Redis or RabbitMQ for reliable task distribution
- ✅ **Worker is internal component**: Part of Execution Service, shares all service beans
- ✅ **Decoupled via Queue**: API publishes, Worker consumes from external queue
- ✅ All services on localhost (different ports)
- ✅ Easy debugging (attach to any service)
- ✅ Fast development cycle
- ✅ Message queue provides persistence and scalability

### Phase 2: Remote Microservices

Same architecture, deployed to remote infrastructure.

```mermaid
graph TB
    subgraph UserMachine ["User Machine"]
        subgraph CLI[CLI<br/>cicd command<br/>]
            VerificationLibInCLI["Verification Library<br/> (Verify / Dryrun)"]
        end
        LocalGit[Local Files<br/>.pipelines/*.yaml<br/>]
    end

    subgraph GitHost ["Git Hosting GitHub/GitLab"]
        RemoteGit[Git Repository<br/>Source of truth]
    end

    subgraph Cloud ["Remote Server / Cloud"]
        Gateway[API Gateway]

        subgraph Exec [Execution Service]
            subgraph Worker ["Worker Components"]
                ExecWorker[Pipeline Executor<br/>Thread Pool]
            end

            VerificationLibInExec["Verification Library<br/> (Verify / Dryrun)"]
        end

        subgraph Report ["Report Service<br/>(Generate reports)"]
        end

        subgraph Infrastructure ["Infrastructure"]
            DB[(PostgreSQL<br/>)]
            Queue[Task Queue<br/>]
            Docker[Docker/K8s]
        end

        Gateway -->|Route /run<br/><br/>| Exec
        Gateway -->|<br/><br/>Route /report| Report

        Queue <-->|Subscribe & Consume<br/><br/>| ExecWorker

        Exec -->|INSERT/UPDATE<br/>execution result<br/><br/>| DB
        Exec -->|<br/><br/>Execute containers| Docker
        VerificationLibInExec -->|<br/><br/>verify/dryrun<br/>Read committed configs<br/>| RemoteGit

        Report -->|<br/><br/>Read report data| DB
    end

    CLI -->|<br/><br/>HTTPS run/report| Gateway
    VerificationLibInCLI -->|verify/dryrun<br/>Read local files<br/><br/>| LocalGit

    style CLI fill:#E1F5FF
    style LocalGit fill:#e1ffe8
    style RemoteGit fill:#c8f7c5
    style Gateway fill:#e1f5ff
    style Exec fill:#ffe1f5,color:#666
    style Report fill:#e1ffe1,color:#666
    style ExecWorker fill:#ffd4e1
    style DB fill:#d4f1f4
```

**Key Characteristics:**

- ✅ Same architecture as Phase 1
- ✅ CLI still performs local validation
- ✅ Deployed to cloud/remote servers
- ✅ **Horizontally scalable workers**: Can run multiple worker threads/instances
- ✅ **Shared database**: Both services access same PostgreSQL instance
- ✅ Scalable infrastructure
- ✅ Production-ready monitoring
- ✅ Managed database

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
- Uses the **config-validator shared library** for parsing and validation
- Provides immediate feedback without network calls
- Works offline (no network dependencies)
- Same validation logic as Execution Service (guaranteed consistency)

**Git Validation for Run Command:**

Before executing `run`, the CLI validates Git state:
- If `--branch` is specified: Check current branch matches
- If `--commit` is specified: Check current commit matches
- If mismatch detected: Exit with error (no automatic switching)
- Ensures only committed files are used (uncommitted changes ignored)

**Example validation:**
```bash
# Current state: branch=main, commit=abc123

cicd run --name default                    # OK: uses current state
cicd run --name default --branch main      # OK: matches current branch
cicd run --name default --branch feature   # ERROR: branch mismatch
cicd run --name default --commit xyz789    # ERROR: commit mismatch
```

**Remote Operations:**

- Phase 1: Talks to API Gateway at `http://localhost:8080`
- Phase 2: Talks to API Gateway at `https://cicd.example.com`

**Important: File Access vs Git Access**

The system has two different file access patterns:

1. **CLI Local Operations** (`verify`, `dryrun`):
    - Direct filesystem access
    - Reads `.pipelines/*.yaml` files as regular files
    - Fast, works offline
    - Used for validation and planning only

2. **Execution Service** (`run`):
    - Git repository access via JGit
    - Reads committed versions: `git show HEAD:.pipelines/default.yaml`
    - Only considers committed files
    - Uncommitted local changes are ignored
    - Ensures reproducible builds

This separation ensures developers can validate configurations quickly while guaranteeing that actual execution uses only committed, version-controlled code.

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

**Technology:** Spring Boot + Docker Java Client + JGit + Spring Data JPA

**Port:** 8082

**Database:** **PostgreSQL** - Direct access for writing execution data

**Critical Architecture Principle:**

Execution Service **directly accesses the database** to write execution data. This provides:
- **Better performance**: No HTTP overhead for status updates
- **Transaction guarantees**: ACID compliance for data consistency
- **Simpler code**: Direct JPA repositories instead of HTTP clients
- **Immediate updates**: Real-time status visibility

```
Execution Service
      ↓
Direct Database Connection (JPA)
      ↓
PostgreSQL (SHARED)
      ↑
Report Service (Read-only)
```

**Data Access Pattern:**

- **Execution Service**: INSERT and UPDATE operations (writes)
- **Report Service**: SELECT operations only (reads)
- **No conflicts**: Clear ownership of write operations

**Internal Architecture:**

The Execution Service is a single Spring Boot application with layered components:

```
Execution Service (Single Spring Boot Application)
│
├── Controller Layer (REST API)
│   └── ExecutionController
│       ├── REST API endpoints
│       └── Delegates to Service Layer
│
├── Worker Components (Background Execution)
│   └── Pipeline Executor Worker
│       ├── Subscribes to external Task Queue
│       ├── Thread pool (ExecutorService)
│       ├── Consumes and executes tasks
│       └── Uses Service Layer and Config Validator
│
├── Service Layer (Business Logic)
│   ├── PipelineExecutionService (Task publishing & orchestration)
│   ├── GitService (JGit operations)
│   ├── DockerExecutor (Docker operations)
│   └── Uses Repository Layer for data persistence
│
└── Repository Layer (Data Access)
    ├── PipelineRunRepository (Manages pipeline_runs table)
    ├── StageRunRepository (Manages stage_runs table)
    └── JobRunRepository (Manages job_runs table)

External Dependencies:
└── config-validator (Shared Library JAR)
    ├── ConfigValidator (Used by CLI and Execution Service)
    ├── YamlParser
    ├── CycleDetector
    └── ExecutionPlanGenerator
```

**Component Relationships:**

Components within Execution Service communicate via dependency injection:
- Controller calls PipelineExecutionService (injected via @Autowired)
- PipelineExecutionService publishes ExecutionTask to external Queue
- Worker subscribes to external Queue and consumes tasks
- Worker uses Service Layer components (PipelineExecutionService, GitService, DockerExecutor) that are injected via @Autowired
- Worker also uses **config-validator library** (ConfigValidator, YamlParser) for validation
- Service Layer uses Repository Layer (PipelineRunRepository, StageRunRepository, JobRunRepository) for all database operations
- Repository Layer is the only component that directly interacts with the database
- No network calls within Execution Service (except to Queue and external systems)

**External Task Queue:**

The Task Queue is an independent infrastructure component:
- Implementation: Redis Streams, RabbitMQ, or similar
- Persistent: Tasks survive service restarts
- Distributed: Multiple Execution Service instances can share the queue
- Reliable: Acknowledgment and retry mechanisms
- Ordered: FIFO task processing
- Monitoring: Queue depth and consumer lag metrics

**Key Functions:**

- **REST API (Controller Layer)**: Accept pipeline execution requests, return run ID immediately
    - Delegates to Service Layer for business logic
- **Service Layer (PipelineExecutionService)**: Business logic and task publishing
    - Validates requests
    - Generates run IDs
    - Publishes tasks to external Queue
- **External Task Queue**: Independent message queue for task distribution
    - Decouples API from Worker execution
    - Persistent storage (tasks survive restarts)
    - Distributed consumption (multiple service instances)
    - Reliable delivery with acknowledgments
    - Monitoring and observability
- **Service Layer (Domain Services)**: Provides reusable services for Worker
    - PipelineExecutionService: Task publishing and orchestration
    - GitService: Read configurations from Git repository (used by Worker)
    - DockerExecutor: Manage Docker container lifecycle (used by Worker)
    - Uses Repository Layer for all data persistence operations
- **Config Validator (External Shared Library)**: Validation and dry run logic
    - Packaged as standalone JAR (config-validator module)
    - Used by both CLI and Execution Service
    - Components: ConfigValidator, YamlParser, CycleDetector, ExecutionPlanGenerator
    - No dependencies on other services or infrastructure
- **Repository Layer (Data Access)**: Exclusive database access layer
    - PipelineRunRepository: CRUD operations on pipeline_runs table
    - StageRunRepository: CRUD operations on stage_runs table
    - JobRunRepository: CRUD operations on job_runs table
    - All database operations go through this layer
    - Uses Spring Data JPA for ORM mapping
- **Worker Layer**: Execute pipelines asynchronously from thread pool
    - Subscribe to external Task Queue
    - Pull configurations from Git via GitService
    - Orchestrate pipeline execution (stages sequential, jobs parallel)
    - Execute jobs in Docker containers via DockerExecutor
    - Write status updates directly to database via Repository Layer
    - Handle job dependencies within stages
    - Acknowledge task completion to Queue

**Async Execution Flow:**

1. API receives request → delegates to Service Layer
2. Service Layer validates → generates run ID → returns immediately
3. Service Layer publishes ExecutionTask to external Queue
4. Worker subscribes to Queue and receives task
5. Worker executes pipeline:
    - Calls GitService to read configuration
    - Calls DockerExecutor to run jobs
    - Calls Service Layer methods for business logic
    - Service Layer calls Repository Layer for database operations
    - **Repository Layer handles all database writes via JPA**
    - For each stage:
        - Service updates stage status to RUNNING (via Repository)
        - Execute jobs in parallel (respecting dependencies)
        - Service updates job status on start and completion (via Repository)
        - Service updates stage status to SUCCESS/FAILED (via Repository)
    - Service updates pipeline status to SUCCESS/FAILED (via Repository)
6. Worker acknowledges task to Queue (task removed from queue)

**Why Worker is Internal Component:**

Even with external queue, Worker remains part of Execution Service:
- Worker uses Service Layer components (GitService, DockerExecutor) via dependency injection
- Service Layer uses Repository Layer for all database operations
- All components share the same Spring application context
- Worker directly calls methods on injected services (zero overhead, in-process calls)
- Repository Layer is the only component that touches the database
- Simpler deployment (single JAR)
- Easier testing and debugging
- External queue provides decoupling and reliability

**Queue Benefits:**

External Task Queue provides:
- **Persistence**: Tasks survive service restarts
- **Reliability**: Acknowledgment and retry mechanisms
- **Scalability**: Multiple Execution Service instances can consume from same queue
- **Monitoring**: Queue depth, consumer lag, throughput metrics
- **Backpressure**: Queue acts as buffer during high load
- **Distribution**: Load balancing across multiple workers

**Scaling Characteristics:**

- ✅ **Stateless**: No local state, can run multiple instances
- ✅ **Non-blocking API**: Returns immediately
- ✅ **Background workers**: Dedicated thread pool for execution
- ✅ **Thread pool configurable**: Adjust based on load
- ✅ I/O-bound (Docker operations)
- ✅ High resource usage per pipeline
- ✅ Can scale horizontally by adding more service instances
- ✅ Each instance has its own thread pool

**Repository Layer Design:**

The Repository Layer provides a clean abstraction for all database operations:

```java
// Service Layer uses Repository Layer
@Service
public class PipelineOrchestrationService {
  private final PipelineRunRepository pipelineRunRepository;

  @Transactional
  public void updatePipelineStatus(Long pipelineRunId, String status) {
    PipelineRun run = pipelineRunRepository.findById(pipelineRunId)
        .orElseThrow(() -> new NotFoundException("Pipeline run not found"));
    run.setStatus(status);
    run.setEndTime(Instant.now());
    pipelineRunRepository.save(run);  // Repository handles DB interaction
  }
}
```

**Benefits of Separate Repository Layer:**
- ✅ **Single Responsibility**: Service Layer focuses on business logic, Repository focuses on data access
- ✅ **Testability**: Easy to mock repositories in service tests
- ✅ **Maintainability**: Database changes isolated to repository layer
- ✅ **Reusability**: Repositories can be shared across services
- ✅ **Clean Architecture**: Clear separation between business logic and data access

**Benefits of config-validator as External Shared Library:**
- ✅ **Consistency**: Same validation logic in CLI and Execution Service (guaranteed by shared code)
- ✅ **DRY Principle**: Zero code duplication - single source of truth
- ✅ **Independence**: No dependencies on Spring, databases, or other infrastructure
- ✅ **Portability**: Pure Java library, works anywhere
- ✅ **Reusability**: Can be imported as a JAR dependency by any Java application
- ✅ **Independent Testing**: Test validation logic in complete isolation without mocking infrastructure
- ✅ **Independent Versioning**: Update validation rules independently from services
- ✅ **Easy Updates**: Bump library version in both CLI and Execution Service to apply changes
- ✅ **Offline Capability**: CLI can validate without network access (no server required)
- ✅ **Zero Runtime Overhead**: In-process code, no network calls, no serialization

---

### 4. Report Service

**Responsibility:** Query and report on pipeline execution history

**Technology:** Spring Boot + Spring Data JPA

**Port:** 8083

**Database:** PostgreSQL - **Read-only access** to shared database

**Critical Architecture Principle:**

Report Service has **read-only access** to the database. It only performs SELECT queries to generate reports.

```
         Report Service
              ↓
    Read-only Database Access (SELECT only)
              ↓
         PostgreSQL (SHARED)
              ↑
    Execution Service (Writes data)
```

**Data Access Pattern:**

- **Report Service**: SELECT operations only
- **Execution Service**: INSERT and UPDATE operations
- **Clear separation**: Report Service never modifies data
- **Consistency**: Always reads latest data written by Execution Service

**Architecture:**

```
Report Service
├── REST API Layer
│   ├── Query endpoints (called by CLI)
│   └── Report generation
│
├── Service Layer
│   └── ReportService (Complex query logic)
│
└── Repository Layer (Read-only)
    ├── PipelineRunRepository (SELECT only)
    ├── StageRunRepository (SELECT only)
    └── JobRunRepository (SELECT only)
```

**Key Functions:**

- **REST API Controller**:
    - Handles query requests from CLI
    - Generates formatted reports
    - Supports filtering and pagination
- Query pipeline execution records
- Query stage and job execution details
- Generate execution reports in YAML format
- Provide historical analytics

**API Endpoints:**

| Method | Endpoint | Purpose | Caller |
|--------|----------|---------|--------|
| GET | `/api/report/pipeline/{name}` | Get all runs for pipeline | CLI |
| GET | `/api/report/pipeline/{name}/run/{runNo}` | Get specific run details | CLI |
| GET | `/api/report/pipeline/{name}/run/{runNo}/stage/{stageName}` | Get stage details | CLI |
| GET | `/api/report/pipeline/{name}/run/{runNo}/stage/{stageName}/job/{jobName}` | Get job details | CLI |

**Why Read-Only Access:**

- **Data integrity**: Cannot accidentally corrupt execution data
- **Performance**: Can use read replicas without affecting writes
- **Simplicity**: No transaction management needed
- **Security**: Limited permissions on database user
- **Caching**: Can aggressively cache without invalidation concerns

**Scaling Characteristics:**

- ✅ Stateless (read-only queries)
- ✅ Read-heavy workload
- ✅ Can use database read replicas
- ✅ Can implement aggressive caching
- ✅ Horizontal scaling for high query load
- ✅ No write concerns or transaction conflicts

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
        int exit_code
    }
```

### Status Values

**Pipeline/Stage/Job Status Enum:**
- `PENDING`: Created but not started
- `RUNNING`: Currently executing
- `SUCCESS`: Completed successfully
- `FAILED`: Completed with errors
- `CANCELLED`: Manually cancelled (future feature)

### Database Schema

```sql
CREATE TABLE pipelines (
                           name VARCHAR(255) PRIMARY KEY,
                           description TEXT,
                           created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                           updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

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

CREATE TABLE stage_runs (
                            id SERIAL PRIMARY KEY,
                            pipeline_run_id INTEGER REFERENCES pipeline_runs(id),
                            name VARCHAR(255) NOT NULL,
                            stage_order INTEGER NOT NULL,
                            status VARCHAR(50) NOT NULL,
                            start_time TIMESTAMP,
                            end_time TIMESTAMP
);

CREATE TABLE job_runs (
                          id SERIAL PRIMARY KEY,
                          stage_run_id INTEGER REFERENCES stage_runs(id),
                          name VARCHAR(255) NOT NULL,
                          image VARCHAR(512) NOT NULL,
                          script TEXT NOT NULL,
                          status VARCHAR(50) NOT NULL,
                          logs TEXT,
                          exit_code INTEGER,
                          start_time TIMESTAMP,
                          end_time TIMESTAMP
);

CREATE INDEX idx_pipeline_runs_name ON pipeline_runs(pipeline_name);
CREATE INDEX idx_pipeline_runs_status ON pipeline_runs(status);
CREATE INDEX idx_stage_runs_pipeline ON stage_runs(pipeline_run_id);
CREATE INDEX idx_job_runs_stage ON job_runs(stage_run_id);
```

---

## Key Workflows

### File Access Patterns Summary

The system uses three distinct file access patterns:

| Operation | Component | Access Method | Files Used | Purpose |
|-----------|-----------|---------------|------------|---------|
| `verify` | CLI | Direct filesystem | Local `.pipelines/*.yaml` | Fast validation, works offline |
| `dryrun` | CLI | Direct filesystem | Local `.pipelines/*.yaml` | Show execution plan, no execution |
| `run` (validation) | CLI | Git commands | Check branch/commit only | Ensure correct Git state |
| `run` (execution) | Execution Service | JGit API | `git show HEAD:path` | Execute committed versions only |

**Key Principles:**
1. **CLI validation operations** (`verify`, `dryrun`) read local files directly for speed
2. **CLI run validation** checks Git state but doesn't read file content
3. **Execution Service** always reads committed versions via Git
4. **Uncommitted changes** are never executed, ensuring reproducibility

---

### 1. Verify Configuration (Local Operation)

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Validator as Verification/Dryrun Library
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
        CLI-->>User: All configurations valid
    else Has Errors
        CLI-->>User: Validation errors with details
    end
```

**Key Points:**
- Completely local operation
- No network calls required
- Fast and works offline
- Direct filesystem access
- Detailed error reporting with line/column numbers

---

### 2. Dry Run (Local Operation)

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Validator as Verification/Dryrun Library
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
- Completely local operation
- Shows execution order
- No actual execution
- Works offline

---

### 3. Run Pipeline (Asynchronous Execution with Direct Database Writes)

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant ConfigVal as config-validator<br/>(Shared Library)
    participant Gateway
    participant ExecService as Execution Service
    participant Queue as Task Queue<br/>(Redis/RabbitMQ)
    participant Worker as Worker<br/>(Inside Exec Service)
    participant DB as PostgreSQL

    User->>CLI: cicd run --name default

    Note over CLI,ConfigVal: CLI validates locally (optional)
    CLI->>ConfigVal: validate (if needed)
    ConfigVal-->>CLI: validation result

    CLI->>Gateway: POST /api/run
    Gateway->>ExecService: POST /execution/run

    Note over ExecService: Generate run ID
    ExecService->>ConfigVal: Parse & validate config
    ConfigVal-->>ExecService: PipelineConfig
    ExecService->>Queue: Publish ExecutionTask
    ExecService->>DB: INSERT pipeline_run, stage_run, job_run
    DB-->>ExecService: Created {run_id for all pipeline, stage, job, PENDING}
    Gateway-->>CLI: Pipeline submitted
    CLI-->>User: Run started: runId=123

    Note over Queue,Worker: Background processing
    Queue-->>Worker: Consume ExecutionTask

    loop For each stage
        Worker->>DB: UPDATE stage status

        par For each job
            Worker->>DB: UPDATE job status = RUNNING
            Note over Worker: Execute job in Docker
            Worker->>DB: UPDATE job status = SUCCESS/FAILED
        end

        Worker->>DB: UPDATE stage status
    end

    Worker->>DB: UPDATE pipeline status = SUCCESS/FAILED
```

**Key Points:**
- **Non-blocking API**: Returns immediately with run ID
- **Layered architecture**: Controller → Service Layer → Repository Layer → Database
- **Service Layer publishes**: PipelineExecutionService handles task publishing
- **External Queue**: Redis/RabbitMQ decouples API from execution
- **Worker inside Exec Service**: Worker uses Service Layer which uses Repository Layer
- **Repository Layer**: Exclusive access to database via Spring Data JPA
- **Fast updates**: Each database write takes <1ms
- **Parallel jobs**: Jobs within same stage run concurrently
- **Sequential stages**: Stages execute in order
- **Live updates**: Database updated immediately via JPA
- **ACID guarantees**: Transactions ensure data consistency

**Performance Analysis:**
```
Executing a job:
├─ Docker pull image:    30 seconds
├─ Docker run script:    5 minutes
└─ Database writes (3 operations):  <1ms total

Total time: 5 minutes 30 seconds
Database overhead: 0.0003% (negligible)
```

**User Experience:**
```bash
$ cicd run --name default
Pipeline submitted successfully
Run ID: 123
Status: PENDING

Use 'cicd report --pipeline default --run 123' to check status
```

---

### 5. Check Execution Status

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Gateway
    participant Report
    participant DB

    User->>CLI: cicd report --pipeline default --run 123
    CLI->>Gateway: GET /api/report?pipeline=default&run=123
    Gateway->>Report: GET /report/pipeline/default/run/123

    Report->>DB: SELECT pipeline_run<br/>JOIN stage_runs<br/>JOIN job_runs
    DB-->>Report: Execution data

    Report->>Report: Build report
    Report-->>Gateway: Report (YAML)
    Gateway-->>CLI: Report (YAML)
    CLI-->>User: Display current status
```

**Key Points:**
- Can query at any time during execution
- Shows real-time status (PENDING/RUNNING/SUCCESS/FAILED)
- Includes completed job logs
- Shows timing information

---

### 6. Generate Report

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Gateway
    participant Report
    participant DB

    User->>CLI: cicd report --pipeline default
    CLI->>Gateway: GET /api/report?pipeline=default
    Gateway->>Report: GET /report/pipeline/default

    Report->>DB: SELECT FROM pipeline_runs<br/>WHERE pipeline_name='default'
    DB-->>Report: List of runs

    Report->>Report: Format as YAML
    Report-->>Gateway: Report (YAML)
    Gateway-->>CLI: Report (YAML)
    CLI-->>User: Display all runs
```

---

## Configuration Validation

### Validation Architecture

Configuration validation is handled by the **config-validator** module - an **external shared library** that is used by both CLI and Execution Service.

**Important:** The `config-validator` is a **standalone shared library** developed as part of this project, packaged as an independent JAR module with no dependencies on other system components.

```
config-validator (External Shared Library JAR)
├── YamlParser: Parse YAML files into domain objects
├── ConfigValidator: Validate pipeline rules and constraints
├── CycleDetector: Detect dependency cycles in job dependencies
└── ExecutionPlanGenerator: Generate execution plans for dry runs
```

**Library Characteristics:**
- **Independent**: No dependencies on Spring, databases, or other services
- **Reusable**: Can be imported as a JAR dependency by any component
- **Portable**: Works in any Java application (CLI, web service, etc.)
- **Testable**: Can be tested in complete isolation

**Usage Pattern:**

```
┌─────────────────┐         ┌─────────────────────────┐
│      CLI        │────────>│  config-validator JAR   │
└─────────────────┘         │  (Shared Library)       │
                            │                         │
┌─────────────────┐         │  - ConfigValidator      │
│ Execution       │────────>│  - YamlParser           │
│ Service         │         │  - CycleDetector        │
└─────────────────┘         │  - ExecutionPlanGen     │
                            └─────────────────────────┘
```

**Usage:**
- **CLI**: Imports JAR for `verify` and `dryrun` commands (local validation)
- **Execution Service**: Imports JAR for runtime validation before execution
- Both components use the exact same validation logic, ensuring consistency

**Packaging:**
- Built as a separate Gradle subproject
- Compiled into a standalone JAR (no Spring Boot, no external dependencies)
- Published to local Maven repository or included as project dependency
- Versioned independently (can update validation rules without redeploying services)
- No runtime dependencies - pure Java library

### Validation Rules

1. **Required fields**: pipeline.name, job.stage, job.image, job.script
2. **Uniqueness**: Pipeline names must be unique across files
3. **Reference validity**: Stages and jobs in `needs` must exist
4. **Dependency constraints**: `needs` must reference jobs in same stage
5. **Cycle detection**: No circular dependencies in job dependencies
6. **Non-empty stages**: Each defined stage must have at least one job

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

```
cicd-system/
├── settings.gradle
├── build.gradle
├── gradlew
├── gradlew.bat
│
├── domain/
│   ├── src/main/java/com/company/cicd/domain/
│   │   ├── config/
│   │   │   ├── PipelineConfig.java
│   │   │   ├── Stage.java
│   │   │   └── Job.java
│   │   └── dto/
│   │       ├── RunRequest.java
│   │       ├── RunResponse.java
│   │       └── StatusUpdateRequest.java
│   └── build.gradle
│
├── config-validator/
│   ├── src/main/java/com/company/cicd/validator/
│   │   ├── YamlParser.java
│   │   ├── ConfigValidator.java
│   │   ├── CycleDetector.java
│   │   └── ExecutionPlanGenerator.java
│   └── build.gradle
│       # External shared library (standalone JAR)
│       # Used by: CLI and Execution Service
│       # No dependencies on Spring or other project modules
│       # Pure Java library for validation and dry run logic
│       dependencies {
│           implementation 'org.yaml:snakeyaml:2.0'  # Only YAML parsing
│       }
│
├── api-gateway/
│   ├── src/main/java/com/company/cicd/gateway/
│   │   ├── ApiGatewayApplication.java
│   │   └── config/
│   │       └── GatewayConfig.java
│   ├── src/main/resources/
│   │   └── application.yml
│   └── build.gradle
│
├── execution-service/
│   ├── src/main/java/com/company/cicd/execution/
│   │   ├── ExecutionServiceApplication.java
│   │   │
│   │   ├── controller/
│   │   │   └── ExecutionController.java
│   │   │
│   │   ├── worker/
│   │   │   ├── PipelineExecutorWorker.java
│   │   │   └── ExecutionTask.java
│   │   │
│   │   ├── service/
│   │   │   ├── PipelineExecutionService.java
│   │   │   ├── GitService.java
│   │   │   └── DockerExecutor.java
│   │   │
│   │   ├── repository/
│   │   │   ├── PipelineRunRepository.java
│   │   │   ├── StageRunRepository.java
│   │   │   └── JobRunRepository.java
│   │   │
│   │   ├── entity/
│   │   │   ├── PipelineRun.java
│   │   │   ├── StageRun.java
│   │   │   └── JobRun.java
│   │   │
│   │   └── config/
│   │       ├── AsyncConfig.java
│   │       ├── RedisConfig.java
│   │       └── DatabaseConfig.java
│   │
│   ├── src/main/resources/
│   │   └── application.yml
│   └── build.gradle
│       dependencies {
│           implementation 'org.springframework.boot:spring-boot-starter-web'
│           implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
│           implementation 'org.postgresql:postgresql'
│           implementation 'org.springframework.boot:spring-boot-starter-data-redis'
│           implementation 'com.github.docker-java:docker-java:3.3.0'
│           implementation 'org.eclipse.jgit:org.eclipse.jgit:6.5.0.202303070854-r'
│           implementation project(':config-validator')  # Shared library
│       }
│
├── report-service/
│   ├── src/main/java/com/company/cicd/report/
│   │   ├── ReportServiceApplication.java
│   │   │
│   │   ├── controller/
│   │   │   └── ReportController.java
│   │   │
│   │   ├── service/
│   │   │   └── ReportService.java
│   │   │
│   │   ├── repository/
│   │   │   ├── PipelineRunRepository.java
│   │   │   ├── StageRunRepository.java
│   │   │   └── JobRunRepository.java
│   │   │
│   │   └── entity/
│   │       ├── PipelineRun.java
│   │       ├── StageRun.java
│   │       └── JobRun.java
│   │
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── schema.sql
│   └── build.gradle
│       dependencies {
│           implementation 'org.springframework.boot:spring-boot-starter-web'
│           implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
│           implementation 'org.postgresql:postgresql'
│       }
│
└── cli/
    ├── src/main/java/com/company/cicd/cli/
    │   ├── CicdCli.java
    │   └── commands/
    │       ├── VerifyCommand.java
    │       ├── DryRunCommand.java
    │       ├── RunCommand.java
    │       └── ReportCommand.java
    ├── src/main/resources/
    │   └── application.properties
    └── build.gradle
        dependencies {
            implementation 'info.picocli:picocli:4.7.5'
            implementation project(':config-validator')  # Shared library
        }
```

---

## Deployment Models

### Phase 1: Local Development

```bash
# Start infrastructure
docker-compose up -d

# Start services
./gradlew :api-gateway:bootRun &
./gradlew :execution-service:bootRun &
./gradlew :report-service:bootRun &

# Use CLI
./gradlew :cli:run --args="verify .pipelines/"
./gradlew :cli:run --args="run --name default"
./gradlew :cli:run --args="report --pipeline default --run 1"
```

**docker-compose.yml:**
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

  redis:
    image: redis:7-alpine
    ports:
      - "6379:6379"
```

### Phase 2: Remote Deployment

Services deployed to cloud infrastructure:
- API Gateway: Load balanced, HTTPS
- Execution Service: Auto-scaling group with configurable thread pool
    - Multiple instances can consume from same Redis queue
    - Automatic scaling based on queue depth
    - Direct database access for writes
- Report Service: Auto-scaling group
    - Read-only database access
    - Can use read replicas for queries
- PostgreSQL: Managed database (AWS RDS, GCP Cloud SQL)
- Redis: Managed Redis for task queue (AWS ElastiCache, GCP Memorystore)

**Scaling Example:**
```
Load Balancer (API Gateway)
    ↓
Execution Service Instance 1  ─┐
Execution Service Instance 2  ─┼─→ Redis Queue (Shared)
Execution Service Instance 3  ─┘
    ↓
PostgreSQL (Shared)
    ↓
Report Service (Read Replicas)
```

Each Execution Service instance:
- Publishes tasks to same Redis queue
- Consumes tasks from same Redis queue
- Writes directly to PostgreSQL
- Competes for tasks (distributed workload)
- Independent failure (one instance down doesn't affect others)

CLI still runs locally but connects to remote gateway.

---

## Why This Design?

### Architecture Decisions

**1. Shared Database Pattern**

Both Execution and Report services access the same PostgreSQL database:

```
Execution Service ─┐
                   ├→ PostgreSQL (SHARED)
Report Service ────┘

Data Access Pattern:
- Execution Service: INSERT/UPDATE (writes)
- Report Service: SELECT only (reads)
```

**Advantages:**
- ✅ **Better performance**: No HTTP overhead for database operations
- ✅ **Simpler code**: Direct JPA instead of HTTP clients
- ✅ **ACID guarantees**: Database transactions ensure consistency
- ✅ **Immediate consistency**: No eventual consistency concerns
- ✅ **Easier to implement**: Standard Spring Data JPA patterns
- ✅ **Better debugging**: Database logs show all operations
- ✅ **Appropriate for project scale**: Handles hundreds of concurrent pipelines

**What this means:**
```
Worker Thread → JPA Repository → PostgreSQL
                ↑
                Direct method call
                ~0.5ms latency
```

**Trade-offs:**
- ⚠️ **Coupled schema**: Both services must agree on database structure
- ⚠️ **Coordinated deployment**: Schema changes need careful migration
- ⚠️ **Shared connection pool**: Services compete for database connections

**When this is appropriate:**
- ✅ Services are tightly coupled (execution and reporting)
- ✅ Data model is stable
- ✅ Scale is moderate (not millions of transactions/second)
- ✅ Team owns both services
- ✅ Simplicity is valued over pure microservice isolation

**When to reconsider:**
- ❌ Need independent schema evolution
- ❌ Services owned by different teams
- ❌ Extreme scale requirements
- ❌ Need event sourcing or audit trail

---

**2. Worker as Internal Component**

Worker is part of Execution Service, not a separate microservice:

```
Execution Service (Single JAR)
├── ExecutionController ─┐
│   └── Publishes to Queue
├── PipelineExecutorWorker ┤ All in same JVM
│   └── Consumes from Queue
├── GitService            ─┤ Direct method calls
├── DockerExecutor        ─┤ Zero latency
└── JPA Repositories      ─┘ Direct database access

External Infrastructure:
└── Redis/RabbitMQ (Task Queue)
```

**Task Queue Role:**
- **External component**: Redis, RabbitMQ, or similar
- **Decouples** API from execution
- **Persistence**: Tasks survive service restarts
- **Distribution**: Multiple service instances can share queue
- **Reliability**: Acknowledgment and retry mechanisms
- **Monitoring**: Queue depth, consumer lag metrics

**Advantages:**
- ✅ **Clear layering**: Controller → Service → Repository (standard pattern)
- ✅ **Dependency injection**: All components injected via @Autowired
- ✅ **Zero latency**: Direct method calls within same JVM (no serialization, no network)
- ✅ **Single deployment**: One JAR file contains everything
- ✅ **Simpler testing**: Test each layer independently with mocks
- ✅ **No duplication**: All service logic in one place
- ✅ **Easy debugging**: Single application to attach debugger
- ✅ **Scalability**: Multiple instances can consume from same queue
- ✅ **Reliability**: Persistent queue survives restarts

---

### Summary of Design Choices

**What We Keep:**
- ✅ Async pipeline execution (necessary, pipelines take minutes to hours)
- ✅ Background worker threads (necessary for non-blocking API)
- ✅ Microservices architecture (good for learning and scalability)
- ✅ REST API communication (simple, well-understood)
- ✅ **Layered architecture** (Controller → Service → Repository → Database)
- ✅ **Repository Layer** (exclusive database access, clean separation)
- ✅ **Shared validation library** (config-validator used by CLI and Execution Service)
- ✅ Worker as internal component (code sharing, simplicity)
- ✅ **External Task Queue** (persistence, reliability, distribution)
- ✅ **Shared database** (performance, simplicity, ACID guarantees)

**What We Avoid:**
- ❌ Separate Worker service - code duplication, deployment complexity
- ❌ HTTP calls for database writes - unnecessary overhead
- ❌ Event-driven database updates - adds complexity without clear benefit
- ❌ Service-owned databases - inappropriate for tightly coupled services

**Critical Architecture Rules:**

1. **Database Access**:
    - ✅ Execution Service: Write access (INSERT/UPDATE)
    - ✅ Report Service: Read-only access (SELECT)
    - ✅ Both services share same PostgreSQL instance
    - ✅ Use database users with appropriate permissions

2. **Service Communication**:
    - CLI → Services: HTTP REST API via Gateway
    - Controller → Service Layer: Method calls (within same JVM)
    - Service Layer → Repository Layer: Method calls (dependency injection)
    - Repository Layer → Database: JPA/JDBC (exclusive access)
    - Service Layer → Queue: Task publishing
    - Report Service: Read-only database access via its own Repository Layer

**Benefits:**
1. **Easier to understand**: Clear layering with Repository as data access abstraction
2. **Easier to debug**: Each layer has distinct responsibility
3. **Easier to test**: Mock Repository Layer in service tests
4. **Easier to deploy**: Standard database setup
5. **Better performance**: No HTTP overhead, sub-millisecond database writes
6. **Better maintainability**: Database changes isolated to Repository Layer
7. **Persistence**: Tasks survive restarts (via Redis queue)
8. **Scalability**: Multiple instances share same queue and database
9. **Adequate for scale**: Works well for hundreds of concurrent pipelines

**Infrastructure Components:**
1. **PostgreSQL**: Persistent storage for execution history (shared by both services)
2. **Redis/RabbitMQ**: Task queue for decoupling and distribution
3. **Docker**: Container execution
4. **config-validator**: Shared library for validation logic (used by CLI and Execution Service)

**When You'd Need More Complex Architecture:**
- Thousands of pipelines per second
- Services owned by different teams
- Need for event sourcing and replay
- Extreme requirements for service independence

For this project and learning purposes, this design provides the right balance of simplicity, reliability, and scalability while teaching key microservices concepts.

---

## References

- [Spring Boot Documentation](https://spring.io/projects/spring-boot)
- [Spring Cloud Gateway](https://spring.io/projects/spring-cloud-gateway)
- [Spring Data JPA](https://spring.io/projects/spring-data-jpa)
- [Spring Data Redis](https://spring.io/projects/spring-data-redis)
- [Gradle Multi-Project Builds](https://docs.gradle.org/current/userguide/multi_project_builds.html)
- [Docker Java Client](https://github.com/docker-java/docker-java)
- [JGit Documentation](https://www.eclipse.org/jgit/)
- [Picocli Documentation](https://picocli.info/)
- [Redis Documentation](https://redis.io/docs/)
- [RabbitMQ Documentation](https://www.rabbitmq.com/documentation.html)
- [PostgreSQL Documentation](https://www.postgresql.org/docs/)
- [Spring Data JPA Guide](https://spring.io/guides/gs/accessing-data-jpa/)