# User Guide — Non-Developer Installation and Usage

This guide is for evaluators who want to run the CI/CD system on Ubuntu 24.04.
You do **not** need to know how to program. No Java, Python, or other language runtimes are required.

The only software you need to install is **Git** and **Docker**.

---

## Step 1 — Install Git

Open a terminal and run:

```bash
sudo apt update
sudo apt install -y git
git --version
```

You should see a version number printed, for example `git version 2.43.0`.

---

## Step 2 — Install Docker

Install Curl and Docker:
```bash
sudo apt update
sudo apt install -y ca-certificates curl gnupg
curl -fsSL https://get.docker.com | sh
sudo usermod -aG docker $USER && newgrp docker
```

Verify Docker is working:

```bash
docker --version
```

You should see something like `Docker version 26.1.3`.

---

## Step 3 — Start the System

Download the `docker-compose.yml` file:

```bash
curl -fsSL https://raw.githubusercontent.com/CS7580-SEA-SP26/c-team/main/docker-compose.yml -o docker-compose.yml
```

Start all services:

```bash
docker compose up -d
```

Docker will automatically download all required components and start them in the background.
Wait about 30 seconds, then check that everything is running:

```bash
docker compose ps
```

Every service listed should show a status of `running` or `healthy`.

---

## Step 4 — Install the CLI

The CLI (`cicd`) is the tool you use to run pipelines. Download it from the latest release:

```bash
curl -fsSL https://github.com/CS7580-SEA-SP26/c-team/releases/latest/download/cicd-linux-x64.tar.gz -o cicd-linux-x64.tar.gz
tar -xzf cicd-linux-x64.tar.gz
sudo mv cicd-linux-x64 /opt/cicd
echo 'export PATH="/opt/cicd:$PATH"' >> ~/.bashrc
source ~/.bashrc
```

Verify the CLI is installed:

```bash
cicd --help
```

You should see a list of available commands printed.

---

## Step 5 — Verify the Installation

Run these three commands to confirm that all services are reachable and the CLI can communicate with them:

```bash
curl http://localhost:8080/api/v1/pipelines/health
curl http://localhost:8081/actuator/health
curl http://localhost:8082/api/v1/report/health
```

Each command should return a response containing `"status":"UP"` or `200 OK`.

```bash
cicd --help
docker ps
```

If all of the above succeed, your installation is complete.

---

## Step 6 — Run Examples

The examples below use a public demo repository that contains working code and pre-configured pipelines.

### Clone the demo repository

```bash
git clone https://github.com/CS7580-SEA-SP26/c-team.git
cd c-team
```

---

### Example 1 — Validate a pipeline configuration

Check that a pipeline file is correctly written:

```bash
cicd verify .pipelines/valid-pipeline.yaml
```

Expected output:
```
OK: .pipelines/valid-pipeline.yaml
```

---

### Example 2 — Validate a pipeline that has errors

```bash
cicd verify .pipelines/name-of-wrong-type.yaml
```

Expected output (the system reports exactly what is wrong and where):
```
.pipelines/name-of-wrong-type.yaml:8:1: ERROR, Job name '123' must be a String, not an integer
```

---

### Example 3 — Preview the execution order without running anything

```bash
cicd dryrun .pipelines/valid-pipeline.yaml
```

Expected output:
```yaml
build:
  compile:
    image: alpine:latest
    script:
      - echo "Compiling code"
test:
  unit-tests:
    image: alpine:latest
    script:
      - echo "Running unit tests"
  integration-tests:
    image: alpine:latest
    script:
      - echo "Running integration tests"
deploy:
  package-app:
    image: alpine:latest
    script:
      - echo "Packaging app"
  deploy-app:
    image: alpine:latest
    script:
      - echo "Deploying app"
```

---

### Example 4 — Run a pipeline that succeeds

```bash
cicd run --name good-pipeline
```

Expected output:
```
Pipeline completed successfully.
Run #1
```

---

### Example 5 — Run a pipeline that fails

```bash
cicd run --name failing-tests
```

Expected output:
```
Pipeline failed at job 'test'
Run #1
```

The failing job stops the pipeline. All remaining jobs are skipped automatically.

---

### Example 6 — View execution history

After running one or more pipelines, you can look up the results:

```bash
# All runs for a pipeline
cicd report --pipeline good-pipeline

# Details of a specific run
cicd report --pipeline good-pipeline --run 1

# Details of a specific stage within a run
cicd report --pipeline good-pipeline --run 1 --stage build

# Details of a specific job within a stage
cicd report --pipeline good-pipeline --run 1 --stage build --job compile
```

---

## Stopping the System

When you are done, stop all services with:

```bash
docker compose down
```

This shuts down all containers. Your past pipeline run history will be lost when the system is stopped.
