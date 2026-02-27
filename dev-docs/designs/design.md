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

### Port Allocation

| Service | Port | Purpose |
|---------|------|---------|
| API Gateway | 8080 | Main entry point for CLI |
| Execution Service | 8081 | Pipeline execution and Docker orchestration |
| Report Service | 8082 | Query and report generation |
| PostgreSQL | 5432 | Persistent data storage |
| Redis | 6379 | Task queue |
| RabbitMQ | 5672 | Alternative task queue |

### Phase 1: Local Microservices

```mermaid
graph TB
    subgraph UserMachine ["User Machine - localhost"]
        subgraph CLI[CLI<br/>cicd command]
            PipelineLibInCLI["pipeline-lib<br/>(Verify / Dryrun)"]
        end
        Gateway[API Gateway<br/>:8080]

        subgraph FileSystem ["File System"]
            FS[Local Files<br/>.pipelines/*.yaml]
            Git[Git Repository<br/>Committed versions]
        end

        subgraph Exec ["Execution Service :8081"]
            PipelineLibInExec["pipeline-lib"]
        end

        subgraph Report ["Report Service :8082"]
        end

        subgraph Infrastructure ["Infrastructure"]
            Docker[Docker Engine]
            DB[(PostgreSQL<br/>:5432)]
        end

        CLI -->|run/report<br/>HTTP API| Gateway
        PipelineLibInCLI -->|Validate branch/commit<br/>for run command| Git
        PipelineLibInCLI -->|verify/dryrun<br/>Read local files| FS

        Gateway -->|Route /run| Exec
        Gateway -->|Route /report| Report

        PipelineLibInExec -->|Read committed configs| Git
        Exec -->|Pull & run containers| Docker
        Exec -->|INSERT/UPDATE<br/>Database operations| DB

        Report -->|Read report data| DB
    end

    style CLI fill:#E1F5FF, color: #666
    style Gateway fill:#e1f5ff
    style Exec fill:#ffe1f5, color: #666
    style Report fill:#e1ffe1
    style DB fill:#d4f1f4
    style FS fill:#fff9e1
    style Git fill:#e1ffe8
```

**Key Characteristics:**

- 2 core microservices (Execution + Report)
- CLI performs local validation (verify/dryrun) by calling pipeline-lib directly — no network calls
- CLI performs remote operations (run/report) through the API Gateway
- **Synchronous execution**: API waits for pipeline to complete and returns the result
- **Shared database**: Both services access PostgreSQL
- **Clear data ownership**: Execution writes, Report reads
- All services on localhost (different ports)
- Easy debugging (attach to any service)
- Fast development cycle

### Phase 2: Remote Microservices

Same architecture, deployed to remote infrastructure.

```mermaid
graph TB
    subgraph UserMachine ["User Machine"]
        subgraph CLI[CLI<br/>cicd command]
            PipelineLibInCLI["pipeline-lib<br/>(Verify / Dryrun)"]
        end
        LocalGit[Local Files<br/>.pipelines/*.yaml]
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

            PipelineLibInExec["pipeline-lib<br/>(Verify / Dryrun)"]
        end

        subgraph Report ["Report Service<br/>(Generate reports)"]
        end

        subgraph Infrastructure ["Infrastructure"]
            DB[(PostgreSQL)]
            Queue[Task Queue]
            Docker[Docker/K8s]
        end

        Gateway -->|Route /run| Exec
        Gateway -->|Route /report| Report

        Queue <-->|Subscribe & Consume| ExecWorker

        Exec -->|INSERT/UPDATE<br/>execution result<br/><br/>| DB
        Exec -->|<br/><br/><br/>Execute containers| Docker
        PipelineLibInExec -->|verify/dryrun<br/>Read committed configs| RemoteGit

        Report -->|Read report data| DB
    end

    CLI -->|HTTPS run/report| Gateway
    PipelineLibInCLI -->|verify/dryrun<br/>Read local files| LocalGit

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

- Same architecture as Phase 1
- CLI still performs local validation by calling pipeline-lib directly
- CLI performs remote operations (run/report) through the API Gateway
- Deployed to cloud/remote servers
- **Horizontally scalable workers**: Can run multiple worker threads/instances
- **Shared database**: Both services access same PostgreSQL instance
- Scalable infrastructure
- Production-ready monitoring
- Managed database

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
- Uses the **pipeline-lib shared library** for parsing and validation — no network calls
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
    - Calls pipeline-lib directly — no network call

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

**Technology:** Spring Boot WebFlux with WebClient routing

**Port:** 8080 (local), 443/80 (remote)

**Key Functions:**

- Route requests to appropriate microservices
- Handle authentication/authorization (future)
- Rate limiting (future)
- Request/response logging
- API versioning

**Routing Table:**

| Endpoint | Routes To | Target URL | Purpose |
|----------|-----------|------------|---------|
| `POST /api/v1/pipelines/execute` | Execution Service | `http://localhost:8081/api/v1/execution` | Start pipeline execution |
| `GET /api/v1/pipelines/report` | Report Service | `http://localhost:8082/api/v1/report` | Query execution history |

