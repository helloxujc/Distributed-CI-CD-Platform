#!/usr/bin/env bats

@test "dryrun exits 10 for missing file" {
  run ./cli/build/install/cicd/bin/cicd dryrun .pipelines/missing.yaml
  [ "$status" -eq 10 ]
  [[ "$output" == *"Error"* ]]
}

@test "dryrun exits 0 for valid pipeline and prints execution plan" {
  run ./cli/build/install/cicd/bin/cicd dryrun .pipelines/valid-pipeline.yaml

  [ "$status" -eq 0 ]
  [[ "$output" == *"OK: dryrun validation succeeded"* ]]
  
  [[ "$output" == *"build:"* ]]
  [[ "$output" == *"test:"* ]]
  [[ "$output" == *"deploy:"* ]]

  [[ "$output" == *"needs:"* ]]
}
