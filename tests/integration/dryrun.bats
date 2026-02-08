#!/usr/bin/env bats

@test "dryrun exits 1 for missing file" {
  run ./build/install/cicd/bin/cicd dryrun .pipelines/missing.yaml
  [ "$status" -eq 1 ]
  [[ "$output" == *"ERROR"* ]]
}

@test "dryrun exits 0 for valid pipeline and prints execution plan" {
  run ./build/install/cicd/bin/cicd dryrun .pipelines/valid-pipeline.yaml

  [ "$status" -eq 0 ]
  [[ "$output" == *"OK: dryrun validation succeeded"* ]]

  # 核心行为断言（只选关键点，不要写死全文）
  [[ "$output" == *"build:"* ]]
  [[ "$output" == *"test:"* ]]
  [[ "$output" == *"deploy:"* ]]

  [[ "$output" == *"needs:"* ]]
}