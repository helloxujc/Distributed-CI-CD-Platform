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

This document describes the design and architecture of a custom CI/CD system built with a **microservices architecture
**. The system enables developers to run pipeline configurations locally and remotely, supporting YAML-based pipeline
definitions, Docker container execution, and comprehensive reporting capabilities.

### Design Goals

- **Local-first execution**: Enable developers to run pipelines on their local machines
- **Git-native**: All configuration resides in the repository
- **Docker-based**: Jobs run in isolated Docker containers
- **Microservices architecture**: Scalable, independent services from day one
- **Flexible reporting**: Track and query pipeline execution history
- **Phase-based development**: Support both local and remote execution

### Architecture Philosophy

This system uses a **microservices architecture** where:

- Each service has a single, well-defined responsibility
- Services communicate via REST APIs (with optional gRPC/messaging)
- Services can be scaled independently
- Services can be developed and deployed independently

**Development Phases:**

- **Phase 1**: All microservices run locally (localhost, different ports)
- **Phase 2**: All microservices run remotely (cloud/server, same architecture)

## Architecture Overview

### Phase 1: Local Microservices

All services run on the developer's machine, each on different ports.

```mermaid
graph TB
    subgraph "Developer Machine - localhost"
        CLI[CLI<br/>cicd command]
        Gateway[API Gateway<br/>:8080]
        
        subgraph "Microservices"
            Config[Config Service<br/>:8081]
            Exec[Execution Service<br/>:8082]
            Report[Report Service<br/>:8083]
        end
        
        subgraph "Infrastructure"
            DB[(PostgreSQL<br/>:5432)]
            Docker[Docker Engine]
            Git[Git Repository]
        end
        
        CLI -->|HTTP| Gateway
        Gateway -->|Route /verify, /dryrun| Config
        Gateway -->|Route /run| Exec
        Gateway -->|Route /report| Report
        
        Config -->|Read configs| Git
        Exec -->|Get config| Config
        Exec -->|Run jobs| Docker
        Exec -->|Log results| Report
        Report -->|Store/Query| DB
    end
    
    style Gateway fill:#e1f5ff
    style Config fill:#ffe1e1
    style Exec fill:#ffe1f5
    style Report fill:#e1ffe1
    style DB fill:#d4f1f4
```

**Key Characteristics:**

- ✅ Full microservices architecture
- ✅ All services on localhost (different ports)
- ✅ Easy debugging (attach to any service)
- ✅ Fast development cycle
- ✅ No cloud/remote infrastructure needed

### Phase 2: Remote Microservices

Same architecture, deployed to remote infrastructure.

```mermaid
graph TB
    subgraph "Developer Machine"
        CLI[CLI<br/>cicd command]
    end
    
    subgraph "Remote Server / Cloud"
        Gateway[API Gateway<br/>:8080]
        
        subgraph "Microservices"
            Config[Config Service<br/>:8081]
            Exec[Execution Service<br/>:8082]
            Report[Report Service<br/>:8083]
        end
        
        subgraph "Infrastructure"
            DB[(PostgreSQL<br/>RDS/Cloud SQL)]
            Storage[(Object Storage<br/>S3/GCS)]
            Docker[Docker/K8s]
            Git[Git Repository]
        end
        
        Gateway -->|Route /verify, /dryrun| Config
        Gateway -->|Route /run| Exec
        Gateway -->|Route /report| Report
        
        Config -->|Read configs| Git
        Exec -->|Get config| Config
        Exec -->|Run jobs| Docker
        Exec -->|Log results| Report
        Exec -->|Store artifacts| Storage
        Report -->|Store/Query| DB
    end
    
    CLI -->|HTTPS| Gateway
    
    style Gateway fill:#e1f5ff
    style Config fill:#ffe1e1
    style Exec fill:#ffe1f5
    style Report fill:#e1ffe1
    style DB fill:#d4f1f4
```

**Key Characteristics:**

- ✅ Same architecture as Phase 1
- ✅ Deployed to cloud/remote servers
- ✅ Scalable infrastructure
- ✅ Production-ready monitoring
- ✅ Managed database and storage

**Important:** The architecture doesn't change between Phase 1 and Phase 2. Only the deployment location changes.

---

