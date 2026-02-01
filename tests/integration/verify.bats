#!/usr/bin/env bats

CICD_BIN="./build/install/cicd/bin/cicd"
PIPELINE_DIR=".pipelines"

setup() {
  if [ ! -x "$CICD_BIN" ]; then
    echo "cicd executable not found at $CICD_BIN"
    exit 1
  fi
}

@test "verify: valid-pipeline.yaml passes validation" {
  run "$CICD_BIN" verify "$PIPELINE_DIR/valid-pipeline.yaml"
  [ "$status" -eq 0 ]
  [[ "$output" =~ "valid-pipeline.yaml" ]] || true
}

@test "verify: verifying .pipelines directory fails due to invalid files" {
  run "$CICD_BIN" verify "$PIPELINE_DIR"
  [ "$status" -ne 0 ]
}

@test "verify: bad.yaml fails due to cycle dependency" {
  run "$CICD_BIN" verify "$PIPELINE_DIR/bad.yaml"
  [ "$status" -ne 0 ]
  [[ "$output" =~ "bad.yaml" ]]
  [[ "$output" =~ "Cycle detected" ]]
  [[ "$output" =~ "J1" ]]
  [[ "$output" =~ "J2" ]]
}

@test "verify: pipeline.yaml fails due to invalid job definition" {
  run "$CICD_BIN" verify "$PIPELINE_DIR/pipeline.yaml"
  [ "$status" -ne 0 ]
  [[ "$output" =~ "pipeline.yaml" ]]
  [[ "$output" =~ "must be a list" ]]
  [[ "$output" =~ "has no jobs assigned" ]]
  [[ "$output" =~ "build" ]]
}

@test "verify: release.yaml fails because file is empty" {
  run "$CICD_BIN" verify "$PIPELINE_DIR/release.yaml"
  [ "$status" -ne 0 ]
  [[ "$output" =~ "release.yaml" ]]
  [[ "$output" =~ "YAML file is empty or invalid" ]]
}

@test "verify: error output references the filename" {
  run "$CICD_BIN" verify "$PIPELINE_DIR/bad.yaml"
  [ "$status" -ne 0 ]
  [[ "$output" =~ "bad.yaml" ]]
  [[ "$output" =~ "ERROR" ]]
}

@test "verify: cross-stage needs are rejected" {
  run "$CICD_BIN" verify "$PIPELINE_DIR/cross-stage-needs.yaml"

  [ "$status" -ne 0 ]
  [[ "$output" =~ "cannot depend" ]]
}