**Configuration (application.yml):**

```yaml
spring:
  application:
    name: cicd-api-gateway

server:
  port: 8080

services:
  execution:
    url: ${EXECUTION_SERVICE_URL:http://localhost:8081}
  report:
    url: ${REPORT_SERVICE_URL:http://localhost:8082}
```

---

### 3. Execution Service

**Responsibility:** Execute pipelines by running jobs in Docker containers

**Technology:** Spring Boot + Docker Java Client + JGit + Spring Data JPA

**Port:** 8081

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
│       └── Uses Service Layer and pipeline-lib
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
└── pipeline-lib (Shared Library JAR)
    ├── PipelineService (Used by CLI and Execution Service)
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
- Worker also uses **pipeline-lib library** (PipelineService, YamlParser) for validation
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
- **pipeline-lib (External Shared Library)**: Validation and dry run logic
    - Packaged as standalone JAR (pipeline-lib module)
    - Used by both CLI and Execution Service
    - Components: PipelineService, YamlParser, CycleDetector, ExecutionPlanGenerator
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

1. API receives request, delegates to Service Layer
2. Service Layer validates, generates run ID, returns immediately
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

- **Stateless**: No local state, can run multiple instances
- **Non-blocking API**: Returns immediately
- **Background workers**: Dedicated thread pool for execution
- **Thread pool configurable**: Adjust based on load
- I/O-bound (Docker operations)
- High resource usage per pipeline
- Can scale horizontally by adding more service instances
- Each instance has its own thread pool

**Repository Layer Design:**

The Repository Layer provides a clean abstraction for all database operations:

```java
@Service
public class PipelineOrchestrationService {
  private final PipelineRunRepository pipelineRunRepository;

  @Transactional
  public void updatePipelineStatus(Long pipelineRunId, String status) {
    PipelineRun run = pipelineRunRepository.findById(pipelineRunId)
        .orElseThrow(() -> new NotFoundException("Pipeline run not found"));
    run.setStatus(status);
    run.setEndTime(Instant.now());
    pipelineRunRepository.save(run);
  }
}
```

**Benefits of Separate Repository Layer:**
- **Single Responsibility**: Service Layer focuses on business logic, Repository focuses on data access
- **Testability**: Easy to mock repositories in service tests
- **Maintainability**: Database changes isolated to repository layer
- **Reusability**: Repositories can be shared across services
- **Clean Architecture**: Clear separation between business logic and data access

**Benefits of pipeline-lib as External Shared Library:**
- **Consistency**: Same validation logic in CLI and Execution Service (guaranteed by shared code)
- **DRY Principle**: Zero code duplication - single source of truth
- **Independence**: No dependencies on Spring, databases, or other infrastructure
- **Portability**: Pure Java library, works anywhere
- **Reusability**: Can be imported as a JAR dependency by any Java application
- **Independent Testing**: Test validation logic in complete isolation without mocking infrastructure
- **Independent Versioning**: Update validation rules independently from services
- **Easy Updates**: Bump library version in both CLI and Execution Service to apply changes
- **Offline Capability**: CLI can validate without network access (no server required)
- **Zero Runtime Overhead**: In-process code, no network calls, no serialization

---

### 4. Report Service

**Responsibility:** Query and report on pipeline execution history

**Technology:** Spring Boot + Spring WebFlux + Spring Data R2DBC

**Port:** 8082

**Database:** PostgreSQL - **Read-only access** to shared database

**Critical Architecture Principle:**

Report Service has **read-only access** to the database. It only performs SELECT queries to generate reports.

```
         Report Service
              ↓
    Read-only Database Access (SELECT only, R2DBC)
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
├── REST API Layer (Spring WebFlux)
│   └── ReportController
│       ├── Four report endpoints (pipeline / run / stage / job)
│       └── Health check endpoint
│
├── Service Layer
│   └── ReportService
│       ├── Resolves resource hierarchy reactively
│       │   (pipeline → run → stage → job)
│       └── Assembles nested DTO response objects
│
├── Repository Layer (Read-only, R2DBC)
│   ├── PipelineRepository      (SELECT on pipelines)
│   ├── PipelineRunRepository   (SELECT on pipeline_runs)
│   ├── StageRunRepository      (SELECT on stage_runs)
│   └── JobRunRepository        (SELECT on job_runs)
│
└── Exception Handling
    ├── ResourceNotFoundException  (→ HTTP 404)
    └── GlobalExceptionHandler     (→ HTTP 404 / 500)
```

