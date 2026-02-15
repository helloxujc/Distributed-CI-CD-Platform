package edu.northeastern.cs7580.cicd.executionservice.dto;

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
 * <p>This DTO is received from the API Gateway and contains the complete
 * pipeline configuration as YAML text, along with Git metadata for tracking
 * the source code version being executed.
 *
 * <p><b>Request Flow:</b>
 * <ol>
 *   <li>CLI reads pipeline YAML file from local filesystem</li>
 *   <li>CLI sends YAML content (as string) to API Gateway</li>
 *   <li>API Gateway forwards to Execution Service</li>
 *   <li>Execution Service writes YAML to temp file for validation</li>
 * </ol>
 *
 * <p><b>Why YAML as String?</b>
 * The pipeline configuration is sent as a string rather than pre-parsed
 * because:
 * <ul>
 *   <li>The pipeline library expects file paths for validation</li>
 *   <li>Maintains separation between API layer and domain model</li>
 *   <li>Allows the service to control parsing and validation</li>
 *   <li>Preserves original YAML structure for error reporting</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PipelineExecutionRequest {

  /**
   * Name of the pipeline to execute.
   *
   * <p>This corresponds to the {@code pipeline.name} field in the YAML
   * configuration. It's used for tracking, logging, and grouping executions
   * of the same pipeline.
   *
   * <p>Example: {@code "default"}, {@code "release-prod"}
   */
  @NotBlank(message = "Pipeline name is required")
  private String pipelineName;

  /**
   * Complete YAML configuration for the pipeline.
   *
   * <p>This is the full text content of the pipeline configuration file,
   * including all stages, jobs, steps, and dependencies. The Execution
   * Service will write this to a temporary file for validation and
   * execution plan generation.
   *
   * <p>Example content:
   * <pre>
   * pipeline:
   *   name: default
   *   stage:
   *     - name: build
   *       jobs:
   *         - name: compile
   *           image: maven:3.8
   *           steps:
   *             - mvn clean install
   * </pre>
   */
  @NotBlank(message = "Pipeline config is required")
  private String pipelineConfig;

  /**
   * Git repository metadata for this execution.
   *
   * <p>Contains information about the source code version being executed,
   * including repository URL, branch name, and commit hash. This metadata
   * is used for:
   * <ul>
   *   <li>Tracking which code version was executed</li>
   *   <li>Reproducing executions at specific commits</li>
   *   <li>Linking execution results to source code changes</li>
   *   <li>Audit trails and compliance reporting</li>
   * </ul>
   */
  @Valid
  @NotNull(message = "Git metadata is required")
  private GitMetadata gitMetadata;
}
