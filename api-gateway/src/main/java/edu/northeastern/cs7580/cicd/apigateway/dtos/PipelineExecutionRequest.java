package edu.northeastern.cs7580.cicd.apigateway.dtos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request object for initiating a pipeline execution.
 *
 * <p>This DTO is sent from the CLI to the API Gateway and forwarded to the
 * Execution Service. It contains the pipeline configuration, Git metadata,
 * and execution parameters needed to run a CI/CD pipeline.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PipelineExecutionRequest {

  /**
   * Name of the pipeline to execute.
   * Must match a pipeline name defined in the repository's .pipelines directory.
   */
  @NotBlank(message = "Pipeline name is required")
  private String pipelineName;

  /**
   * Complete YAML configuration for the pipeline.
   * Contains stages, jobs, and all execution instructions.
   */
  @NotBlank(message = "Pipeline config is required")
  private String pipelineConfig;

  /**
   * Git repository metadata for this execution.
   * Includes repository URL, branch, and commit hash.
   */
  @Valid
  @NotNull(message = "Git metadata is required")
  private GitMetadata gitMetadata;
}