**Key Functions:**

- **REST API Controller**: Receives report queries from CLI via API Gateway and delegates to `ReportService`. All endpoints are reactive and return `Mono<ResponseEntity<T>>`.
- **ReportService**: Resolves the full resource hierarchy top-down using reactive repository calls, emitting `ResourceNotFoundException` if any level is missing. Assembles results into nested DTO objects and formats timestamps as ISO 8601 strings.
- **Repository Layer**: Extends `ReactiveCrudRepository` (R2DBC). Spring Data derives all query implementations from method names — no manual SQL needed.

**API Endpoints:**

| Method | Endpoint | Response DTO | Purpose |
|--------|----------|--------------|---------|
| GET | `/api/v1/report/pipelines/{pipeline}` | `PipelineReportResponse` | All runs for a pipeline |
| GET | `/api/v1/report/pipelines/{pipeline}/runs/{runNo}` | `RunDetailResponse` | Run details with stages |
| GET | `/api/v1/report/pipelines/{pipeline}/runs/{runNo}/stages/{stage}` | `StageDetailResponse` | Stage details with jobs |
| GET | `/api/v1/report/pipelines/{pipeline}/runs/{runNo}/stages/{stage}/jobs/{job}` | `JobDetailResponse` | Job details |
| GET | `/api/v1/report/health` | `String` | Health check |

All endpoints return JSON. The CLI is responsible for formatting responses as YAML for display. HTTP 404 is returned with a descriptive message when any resource in the hierarchy is not found.

**Resource Lookup Chain:**

`ReportService` resolves resources from the top down for each request:

1. `PipelineRepository.findByPipelineName(name)` → `Pipeline` → `pipeline_id`
2. `PipelineRunRepository.findByPipelineIdAndRunNo(id, runNo)` → `PipelineRun` → `pipeline_run_id`
3. `StageRunRepository.findByPipelineRunIdAndStageName(id, name)` → `StageRun` → `stage_run_id`
4. `JobRunRepository.findByStageRunIdAndJobName(id, name)` → `JobRun`

If any step returns empty, a `ResourceNotFoundException` is emitted with a message identifying exactly which resource was missing (e.g. `"Stage 'build' not found in run 1 of pipeline 'default'"`).

**DTO Response Structure:**

JSON field names use hyphens (`run-no`, `git-repo`, `git-branch`, `git-hash`) via `@JsonProperty` to match the project specification's report output format.

```
PipelineReportResponse
└── pipeline: { name, runs: [ RunSummary ] }
        RunSummary: run-no, status, git-repo, git-branch, git-hash, start, end

RunDetailResponse
└── pipeline: { name, run-no, status, start, end, stages: [ StageSummary ] }
        StageSummary: name, status, start, end

StageDetailResponse
└── pipeline: { name, run-no, status, start, end,
        stage: { name, status, start, end, jobs: [ JobSummary ] } }

JobDetailResponse
└── pipeline: { name, run-no, status, start, end,
        stage: { name, status, start, end,
            job: { name, status, start, end } } }
```

**Why R2DBC instead of JPA:**

The Report Service uses Spring WebFlux for fully reactive, non-blocking request handling. R2DBC provides a matching non-blocking database driver, ensuring no thread-blocking occurs anywhere in the request path — from HTTP handler to database query.

**Why Read-Only Access:**

- **Data integrity**: Cannot accidentally corrupt execution data
- **Performance**: Can use read replicas without affecting writes
- **Simplicity**: No transaction management needed
- **Security**: Database user granted SELECT permissions only
- **Caching**: Can aggressively cache without invalidation concerns

**Scaling Characteristics:**

- Stateless (read-only queries)
- Fully non-blocking (WebFlux + R2DBC)
- Read-heavy workload — can use database read replicas
- Horizontal scaling for high query load
- No write concerns or transaction conflicts

## Data Model

### Entity Relationship Diagram

