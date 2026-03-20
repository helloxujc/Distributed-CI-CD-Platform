# User Guide — Non-Developer Installation and Usage

This guide is for evaluators who want to run the CI/CD system on Ubuntu 24.04.
You do **not** need to know how to program. No Java, Python, or other language runtimes are required.

The only software you need to install is **Git** and **Docker**. If you want to run the system
on Kubernetes, install **kubectl** and **minikube** as well.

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

## Optional — Install Kubernetes Tools (kubectl + minikube)

If you plan to use Kubernetes, install kubectl and minikube:

```bash
# kubectl
curl -LO "https://dl.k8s.io/release/$(curl -L -s https://dl.k8s.io/release/stable.txt)/bin/linux/amd64/kubectl"
sudo install -o root -g root -m 0755 kubectl /usr/local/bin/kubectl
kubectl version --client

# minikube
curl -LO https://storage.googleapis.com/minikube/releases/latest/minikube-linux-amd64
sudo install minikube-linux-amd64 /usr/local/bin/minikube
minikube version
```

---

## Step 3 — Download the System Files

Download `docker-compose.yml` and the CLI from the latest GitHub release.

> **Note:** The steps below differ depending on whether the repository is public or private.
> Our repository is currently **private**, so use the **Private repository** steps.

---

### Public repository

```bash
# 1) Download docker-compose.yml
curl -L \
  "https://github.com/CS7580-SEA-SP26/c-team/releases/latest/download/docker-compose.yml" \
  -o docker-compose.yml

# 2) Download CLI
curl -L \
  "https://github.com/CS7580-SEA-SP26/c-team/releases/latest/download/cicd-linux-x64.tar.gz" \
  -o cicd-linux-x64.tar.gz
```

---

### Private repository

You need a GitHub personal access token with `repo` scope.
Replace `ghp_your_token_here` with your actual token:

```bash
export GITHUB_TOKEN="ghp_your_token_here"
OWNER="CS7580-SEA-SP26"
REPO="c-team"
CLI_ASSET="cicd-linux-x64.tar.gz"
COMPOSE_ASSET="docker-compose.yml"

# 1) Download docker-compose.yml
COMPOSE_ID=$(curl -s \
  -H "Authorization: Bearer $GITHUB_TOKEN" \
  -H "Accept: application/vnd.github+json" \
  "https://api.github.com/repos/$OWNER/$REPO/releases/latest" \
  | python3 -c "import sys,json; assets=json.load(sys.stdin)['assets']; print(next(a['id'] for a in assets if a['name'] == '$COMPOSE_ASSET'))")

curl -L \
  -H "Authorization: Bearer $GITHUB_TOKEN" \
  -H "Accept: application/octet-stream" \
  "https://api.github.com/repos/$OWNER/$REPO/releases/assets/$COMPOSE_ID" \
  -o docker-compose.yml

# 2) Download CLI
CLI_ID=$(curl -s \
  -H "Authorization: Bearer $GITHUB_TOKEN" \
  -H "Accept: application/vnd.github+json" \
  "https://api.github.com/repos/$OWNER/$REPO/releases/latest" \
  | python3 -c "import sys,json; assets=json.load(sys.stdin)['assets']; print(next(a['id'] for a in assets if a['name'] == '$CLI_ASSET'))")

curl -L \
  -H "Authorization: Bearer $GITHUB_TOKEN" \
  -H "Accept: application/octet-stream" \
  "https://api.github.com/repos/$OWNER/$REPO/releases/assets/$CLI_ID" \
  -o "$CLI_ASSET"
```

---

## Step 4 — Install the CLI

Extract and install the CLI you downloaded in the previous step:

```bash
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

## Step 5 — Start the Services

Start all services using the `docker-compose.yml` you downloaded:

```bash
docker compose up -d
```

Docker will automatically pull all required images and start them in the background.
Wait 30 seconds for everything to initialise, then check that every service is running:

```bash
sleep 30
docker compose ps
```

Every service listed should show a status of `running` or `healthy`.

---

## Step 6 — Verify the Installation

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

## Step 7 — Run Examples

Follow the **[Evaluator Guide](../README.md#evaluator-guide)** to run examples after installing 
the system.

---

## Kubernetes Usage (Minikube)

If you are running the services in Kubernetes instead of Docker Compose, start Minikube and
deploy the manifests:

```bash
minikube start
kubectl apply -R -f k8s/
kubectl get pods -w
```

Then use the helper script to keep the API Gateway reachable at a fixed local URL:

```bash
source k8s/port-forward-api-gateway.sh
```

This forwards `svc/api-gateway` to `localhost:8080` and sets
`CICD_GATEWAY_BASE_URL=http://localhost:8080` for your current shell.

If you publish multi-arch Docker images (amd64/arm64), Kubernetes can pull them directly
without any local image build step.

By default, `cicd run` uses the repository HTTPS remote URL. Use the optional `--local` flag to
force the local repository path instead.

---

## Stopping the System

When you are done, stop all services with:

```bash
docker compose down
```

This shuts down all containers. Your past pipeline run history will be lost when the system is stopped.

If you started services with Kubernetes, delete the resources instead:

```bash
kubectl delete -R -f k8s/
```
