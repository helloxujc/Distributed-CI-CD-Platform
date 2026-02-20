package edu.northeastern.cs7580.cicd.executionservice.controller;

import edu.northeastern.cs7580.cicd.executionservice.dto.PipelineExecutionRequest;
import edu.northeastern.cs7580.cicd.executionservice.dto.PipelineExecutionResponse;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.service.ExecutionService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineServiceFactory;
import edu.northeastern.cs7580.cicd.pipelinelib.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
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
 *
 * <p>Run numbers are assigned by a PostgreSQL trigger scoped per pipeline and
 * are persisted by {@link ExecutionService}. The response includes the run number
 * returned from the database after the execution record is created.
 */
@RestController
@RequestMapping("/api/v1/execution")
public class ExecutionController {

  private static final Logger logger = LoggerFactory.getLogger(ExecutionController.class);
  private static final String TEMP_CONFIG_DIR = "tmp/pipeline-configs";
  private final ExecutionService executionService;
  private final PipelineService pipelineService;

  /**
   * Constructs an {@code ExecutionController} with the required execution service.
   *
   * <p>The {@link PipelineService} is created via its factory. The temporary config
   * directory is created eagerly so that subsequent requests do not fail due to a
   * missing directory.
   *
   * @param executionService the service responsible for running pipelines and
   *                         persisting execution records
   */
  @Autowired
  public ExecutionController(ExecutionService executionService) {
    this.executionService = executionService;
    this.pipelineService = PipelineServiceFactory.create();

    try {
      Files.createDirectories(Paths.get(TEMP_CONFIG_DIR));
    } catch (IOException e) {
      logger.error("Failed to create temp config directory: {}", TEMP_CONFIG_DIR, e);
    }
  }

  /**
   * Constructor for testing — allows injection of a custom {@link PipelineService}.
   *
   * <p>This constructor is intentionally {@code protected} to limit its use to
   * test subclasses and avoid accidental use in production code.
   *
   * @param executionService the execution service
   * @param pipelineService  the pipeline service (typically a mock in tests)
   */
  protected ExecutionController(ExecutionService executionService,
                                PipelineService pipelineService) {
    this.executionService = executionService;
    this.pipelineService = pipelineService;
  }

  /**
   * Executes a pipeline based on the provided YAML configuration.
   *
   * <p>The YAML config is written to a temporary file so the pipeline library
   * can validate it and produce a topologically sorted {@link ExecutionPlan}.
   * The plan is then handed off to {@link ExecutionService}, which runs each
   * job sequentially inside Docker containers and writes execution records to
   * PostgreSQL. The temporary file is always deleted in the {@code finally} block.
   *
   * <p><b>Execution Process:</b>
   * <ol>
   *   <li>Generate unique execution ID (UUID)</li>
   *   <li>Write YAML config to a temporary file</li>
   *   <li>Validate configuration and build an {@link ExecutionPlan}</li>
   *   <li>Execute jobs sequentially via {@link ExecutionService}</li>
   *   <li>Map the {@link ExecutionResult} to a {@link PipelineExecutionResponse}</li>
   *   <li>Delete the temporary file</li>
   * </ol>
   *
   * <p><b>Response Status Values:</b>
   * <ul>
   *   <li>{@code SUCCESS} — all jobs completed with exit code 0</li>
   *   <li>{@code FAILED} — at least one job returned a non-zero exit code</li>
   *   <li>{@code VALIDATION_FAILED} — the YAML configuration is invalid</li>
   * </ul>
   *
   * @param request pipeline execution request containing YAML config and Git metadata
   * @return HTTP 201 with a {@link PipelineExecutionResponse} on success or failure,
   *         HTTP 400 on validation errors, HTTP 500 on unexpected errors
   */
  @PostMapping("/execute")
  public ResponseEntity<PipelineExecutionResponse> executePipeline(
      @Valid @RequestBody PipelineExecutionRequest request) {

    String executionId = UUID.randomUUID().toString();

    logger.info("Received execution request (ID: {}): pipeline={}, branch={}, commit={}",
        executionId,
        request.getPipelineName(),
        request.getGitMetadata().getBranch(),
        request.getGitMetadata().getCommitHash());

    Path tempConfigFile = null;

    try {
      tempConfigFile = writeTempConfigFile(executionId, request.getPipelineConfig());
      logger.debug("Created temporary config file: {}", tempConfigFile);

      ExecutionPlan plan = pipelineService.createExecutionPlan(tempConfigFile);
      logger.info("Created execution plan (ID: {}): {} stages, {} total jobs",
          executionId,
          plan.getStages().size(),
          plan.getStages().stream().mapToInt(s -> s.getJobs().size()).sum());

      ExecutionResult result = executionService.executeSequential(
          plan,
          request.getGitMetadata(),
          request.getPipelineName()
      );

      if (result.isSuccess()) {
        logger.info("Pipeline execution completed successfully (ID: {})", executionId);
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(PipelineExecutionResponse.builder()
                .executionId(executionId)
                .pipelineName(request.getPipelineName())
                .runNumber(result.getRunNumber())
                .status(ExecutionStatus.SUCCESS)
                .message(String.format("Pipeline completed successfully. All %d jobs passed.",
                    result.getJobResults().size()))
                .build());
      }

      logger.error("Pipeline execution failed (ID: {}): failed at job '{}'",
          executionId, result.getFailedJobName());
      return ResponseEntity
          .status(HttpStatus.CREATED)
          .body(PipelineExecutionResponse.builder()
              .executionId(executionId)
              .pipelineName(request.getPipelineName())
              .runNumber(result.getRunNumber())
              .status(ExecutionStatus.FAILED)
              .message(String.format("Pipeline failed at job '%s'", result.getFailedJobName()))
              .build());

    } catch (ValidationException e) {
      logger.error("Pipeline validation failed (ID: {}): {}", executionId, e.getMessage());
      return ResponseEntity
          .badRequest()
          .body(PipelineExecutionResponse.builder()
              .executionId(executionId)
              .pipelineName(request.getPipelineName())
              .runNumber(0)
              .status(ExecutionStatus.VALIDATION_FAILED)
              .message("Pipeline validation failed: " + e.getMessage())
              .build());

    } catch (Exception e) {
      logger.error("Unexpected error during pipeline execution (ID: {})", executionId, e);
      return ResponseEntity
          .status(HttpStatus.INTERNAL_SERVER_ERROR)
          .body(PipelineExecutionResponse.builder()
              .executionId(executionId)
              .pipelineName(request.getPipelineName())
              .runNumber(0)
              .status(ExecutionStatus.FAILED)
              .message("Internal error: " + e.getMessage())
              .build());

    } finally {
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
   * plan generation. The file is named after the execution ID to avoid collisions
   * between concurrent requests. It is always deleted after execution completes.
   *
   * @param executionId unique execution ID used as the filename
   * @param yamlConfig  full YAML content of the pipeline configuration
   * @return path to the created temporary file
   * @throws IOException if the file cannot be created or written
   */
  private Path writeTempConfigFile(String executionId, String yamlConfig) throws IOException {
    Path tempFile = Paths.get(TEMP_CONFIG_DIR, executionId + ".yaml");
    Files.writeString(tempFile, yamlConfig);
    return tempFile;
  }
}