```mermaid
erDiagram
    PIPELINES ||--o{ PIPELINE_RUNS : has
    PIPELINE_RUNS ||--o{ STAGE_RUNS : contains
    STAGE_RUNS ||--o{ JOB_RUNS : contains

    PIPELINES {
        bigint id PK
        varchar repo_id "SHA-256 of repository URL (64 chars)"
        varchar pipeline_name
        varchar git_repo "original URL for human readability"
        timestamptz created_at
        timestamptz updated_at
    }

    PIPELINE_RUNS {
        bigint id PK
        bigint pipeline_id FK
        int run_no "assigned by DB trigger, scoped per pipeline"
        execution_status status
        varchar git_branch
        varchar git_hash "40-char SHA-1"
        timestamptz start_time
        timestamptz end_time
        timestamptz created_at
        timestamptz updated_at
    }

    STAGE_RUNS {
        bigint id PK
        bigint pipeline_run_id FK
        varchar stage_name
        execution_status status
        timestamptz start_time
        timestamptz end_time
        timestamptz created_at
        timestamptz updated_at
    }

    JOB_RUNS {
        bigint id PK
        bigint stage_run_id FK
        varchar job_name
        execution_status status
        timestamptz start_time
        timestamptz end_time
        timestamptz created_at
        timestamptz updated_at
    }
```

### Status Values

The `execution_status` PostgreSQL ENUM type is shared across all three run tables:

| Value | Used By | Meaning |
|-------|---------|---------|
| `PENDING` | stage_runs, job_runs | Row pre-created; execution not started yet |
| `RUNNING` | pipeline_runs, stage_runs, job_runs | Currently executing |
| `SUCCESS` | pipeline_runs, stage_runs, job_runs | Completed successfully |
| `FAILED` | pipeline_runs, stage_runs, job_runs | Failed or skipped due to prior failure |
| `VALIDATION_FAILED` | API response only | Invalid YAML — never written to DB |

**Notes:**
- `pipeline_runs` rows are inserted directly as `RUNNING` (never `PENDING`)
- `stage_runs` and `job_runs` are pre-created as `PENDING` before execution begins, so the full plan is immediately visible in reports
- Skipped jobs transition directly from `PENDING` to `FAILED`, bypassing `RUNNING`

### Database Schema

The schema is managed by Flyway migration `V1__init_schema.sql`.

