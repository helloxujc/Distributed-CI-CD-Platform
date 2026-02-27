# Beta Release

## Features Implemented

- Pipeline YAML validation (`cicd verify`) with multi-error collection
- Structured validation error messages with file name, line, and column positions
- Execution plan preview (`cicd dryrun`) showing job ordering respecting `needs` dependencies
- Pipeline execution in Docker containers (`cicd run`)
- Fail-fast behavior on job failure — remaining jobs are skipped
- Branch and commit enforcement for `cicd run`
- Execution history reporting (`cicd report`) at pipeline, run, stage, and job granularity
- API Gateway routing to Execution Service and Report Service
- PostgreSQL-backed execution persistence

---

## Implementation Limitations

**Sequential-only execution.** Jobs within a stage execute one at a time. Parallel job execution is not supported.

**Phase 1 deployment only.** All services run on localhost on fixed ports. There is no cloud or remote deployment support in this release.

**Branch/commit switching not supported.** The `--branch` and `--commit` flags validate that the current local Git state matches the requested values. The CLI does not switch branches or check out commits automatically — the correct branch must already be checked out before running.

**No authentication or access control.** All API endpoints are open. There is no user authentication, API key validation, or role-based access control.

**No pipeline cancellation or retry.** There is no mechanism to cancel a running pipeline or automatically retry failed jobs.

**No pipeline triggers.** Pipelines can only be started manually via the CLI. Webhook-based triggers, scheduled runs, and event-driven execution are not supported.

**Report output is YAML format only.** No other output formats (JSON, table, HTML) are supported.

**Docker must be pre-installed.** The system executes jobs inside Docker containers but does not manage Docker installation or configuration. Docker must be installed and running on the host before using `cicd run`.

**YAML validation limitations.** Colons followed by spaces inside unquoted scalar values (e.g. `key: value: extra`) are not detected by the validator and will cause silent parse failures. Invalid shell syntax inside `script` fields is also not validated at parse time and will only surface as a runtime error during execution.

**Git validation is CLI-only.** Branch and commit enforcement is performed by the CLI before the request is forwarded to the API Gateway. If the API Gateway is called directly, bypassing the CLI, no Git state validation occurs and the request will be processed regardless of the actual repository state.

---

## Installation — For Developers

### Prerequisites

- Git
- Java 21 (JDK)
- Docker Engine

### Install Git on Ubuntu 24.04

```bash
sudo apt update
sudo apt install -y git
git --version
```

### Install Java 21 on Ubuntu 24.04

```bash
sudo apt install -y wget apt-transport-https
wget -qO - https://packages.adoptium.net/artifactory/api/gpg/key/public | sudo tee /etc/apt/trusted.gpg.d/adoptium.asc
echo "deb https://packages.adoptium.net/artifactory/deb $(lsb_release -cs) main" | sudo tee /etc/apt/sources.list.d/adoptium.list
sudo apt update
sudo apt install -y temurin-21-jdk
java -version
```

### Install Docker on Ubuntu 24.04

```bash
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker $USER
newgrp docker
```

### Clone the Repository

```bash
git clone https://github.com/CS7580-SEA-SP26/c-team.git
cd c-team
```

### Start Infrastructure and Services

**Option A — Docker Compose (recommended)**

All services are started with a single command:

```bash
docker compose up -d

# API Gateway:        `Port 8080`  ← CLI connects here
# Execution Service:  `Port 8081`
# PostgreSQL:         `Port 5432`
# RabbitMQ:           `Port 5672`  (Management UI: `Port 15672`)
# Redis:              `Port 6379`
```

Wait about 30 seconds for all services to become healthy, then verify:

```bash
docker compose ps
```

All services should show `running` or `healthy`.

**Option B — Gradle bootRun**

Build all modules first:

```bash
./gradlew build
```

Start infrastructure first, then each service manually:

```bash
# Start PostgreSQL (Port 5432), RabbitMQ (Port 5672), Redis (Port 6379)
docker compose up -d postgres rabbitmq redis

# In separate terminals, start each service
./gradlew :execution-service:bootRun    # Port 8081
./gradlew :report-service:bootRun       # Port 8082
./gradlew :api-gateway:bootRun          # Port 8080
```

### Install the CLI

Build the CLI fat JAR:

```bash
./gradlew :cli:shadowJar
```

Add an alias to your shell profile:

```bash
echo 'alias cicd="java -jar $(pwd)/cli/build/libs/cicd.jar"' >> ~/.bashrc
source ~/.bashrc
```

### Verify Services Are Running

```bash
curl http://localhost:8080/api/v1/pipelines/health
curl http://localhost:8081/actuator/health
curl http://localhost:8082/api/v1/report/health
```

All three should return a `200 OK` response.

---

## Verifying the Installation

Run these commands in order to confirm all components are installed and communicating correctly:

```bash
# 1. Confirm services are healthy
curl http://localhost:8080/api/v1/pipelines/health
curl http://localhost:8081/actuator/health
curl http://localhost:8082/api/v1/report/health

# 2. Confirm CLI is installed
cicd --help

# 3. Confirm Docker is accessible for job execution
docker ps
```

---

## Example Walkthroughs

The following examples use the public demo repository:

> **Demo repo:** `<demo-repo-url>`

This repository contains working source code with tests and four example pipelines under `.pipelines/`.

Clone it before running the examples:

```bash
git clone <demo-repo-url>
cd <demo-repo-dir>
```

---

### Example 1 — Validate a Pipeline Configuration

```bash
cicd verify .pipelines/success.yaml
```

Expected output:
```
OK: .pipelines/success.yaml
```

---

### Example 2 — Validate a Pipeline with Errors

```bash
cicd verify .pipelines/invalid.yaml
```

Expected output (validation errors with file positions):
```
.pipelines/invalid.yaml:5:9: ERROR, Wrong type for 'pipeline.name'. Expected String, got integer
.pipelines/invalid.yaml:12:5: ERROR, Job 'deploy' references non-existent stage 'production'
```

---

### Example 3 — Preview Execution Order (Dry Run)

```bash
cicd dryrun .pipelines/success.yaml
```

Expected output (YAML execution plan showing stage and job order):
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
```

---

### Example 4 — Run a Pipeline That Succeeds

```bash
cicd run --name success
```

Expected output:
```
Pipeline completed successfully. All 3 jobs passed.
Run #1
```

---

### Example 5 — Run a Pipeline That Fails

```bash
cicd run --name failing-tests
```

Expected output:
```
Pipeline failed at job 'test'
Run #1
```

The `test` job exits with a non-zero code. All subsequent jobs are skipped.

---

### Example 6 — View Execution History

```bash
# List all runs for a pipeline
cicd report --pipeline success

# View details of a specific run
cicd report --pipeline success --run 1

# View a specific stage
cicd report --pipeline success --run 1 --stage build

# View a specific job
cicd report --pipeline success --run 1 --stage build --job compile
```

---

### Example 7 — Branch Enforcement

```bash
# Attempt to run a pipeline specifying the wrong branch
cicd run --name success --branch feature-x
```

Expected output (if current branch is `main`):
```
ERROR: Branch mismatch — requested 'feature-x' but current branch is 'main'
```