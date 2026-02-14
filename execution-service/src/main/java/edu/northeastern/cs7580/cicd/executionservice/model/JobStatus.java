package edu.northeastern.cs7580.cicd.executionservice.model;

public enum JobStatus {
  PENDING,    // Job hasn't started yet
  RUNNING,    // Job is currently executing
  COMPLETED,  // Job finished successfully
  FAILED,     // Job failed (non-zero exit code)
  SKIPPED     // Job skipped due to dependency failure
}
