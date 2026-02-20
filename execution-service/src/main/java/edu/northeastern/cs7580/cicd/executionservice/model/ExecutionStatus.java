package edu.northeastern.cs7580.cicd.executionservice.model;

/**
 * Execution status values shared across pipeline, stage, and job records.
 *
 * <p>Each constant's {@link #name()} maps directly to the {@code execution_status}
 * ENUM type in PostgreSQL, so no conversion is needed when writing to the DB.
 *
 * <p><b>Usage — DB write:</b>
 * <pre>
 * entity.setStatus(ExecutionStatus.RUNNING.name());   // "RUNNING"
 * entity.setStatus(ExecutionStatus.SUCCESS.name());   // "SUCCESS"
 * </pre>
 *
 * <p><b>Usage — API response:</b>
 * <pre>
 * response.setStatus(ExecutionStatus.SUCCESS.name());            // "SUCCESS"
 * response.setStatus(ExecutionStatus.VALIDATION_FAILED.name());  // "VALIDATION_FAILED"
 * </pre>
 */
public enum ExecutionStatus {

  /**
   * Pipeline, stage, or job is currently executing.
   */
  RUNNING,

  /**
   * All jobs completed successfully.
   */
  SUCCESS,

  /**
   * One or more jobs failed or were skipped due to a prior failure.
   */
  FAILED,

  /**
   * Pipeline YAML configuration is invalid — used in API response only.
   */
  VALIDATION_FAILED;
}