```sql
-- ENUM: execution_status
CREATE TYPE execution_status AS ENUM (
    'PENDING',
    'RUNNING',
    'SUCCESS',
    'FAILED'
);


-- TABLE: pipelines
-- One row per (repo + pipeline name). repo_id is SHA-256 of git_repo URL.
CREATE TABLE pipelines
(
    id            BIGSERIAL PRIMARY KEY,
    repo_id       VARCHAR(64)   NOT NULL,
    pipeline_name VARCHAR(255)  NOT NULL,
    git_repo      VARCHAR(1024) NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_repo_pipeline UNIQUE (repo_id, pipeline_name)
);

CREATE INDEX idx_pipelines_repo_id ON pipelines (repo_id);
CREATE INDEX idx_pipelines_pipeline_name ON pipelines (pipeline_name);


-- TABLE: pipeline_runs
-- One row per pipeline execution. run_no auto-incremented per pipeline by trigger.
CREATE TABLE pipeline_runs
(
    id          BIGSERIAL PRIMARY KEY,
    pipeline_id BIGINT           NOT NULL
        REFERENCES pipelines (id) ON DELETE CASCADE,
    run_no      INTEGER          NOT NULL,
    status      execution_status NOT NULL DEFAULT 'RUNNING',
    git_branch  VARCHAR(255)     NOT NULL,
    git_hash    VARCHAR(40)      NOT NULL,
    start_time  TIMESTAMPTZ      NOT NULL,
    end_time    TIMESTAMPTZ,
    created_at  TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ      NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_pipeline_run_no UNIQUE (pipeline_id, run_no),

    CONSTRAINT chk_pipeline_end_after_start
        CHECK (end_time IS NULL OR end_time >= start_time)
);

CREATE INDEX idx_pipeline_runs_pipeline_id ON pipeline_runs (pipeline_id);
CREATE INDEX idx_pipeline_runs_status ON pipeline_runs (status);
CREATE INDEX idx_pipeline_runs_start_time ON pipeline_runs (start_time DESC);
CREATE INDEX idx_pipeline_runs_git_hash ON pipeline_runs (git_hash);


-- TRIGGER: auto-increment run_no per pipeline_id (with row-level lock to prevent races)
CREATE
OR REPLACE FUNCTION trg_pipeline_runs_set_run_no()
    RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    -- Lock the latest row for this pipeline to prevent race conditions
    PERFORM
id
    FROM    pipeline_runs
    WHERE   pipeline_id = NEW.pipeline_id
    ORDER BY run_no DESC
    LIMIT 1
        FOR
UPDATE;

SELECT COALESCE(MAX(run_no), 0) + 1
INTO NEW.run_no
FROM pipeline_runs
WHERE pipeline_id = NEW.pipeline_id;

RETURN NEW;
END;
$$;

CREATE TRIGGER set_pipeline_run_no
    BEFORE INSERT
    ON pipeline_runs
    FOR EACH ROW EXECUTE FUNCTION trg_pipeline_runs_set_run_no();

-- TABLE: stage_runs
-- One row per stage within a pipeline run.
CREATE TABLE stage_runs
(
    id              BIGSERIAL PRIMARY KEY,
    pipeline_run_id BIGINT           NOT NULL
        REFERENCES pipeline_runs (id) ON DELETE CASCADE,
    stage_name      VARCHAR(255)     NOT NULL,
    status          execution_status NOT NULL DEFAULT 'RUNNING',
    start_time      TIMESTAMPTZ      NOT NULL,
    end_time        TIMESTAMPTZ,
    created_at      TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ      NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_stage_end_after_start
        CHECK (end_time IS NULL OR end_time >= start_time)
);

CREATE INDEX idx_stage_runs_pipeline_run_id ON stage_runs (pipeline_run_id);
CREATE INDEX idx_stage_runs_status ON stage_runs (status);
CREATE INDEX idx_stage_runs_name ON stage_runs (stage_name);

-- TABLE: job_runs
-- One row per job within a stage run.
CREATE TABLE job_runs
(
    id           BIGSERIAL PRIMARY KEY,
    stage_run_id BIGINT           NOT NULL
        REFERENCES stage_runs (id) ON DELETE CASCADE,
    job_name     VARCHAR(255)     NOT NULL,
    status       execution_status NOT NULL DEFAULT 'RUNNING',
    start_time   TIMESTAMPTZ      NOT NULL,
    end_time     TIMESTAMPTZ,
    created_at   TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ      NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_job_end_after_start
        CHECK (end_time IS NULL OR end_time >= start_time)
);

CREATE INDEX idx_job_runs_stage_run_id ON job_runs (stage_run_id);
CREATE INDEX idx_job_runs_status ON job_runs (status);
CREATE INDEX idx_job_runs_name ON job_runs (job_name);


-- TRIGGER: auto-update updated_at on every UPDATE (shared function across all tables)
CREATE
OR REPLACE FUNCTION trg_set_updated_at()
    RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at
= NOW();
RETURN NEW;
END;
$$;

CREATE TRIGGER set_updated_at_pipelines
    BEFORE UPDATE
    ON pipelines
    FOR EACH ROW EXECUTE FUNCTION trg_set_updated_at();

CREATE TRIGGER set_updated_at_pipeline_runs
    BEFORE UPDATE
    ON pipeline_runs
    FOR EACH ROW EXECUTE FUNCTION trg_set_updated_at();

CREATE TRIGGER set_updated_at_stage_runs
    BEFORE UPDATE
    ON stage_runs
    FOR EACH ROW EXECUTE FUNCTION trg_set_updated_at();

CREATE TRIGGER set_updated_at_job_runs
    BEFORE UPDATE
    ON job_runs
    FOR EACH ROW EXECUTE FUNCTION trg_set_updated_at();
```

---

## Key Workflows

### File Access Patterns Summary

The system uses three distinct file access patterns:

| Operation | Component | Access Method | Files Used | Purpose |
|-----------|-----------|---------------|------------|---------|
| `verify` | CLI | Direct filesystem + pipeline-lib (local) | Local `.pipelines/*.yaml` | Fast validation, works offline, no network call |
| `dryrun` | CLI | Direct filesystem + pipeline-lib (local) | Local `.pipelines/*.yaml` | Show execution plan, no execution, no network call |
| `run` (validation) | CLI | Git commands | Check branch/commit only | Ensure correct Git state |
| `run` (execution) | Execution Service via API Gateway | JGit API | `git show HEAD:path` | Execute committed versions only |
| `report` | CLI via API Gateway | HTTP → Report Service | DB records | Query execution history |

**Key Principles:**
1. **CLI validation operations** (`verify`, `dryrun`) call pipeline-lib directly — no network calls
2. **CLI run/report** go through the API Gateway
3. **Execution Service** always reads committed versions via Git
4. **Uncommitted changes** are never executed, ensuring reproducibility

---

### 1. Verify Configuration (Local Operation)

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant PipelineLib as pipeline-lib
    participant FS as Local Filesystem

    User->>CLI: cicd verify .pipelines/

    Note over CLI: Local operation - no network calls
    CLI->>FS: List YAML files
    FS-->>CLI: File list

    loop For each file
        CLI->>FS: Read file content
        FS-->>CLI: YAML content
        CLI->>PipelineLib: Parse and validate
        PipelineLib-->>CLI: ValidationResult
    end

    CLI->>CLI: Check uniqueness across files

    alt All Valid
        CLI-->>User: All configurations valid
    else Has Errors
        CLI-->>User: Validation errors with details
    end
