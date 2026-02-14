package edu.northeastern.cs7580.cicd.apigateway.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response object returned after initiating a pipeline execution.
 *
 * <p>This DTO is returned to the CLI after successfully queuing a pipeline
 * for execution. It contains metadata that can be used to track and query
 * the pipeline execution status and results.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PipelineExecutionResponse {

  /**
   * Unique identifier for this pipeline execution.
   * Used to track and query execution status and results.
   */
  private String executionId;

  /**
   * Name of the pipeline that was executed.
   */
  private String pipelineName;

  /**
   * Sequential run number for this pipeline.
   * Increments with each execution of the same pipeline.
   */
  private Integer runNumber;

  /**
   * Current execution status.
   * Possible values: QUEUED, RUNNING, SUCCESS, FAILED.
   */
  private String status;

  /**
   * Human-readable message about the execution.
   * May contain error details if execution failed.
   */
  private String message;
}