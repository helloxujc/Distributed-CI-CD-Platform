package edu.northeastern.cs7580.cicd.executionservice.controller;

import edu.northeastern.cs7580.cicd.executionservice.dto.PipelineExecutionRequest;
import edu.northeastern.cs7580.cicd.executionservice.dto.PipelineExecutionResponse;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.service.ExecutionService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineServiceFactory;
import edu.northeastern.cs7580.cicd.pipelinelib.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for pipeline execution operations.
 *
 * <p>This controller receives pipeline execution requests from the API Gateway,
 * validates and parses the pipeline configuration, creates execution plans,
 * and orchestrates job execution through the ExecutionService.
 *
 * <p><b>Request Flow:</b>
 * <ol>
 *   <li>Receive {@link PipelineExecutionRequest} from API Gateway</li>
 *   <li>Write pipeline YAML config to temporary file</li>
 *   <li>Validate configuration and create {@link ExecutionPlan}</li>
 *   <li>Execute pipeline sequentially via {@link ExecutionService}</li>
 *   <li>Return {@link PipelineExecutionResponse} with execution results</li>
 * </ol>
 *
 * <p>The controller handles the impedance mismatch between the API Gateway's
 * string-based YAML configuration and the Execution Service's file-based
 * pipeline library by creating temporary YAML files for validation and
 * execution plan generation.
 */
@RestController
@RequestMapping("/api/v1/execution")
public class ExecutionController {

  private static final Logger logger = LoggerFactory.getLogger(ExecutionController.class);
  private static final String TEMP_CONFIG_DIR = "tmp/pipeline-configs";

  private final ExecutionService executionService;
  private final PipelineService pipelineService;

  // Run number tracker per pipeline name (in production, use database)
  private final AtomicLong runNumberGenerator = new AtomicLong(1);

  /**
   * Constructs an ExecutionController with required services.
   *
   * @param executionService the service for executing pipelines
   */
  @Autowired
  public ExecutionController(ExecutionService executionService) {
    this.executionService = executionService;
    this.pipelineService = PipelineServiceFactory.create();

    // Ensure temp directory exists
    try {
      Files.createDirectories(Paths.get(TEMP_CONFIG_DIR));
    } catch (IOException e) {
      logger.error("Failed to create temp config directory: {}", TEMP_CONFIG_DIR, e);
    }
  }

  /**
   * Constructor for testing - allows injection of PipelineService.
   */
  protected ExecutionController(
      ExecutionService executionService,
      PipelineService pipelineService
  ) {
    this.executionService = executionService;
    this.pipelineService = pipelineService;
  }