```

**Key Points:**
- Completely local operation — calls pipeline-lib directly, no network calls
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
    participant PipelineLib as pipeline-lib
    participant FS as Local Filesystem

    User->>CLI: cicd dryrun .pipelines/default.yaml

    Note over CLI: Local operation - no network calls
    CLI->>FS: Read file
    FS-->>CLI: YAML content

    CLI->>PipelineLib: Parse and validate
    PipelineLib-->>CLI: PipelineConfig

    CLI->>PipelineLib: Generate execution plan
    PipelineLib-->>CLI: ExecutionPlan

    CLI->>CLI: Format as YAML

    CLI-->>User: Display execution plan
```

**Key Points:**
- Completely local operation — calls pipeline-lib directly, no network calls
- Shows execution order
- No actual execution
- Works offline

---

### 3. Run Pipeline (Remote Operation via API Gateway)

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant PipelineLib as pipeline-lib<br/>(Shared Library)
    participant Gateway as API Gateway<br/>:8080
    participant ExecService as Execution Service<br/>:8081
    participant Queue as Task Queue<br/>(Redis :6379)
    participant Worker as Worker<br/>(Inside Exec Service)
    participant DB as PostgreSQL<br/>:5432

    User->>CLI: cicd run --name default

    Note over CLI,PipelineLib: CLI validates locally (optional)
    CLI->>PipelineLib: validate (if needed)
    PipelineLib-->>CLI: validation result

    CLI->>Gateway: POST /api/v1/pipelines/execute
    Gateway->>ExecService: POST /api/v1/executions

    Note over ExecService: Generate run ID
    ExecService->>PipelineLib: Parse & validate config
    PipelineLib-->>ExecService: PipelineConfig
    ExecService->>Queue: Publish ExecutionTask
    ExecService->>DB: INSERT pipeline_run, stage_run, job_run (PENDING)
    DB-->>ExecService: Created records
    ExecService-->>Gateway: Execution response
    Gateway-->>CLI: Pipeline submitted
    CLI-->>User: Run started: runId=123

    Note over Queue,Worker: Background processing
    Queue-->>Worker: Consume ExecutionTask

    loop For each stage
        Worker->>DB: UPDATE stage status = RUNNING

        par For each job
            Worker->>DB: UPDATE job status = RUNNING
            Note over Worker: Execute job in Docker
            Worker->>DB: UPDATE job status = SUCCESS/FAILED
        end

        Worker->>DB: UPDATE stage status = SUCCESS/FAILED
    end

    Worker->>DB: UPDATE pipeline status = SUCCESS/FAILED
    Worker->>Queue: Acknowledge task
```

**Key Points:**
- **Remote operation**: Goes through API Gateway
- **Non-blocking API**: Returns immediately with run ID
- **Layered architecture**: Controller → Service Layer → Repository Layer → Database
- **Service Layer publishes**: PipelineExecutionService handles task publishing
- **External Queue**: Redis/RabbitMQ decouples API from execution
- **Worker inside Exec Service**: Worker uses Service Layer which uses Repository Layer
- **Repository Layer**: Exclusive access to database via Spring Data JPA
- **Fast updates**: Each database write takes less than 1ms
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

### 4. Check Execution Status (Remote Operation via API Gateway)

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Gateway as API Gateway<br/>:8080
    participant Report as Report Service<br/>:8082
    participant DB as PostgreSQL<br/>:5432

    User->>CLI: cicd report --pipeline default --run 123
    CLI->>Gateway: GET /api/v1/pipelines/reports?pipeline=default&run=123
    Gateway->>Report: GET /api/v1/report/pipelines/default/runs/123

    Report->>DB: SELECT pipeline_run<br/>JOIN stage_runs<br/>JOIN job_runs
    DB-->>Report: Execution data

    Report->>Report: Build report
    Report-->>Gateway: Report (JSON)
    Gateway-->>CLI: Report (JSON)
    CLI-->>User: Display current status
```

**Key Points:**
- **Remote operation**: Goes through API Gateway to Report Service
- Can query at any time during execution
- Shows real-time status (PENDING/RUNNING/SUCCESS/FAILED)
- Shows timing information

---