## System Components

### 1. CLI (Command Line Interface)

**Responsibility:** User-facing interface for all CI/CD operations

**Technology:** Java + Picocli

**Sub-commands:**

- `verify`: Validate pipeline configuration files
- `dryrun`: Parse and display execution plan
- `run`: Execute pipelines
- `report`: Query execution history

**Connection Points:**

- Phase 1: Talks to API Gateway at `http://localhost:8080`
- Phase 2: Talks to API Gateway at `https://cicd.example.com`

---

### 2. API Gateway

**Responsibility:** Single entry point for all client requests, routes to appropriate services

**Technology:** Spring Cloud Gateway or Kong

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
| `POST /api/verify`        | Config Service    | Validate configuration   |
| `POST /api/dryrun`        | Config Service    | Generate execution plan  |
| `GET /api/config/{name}`  | Config Service    | Get pipeline config      |
| `POST /api/run`           | Execution Service | Start pipeline execution |
| `GET /api/status/{runId}` | Execution Service | Check execution status   |
| `GET /api/report`         | Report Service    | Query execution history  |

---

### 3. Config Service

**Responsibility:** Parse and validate pipeline configurations

**Technology:** Spring Boot

**Port:** 8081

**Database:** None (stateless, reads from Git)

**Key Functions:**

- Parse YAML configuration files
- Validate pipeline schemas
- Detect dependency cycles
- Build execution plans
- Check configuration uniqueness

**Scaling Characteristics:**

- ✅ Stateless - can scale horizontally
- ✅ CPU-bound (YAML parsing, validation)
- ✅ Low memory footprint
- ✅ Can cache parsed configurations

---

### 4. Execution Service

**Responsibility:** Execute pipelines by running jobs in Docker containers

**Technology:** Spring Boot + Docker Java Client

**Port:** 8082

**Database:** None (calls Report Service for persistence)

**Key Functions:**

- Orchestrate pipeline execution
- Manage Docker container lifecycle
- Execute jobs in stages
- Handle job dependencies
- Stream execution logs
- Coordinate with Config and Report services

**Scaling Characteristics:**

- ✅ Stateless (state in Report Service)
- ✅ I/O-bound (Docker operations)
- ✅ High resource usage
- ✅ Can scale horizontally for parallel pipelines

---

### 5. Report Service

**Responsibility:** Persist and query pipeline execution history

**Technology:** Spring Boot + Spring Data JPA

**Port:** 8083

**Database:** PostgreSQL (owns the data)

**Key Functions:**

- Store pipeline execution records
- Store stage and job execution details
- Provide query APIs for reports
- Manage run numbers
- Generate execution reports

**Scaling Characteristics:**

- ✅ Stateful (owns database)
- ✅ Read-heavy workload
- ✅ Can use read replicas
- ✅ Consider caching for reports

---

## Data Model

### Entity Relationship Diagram

```mermaid
erDiagram
    PIPELINE ||--o{ PIPELINE_RUN : has
    PIPELINE_RUN ||--o{ STAGE_RUN : contains
    STAGE_RUN ||--o{ JOB_RUN : contains
    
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

### 1. Verify Configuration

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Gateway
    participant Config
    
    User->>CLI: cicd verify .pipelines/
    CLI->>Gateway: POST /api/verify
    Gateway->>Config: POST /api/config/verify
    
    Config->>Config: Parse YAML files
    Config->>Config: Validate schemas
    Config->>Config: Check cycles
    Config->>Config: Check uniqueness
    
    Config-->>Gateway: VerifyResult
    Gateway-->>CLI: VerifyResult
    
    alt All Valid
        CLI-->>User: ✓ All configurations valid
    else Has Errors
        CLI-->>User: ✗ Validation errors with details
    end
```

