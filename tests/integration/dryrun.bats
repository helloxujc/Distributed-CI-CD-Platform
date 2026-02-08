#!/usr/bin/env bats

@test "dryrun exits 1 for missing file" {
  run ./build/install/cicd/bin/cicd dryrun .pipelines/missing.yaml
  [ "$status" -eq 1 ]
  [[ "$output" == *"ERROR"* ]]
}

@test "dryrun exits 0 for valid yaml" {
  mkdir -p .pipelines
  cat > .pipelines/min.yaml <<'EOF'
pipeline:
  name: demo
  description: demo
stages: [build]
compile:
  - stage: build
  - image: gradle:8.12-jdk21
  - script:
      - ./gradlew classes
EOF

  run ./build/install/cicd/bin/cicd dryrun .pipelines/min.yaml
  [ "$status" -eq 0 ]
  [[ "$output" == *"OK: dryrun validation succeeded"* ]]
}