### 5. Generate Report (Remote Operation via API Gateway)

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Gateway as API Gateway<br/>:8080
    participant Report as Report Service<br/>:8083
    participant DB as PostgreSQL<br/>:5432

    User->>CLI: cicd report --pipeline default
    CLI->>Gateway: GET /api/v1/pipelines/reports?pipeline=default
    Gateway->>Report: GET /api/v1/report/pipelines/default

    Report->>DB: SELECT FROM pipeline_runs<br/>WHERE pipeline_name='default'
    DB-->>Report: List of runs

    Report->>Report: Format response
    Report-->>Gateway: Report (JSON)
    Gateway-->>CLI: Report (JSON)
    CLI-->>User: Display all runs
```

---

## Configuration Validation

### Validation Architecture

Configuration validation is handled by the **pipeline-lib** module - an **external shared library** that is used by both CLI and Execution Service.

**Important:** The `pipeline-lib` is a **standalone shared library** developed as part of this project, packaged as an independent JAR module with no dependencies on other system components.

```
pipeline-lib (External Shared Library JAR)
├── PipelineService: Main validation service interface
├── YamlParser: Parse YAML files into domain objects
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
│      CLI        │────────>│  pipeline-lib JAR       │
│  (local only)   │         │  (Shared Library)       │
└─────────────────┘         │                         │
                            │  - PipelineService      │
┌─────────────────┐         │  - YamlParser           │
│ Execution       │────────>│  - CycleDetector        │
│ Service         │         │  - ExecutionPlanGen     │
└─────────────────┘         └─────────────────────────┘
```

**Usage:**
- **CLI**: Calls pipeline-lib directly for `verify` and `dryrun` commands (local validation, no network)
- **Execution Service**: Uses pipeline-lib for runtime validation before execution
- Both components use the exact same validation logic, ensuring consistency

**Packaging:**
- Built as a separate Gradle subproject (`pipeline-lib`)
- Compiled into a standalone JAR (no Spring Boot, no external dependencies)
- Published to Maven Central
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

## Deployment Models

### Phase 1: Local Development

```bash
# Start infrastructure
docker-compose up -d

# Start services
./gradlew :api-gateway:bootRun &        # Port 8080
./gradlew :execution-service:bootRun &  # Port 8081
./gradlew :report-service:bootRun &     # Port 8082

# Use CLI
java -jar cli/build/libs/cicd.jar verify .pipelines/
java -jar cli/build/libs/cicd.jar run --name default
java -jar cli/build/libs/cicd.jar report --pipeline default --run 1
```

**Service URLs (Phase 1):**
- API Gateway: `http://localhost:8080`
- Execution Service: `http://localhost:8081`
- Report Service: `http://localhost:8082`

**docker-compose.yml:**
```yaml
services:
  postgres:
    image: postgres:17
    ports:
      - "5432:5432"
    environment:
      POSTGRES_DB: cicd
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: cicd
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U postgres -d cicd"]
      interval: 10s
      timeout: 5s
      retries: 5

  redis:
    image: redis:7-alpine
    ports:
      - "6379:6379"
    volumes:
      - redis_data:/data
    healthcheck:
      test: ["CMD", "redis-cli", "ping"]
      interval: 5s
      retries: 5

  rabbitmq:
    image: rabbitmq:3-management
    ports:
      - "5672:5672"
      - "15672:15672"
    environment:
      RABBITMQ_DEFAULT_USER: guest
      RABBITMQ_DEFAULT_PASS: guest
    healthcheck:
      test: ["CMD", "rabbitmq-diagnostics", "ping"]
      interval: 10s
      retries: 5

  api-gateway:
    build:
      context: .
      dockerfile: api-gateway/Dockerfile
    ports:
      - "8080:8080"
    environment:
      - SERVICES_EXECUTION_URL=http://execution-service:8081
      - SERVICES_REPORT_URL=http://report-service:8082
    depends_on:
      - execution-service
      - report-service

  execution-service:
    build:
      context: .
      dockerfile: execution-service/Dockerfile
    ports:
      - "8081:8081"
      - DB_PORT=5432
      - DB_NAME=cicd
      - DB_USER=postgres
      - DB_PASSWORD=cicd
      - RABBITMQ_HOST=rabbitmq
      - REDIS_HOST=redis
    volumes:
      - /var/run/docker.sock:/var/run/docker.sock
    depends_on:
      postgres:
        condition: service_healthy

  report-service:
    build:
      context: .
      dockerfile: report-service/Dockerfile
    ports:
      - "8082:8082"
    environment:
      - SPRING_R2DBC_URL=r2dbc:postgresql://postgres:5432/cicd
      - SPRING_R2DBC_USERNAME=postgres
      - SPRING_R2DBC_PASSWORD=cicd
    depends_on:
      postgres:
        condition: service_healthy

volumes:
  redis_data:
  rabbitmq_data:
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
Load Balancer (API Gateway :443)
    ↓
Execution Service Instance 1 :8081  ─┐
Execution Service Instance 2 :8081  ─┼─→ Redis Queue (Shared)
Execution Service Instance 3 :8081  ─┘
    ↓
PostgreSQL (Shared)
    ↓
Report Service :8082 (Read Replicas)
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
- **Better performance**: No HTTP overhead for database operations
- **Simpler code**: Direct JPA instead of HTTP clients
- **ACID guarantees**: Database transactions ensure consistency
- **Immediate consistency**: No eventual consistency concerns
- **Easier to implement**: Standard Spring Data JPA patterns
- **Better debugging**: Database logs show all operations
- **Appropriate for project scale**: Handles hundreds of concurrent pipelines

**What this means:**
```
Worker Thread → JPA Repository → PostgreSQL
                ↑
                Direct method call
                ~0.5ms latency