### 2. Run Pipeline

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Gateway
    participant Exec
    participant Config
    participant Docker
    participant Report
    
    User->>CLI: cicd run --name default
    CLI->>Gateway: POST /api/run
    Gateway->>Exec: POST /api/execution/run
    
    Exec->>Config: GET /api/config/pipeline/default
    Config-->>Exec: PipelineConfig
    
    Exec->>Report: POST /api/report/runs
    Report-->>Exec: runId
    
    loop For each stage
        Exec->>Report: POST /api/report/stages
        
        par For each job
            Exec->>Docker: Pull image & create container
            Docker->>Docker: Execute script
            Docker-->>Exec: exit_code, logs
            Exec->>Report: POST /api/report/jobs
        end
        
        Exec->>Report: PUT /api/report/stages/{id}
    end
    
    Exec->>Report: PUT /api/report/runs/{id}
    Exec-->>Gateway: PipelineRunResult
    Gateway-->>CLI: PipelineRunResult
    CLI-->>User: Pipeline execution complete
```

### 3. Generate Report

```mermaid
sequenceDiagram
    actor User
    participant CLI
    participant Gateway
    participant Report
    
    User->>CLI: cicd report --pipeline default --run 1
    CLI->>Gateway: GET /api/report?pipeline=default&run=1
    Gateway->>Report: GET /api/report/pipeline/default/run/1
    
    Report->>Report: Query pipeline_runs
    Report->>Report: Query stage_runs
    Report->>Report: Query job_runs
    Report->>Report: Format as YAML
    
    Report-->>Gateway: Report (YAML)
    Gateway-->>CLI: Report (YAML)
    CLI-->>User: Display report
```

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

---

## Java Implementation Guide

### Project Structure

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
├── api-gateway/                     # API Gateway Service
│   ├── src/main/java/
│   │   └── com/company/cicd/gateway/
│   │       ├── ApiGatewayApplication.java
│   │       └── config/
│   │           └── GatewayConfig.java
│   ├── src/main/resources/
│   │   └── application.yml
│   └── build.gradle
├── config-service/                  # Config Service
│   ├── src/main/java/
│   │   └── com/company/cicd/config/
│   │       ├── ConfigServiceApplication.java
│   │       ├── controller/
│   │       │   └── ConfigController.java
│   │       ├── service/
│   │       │   ├── ConfigParser.java
│   │       │   └── ConfigValidator.java
│   │       └── model/
│   ├── src/main/resources/
│   │   └── application.yml
│   └── build.gradle
├── execution-service/               # Execution Service
│   ├── src/main/java/
│   │   └── com/company/cicd/execution/
│   │       ├── ExecutionServiceApplication.java
│   │       ├── controller/
│   │       │   └── ExecutionController.java
│   │       ├── service/
│   │       │   └── PipelineOrchestrator.java
│   │       └── client/
│   │           ├── ConfigServiceClient.java
│   │           └── ReportServiceClient.java
│   ├── src/main/resources/
│   │   └── application.yml
│   └── build.gradle
├── report-service/                  # Report Service
│   ├── src/main/java/
│   │   └── com/company/cicd/report/
│   │       ├── ReportServiceApplication.java
│   │       ├── controller/
│   │       │   └── ReportController.java
│   │       ├── repository/
│   │       │   ├── PipelineRunRepository.java
│   │       │   ├── StageRunRepository.java
│   │       │   └── JobRunRepository.java
│   │       └── entity/
│   ├── src/main/resources/
│   │   └── application.yml
│   └── build.gradle
├── cli/                             # CLI Application
│   ├── src/main/java/
│   │   └── com/company/cicd/cli/
│   │       ├── CicdCli.java
│   │       └── commands/
│   ├── src/main/resources/
│   │   └── application.properties
│   └── build.gradle
└── domain/                          # Shared Domain Models
    ├── src/main/java/
    │   └── com/company/cicd/domain/
    │       ├── PipelineConfig.java
    │       ├── Job.java
    │       └── ...
    └── build.gradle
```

---

## References

- [Spring Boot Documentation](https://spring.io/projects/spring-boot)
- [Spring Cloud Gateway](https://spring.io/projects/spring-cloud-gateway)
- [Gradle Build Tool](https://gradle.org/)
- [Gradle Multi-Project Builds](https://docs.gradle.org/current/userguide/multi_project_builds.html)
- [Docker Java Client](https://github.com/docker-java/docker-java)
- [JGit Documentation](https://www.eclipse.org/jgit/)
- [Picocli Documentation](https://picocli.info/)
- [Kubernetes Documentation](https://kubernetes.io/docs/)
- [PostgreSQL Documentation](https://www.postgresql.org/docs/)

---