  /**
   * Executes a pipeline based on the provided configuration.
   *
   * <p>This endpoint receives a pipeline execution request from the API Gateway
   * containing the YAML configuration as a string, along with Git metadata.
   * The configuration is written to a temporary file, validated, and executed.
   *
   * <p><b>Execution Process:</b>
   * <ol>
   *   <li>Generate unique execution ID</li>
   *   <li>Write YAML config to temporary file</li>
   *   <li>Validate configuration using pipeline library</li>
   *   <li>Create execution plan with topologically sorted jobs</li>
   *   <li>Execute jobs sequentially via ExecutionService</li>
   *   <li>Map execution result to response DTO</li>
   *   <li>Clean up temporary file</li>
   * </ol>
   *
   * <p><b>Response Status Values:</b>
   * <ul>
   *   <li><b>SUCCESS:</b> All jobs completed successfully</li>
   *   <li><b>FAILED:</b> One or more jobs failed</li>
   *   <li><b>VALIDATION_FAILED:</b> Pipeline configuration is invalid</li>
   * </ul>
   *
   * @param request pipeline execution request with YAML config and Git metadata
   * @return response with execution ID, run number, and status (HTTP 201 on success)
   */
  @PostMapping("/execute")
  public ResponseEntity<PipelineExecutionResponse> executePipeline(
      @Valid @RequestBody PipelineExecutionRequest request) {

    // Generate unique execution ID
    String executionId = UUID.randomUUID().toString();
    long runNumber = runNumberGenerator.getAndIncrement();

    logger.info("Received execution request (ID: {}): pipeline={}, branch={}, commit={}",
        executionId,
        request.getPipelineName(),
        request.getGitMetadata().getBranch(),
        request.getGitMetadata().getCommitHash());

    Path tempConfigFile = null;

    try {
      // Write YAML config to temporary file for pipeline library validation
      tempConfigFile = writeTempConfigFile(executionId, request.getPipelineConfig());
      logger.debug("Created temporary config file: {}", tempConfigFile);

      // Create execution plan (includes validation)
      ExecutionPlan plan = pipelineService.createExecutionPlan(tempConfigFile);
      logger.info("Created execution plan (ID: {}): {} stages, {} total jobs",
          executionId,
          plan.getStages().size(),
          plan.getStages().stream().mapToInt(s -> s.getJobs().size()).sum());

      // Execute pipeline sequentially
      ExecutionResult result = executionService.executeSequential(plan);

      // Map result to response DTO
      if (result.isSuccess()) {
        logger.info("Pipeline execution completed successfully (ID: {})", executionId);
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(PipelineExecutionResponse.builder()
                .executionId(executionId)
                .pipelineName(request.getPipelineName())
                .runNumber((int) runNumber)
                .status("SUCCESS")
                .message(String.format("Pipeline completed successfully. All %d jobs passed.",
                    result.getJobResults().size()))
                .build());
      } else {
        logger.error("Pipeline execution failed (ID: {}): failed at job '{}'",
            executionId, result.getFailedJobName());
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(PipelineExecutionResponse.builder()
                .executionId(executionId)
                .pipelineName(request.getPipelineName())
                .runNumber((int) runNumber)
                .status("FAILED")
                .message(String.format("Pipeline failed at job '%s'", result.getFailedJobName()))
                .build());
      }

    } catch (ValidationException e) {
      logger.error("Pipeline validation failed (ID: {}): {}", executionId, e.getMessage());
      return ResponseEntity
          .badRequest()
          .body(PipelineExecutionResponse.builder()
              .executionId(executionId)
              .pipelineName(request.getPipelineName())
              .runNumber((int) runNumber)
              .status("VALIDATION_FAILED")
              .message("Pipeline validation failed: " + e.getMessage())
              .build());

    } catch (Exception e) {
      logger.error("Unexpected error during pipeline execution (ID: {})", executionId, e);
      return ResponseEntity
          .status(HttpStatus.INTERNAL_SERVER_ERROR)
          .body(PipelineExecutionResponse.builder()
              .executionId(executionId)
              .pipelineName(request.getPipelineName())
              .runNumber((int) runNumber)
              .status("FAILED")
              .message("Internal error: " + e.getMessage())
              .build());

    } finally {
      // Clean up temporary config file
      if (tempConfigFile != null) {
        try {
          Files.deleteIfExists(tempConfigFile);
          logger.debug("Deleted temporary config file: {}", tempConfigFile);
        } catch (IOException e) {
          logger.warn("Failed to delete temporary config file: {}", tempConfigFile, e);
        }
      }
    }
  }

  /**
   * Writes the pipeline YAML configuration to a temporary file.
   *
   * <p>The pipeline library requires a file path for validation and execution
   * plan generation. This method creates a temporary file with the YAML content
   * from the request, which will be cleaned up after execution completes.
   *
   * @param executionId unique execution ID for filename
   * @param yamlConfig YAML configuration content
   * @return path to the created temporary file
   * @throws IOException if file creation or writing fails
   */
  private Path writeTempConfigFile(String executionId, String yamlConfig) throws IOException {
    Path tempFile = Paths.get(TEMP_CONFIG_DIR, executionId + ".yaml");
    Files.writeString(tempFile, yamlConfig);
    return tempFile;
  }
}