```

**Trade-offs:**
- **Coupled schema**: Both services must agree on database structure
- **Coordinated deployment**: Schema changes need careful migration
- **Shared connection pool**: Services compete for database connections

**When this is appropriate:**
- Services are tightly coupled (execution and reporting)
- Data model is stable
- Scale is moderate (not millions of transactions/second)
- Team owns both services
- Simplicity is valued over pure microservice isolation

**When to reconsider:**
- Need independent schema evolution
- Services owned by different teams
- Extreme scale requirements
- Need event sourcing or audit trail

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
- **Clear layering**: Controller → Service → Repository (standard pattern)
- **Dependency injection**: All components injected via @Autowired
- **Zero latency**: Direct method calls within same JVM (no serialization, no network)
- **Single deployment**: One JAR file contains everything
- **Simpler testing**: Test each layer independently with mocks
- **No duplication**: All service logic in one place
- **Easy debugging**: Single application to attach debugger
- **Scalability**: Multiple instances can consume from same queue
- **Reliability**: Persistent queue survives restarts

---

### Summary of Design Choices

**What We Keep:**
- Async pipeline execution (necessary, pipelines take minutes to hours)
- Background worker threads (necessary for non-blocking API)
- Microservices architecture (good for learning and scalability)
- REST API communication (simple, well-understood)
- **Layered architecture** (Controller → Service → Repository → Database)
- **Repository Layer** (exclusive database access, clean separation)
- **Shared validation library** (pipeline-lib used by CLI and Execution Service)
- Worker as internal component (code sharing, simplicity)
- **External Task Queue** (persistence, reliability, distribution)
- **Shared database** (performance, simplicity, ACID guarantees)

**What We Avoid:**
- Separate Worker service (code duplication, deployment complexity)
- HTTP calls for database writes (unnecessary overhead)
- Event-driven database updates (adds complexity without clear benefit)
- Service-owned databases (inappropriate for tightly coupled services)

**Critical Architecture Rules:**

1. **Database Access**:
    - Execution Service: Write access (INSERT/UPDATE)
    - Report Service: Read-only access (SELECT)
    - Both services share same PostgreSQL instance
    - Use database users with appropriate permissions

2. **Service Communication**:
    - CLI → verify/dryrun: Direct pipeline-lib call (no network)
    - CLI → run/report: HTTP REST API via API Gateway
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
4. **pipeline-lib**: Shared library for validation logic (used by CLI and Execution Service)

**When You'd Need More Complex Architecture:**
- Thousands of pipelines per second
- Services owned by different teams
- Need for event sourcing and replay
- Extreme requirements for service independence

For this project and learning purposes, this design provides the right balance of simplicity, reliability, and scalability while teaching key microservices concepts.

---

## References

- [Spring Boot Documentation](https://spring.io/projects/spring-boot)
- [Spring Boot WebFlux](https://docs.spring.io/spring-framework/reference/web/webflux.html)
- [Spring Data JPA](https://spring.io/projects/spring-data-jpa)
- [Spring Data R2DBC](https://spring.io/projects/spring-data-r2dbc)
- [Gradle Multi-Project Builds](https://docs.gradle.org/current/userguide/multi_project_builds.html)
- [Docker Java Client](https://github.com/docker-java/docker-java)
- [JGit Documentation](https://www.eclipse.org/jgit/)
- [Picocli Documentation](https://picocli.info/)
- [Redis Documentation](https://redis.io/docs/)
- [RabbitMQ Documentation](https://www.rabbitmq.com/documentation.html)
- [PostgreSQL Documentation](https://www.postgresql.org/docs/)
- [Spring Data JPA Guide](https://spring.io/guides/gs/accessing-data-jpa/)