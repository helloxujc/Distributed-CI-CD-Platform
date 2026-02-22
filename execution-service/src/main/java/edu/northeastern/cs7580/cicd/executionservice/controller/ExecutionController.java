package edu.northeastern.cs7580.cicd.executionservice.controller;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
import edu.northeastern.cs7580.cicd.executionservice.dto.PipelineExecutionRequest;
import edu.northeastern.cs7580.cicd.executionservice.dto.PipelineExecutionResponse;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus;
import edu.northeastern.cs7580.cicd.executionservice.service.ExecutionService;
import edu.northeastern.cs7580.cicd.executionservice.service.WorkspaceService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineServiceFactory;
import edu.northeastern.cs7580.cicd.pipelinelib.exception.ValidationException;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import jakarta.validation.Valid;
import java.nio.file.Path;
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
 * clones the repository, reads and validates the pipeline configuration from
 * the cloned workspace, creates an execution plan, and delegates job execution
 * to {@link ExecutionService}.
 *
 * <p><b>Request Flow:</b>
 * <ol>
 *   <li>Receive {@link PipelineExecutionRequest} from API Gateway</li>
 *   <li>Clone the repository via {@link WorkspaceService}</li>
 *   <li>Read the pipeline YAML from the cloned workspace</li>
 *   <li>Validate configuration and create {@link ExecutionPlan}</li>
 *   <li>Execute pipeline sequentially via {@link ExecutionService}</li>
 *   <li>Clean up the workspace</li>
 *   <li>Return {@link PipelineExecutionResponse} with execution results</li>
 * </ol>
 *
 * <p>Run numbers are assigned by a PostgreSQL trigger scoped per pipeline and
 * are persisted by {@link ExecutionService}. The response includes the run number
 * returned from the database after the execution record is created.
 */
@RestController
@RequestMapping("/api/v1/execution")
public class ExecutionController {

  private static final Logger logger = LoggerFactory.getLogger(ExecutionController.class);

  private final ExecutionService executionService;
  private final WorkspaceService workspaceService;
  private final PipelineService pipelineService;

  /**
   * Constructs an {@code ExecutionController} with the required collaborators.
   *
   * @param executionService the service responsible for running pipelines and
   *                         persisting execution records
   * @param workspaceService the service responsible for cloning the repository
   */
  @Autowired
  public ExecutionController(ExecutionService executionService,
                             WorkspaceService workspaceService) {
    this.executionService = executionService;
    this.workspaceService = workspaceService;
    this.pipelineService = PipelineServiceFactory.create();
  }

  /**
   * Constructor for testing — allows injection of custom collaborators.
   *
   * <p>This constructor is intentionally {@code protected} to limit its use to
   * test subclasses and avoid accidental use in production code.
   *
   * @param executionService the execution service
   * @param workspaceService the workspace service (typically a mock in tests)
   * @param pipelineService  the pipeline service (typically a mock in tests)
   */
  protected ExecutionController(ExecutionService executionService,
                                WorkspaceService workspaceService,
                                PipelineService pipelineService) {
    this.executionService = executionService;
    this.workspaceService = workspaceService;
    this.pipelineService = pipelineService;
  }

  /**
   * Executes a pipeline by cloning the repository and running the specified pipeline file.
   *
   * <p><b>Execution Process:</b>
   * <ol>
   *   <li>Generate unique execution ID (UUID)</li>
   *   <li>Clone the repository at the specified branch/commit via {@link WorkspaceService}</li>
   *   <li>Resolve the pipeline YAML file within the cloned workspace</li>
   *   <li>Validate configuration and build an {@link ExecutionPlan}</li>
   *   <li>Execute jobs sequentially via {@link ExecutionService}</li>
   *   <li>Clean up the cloned workspace</li>
   * </ol>
   *
   * <p><b>Response Status Values:</b>
   * <ul>
   *   <li>{@code SUCCESS} — all jobs completed with exit code 0</li>
   *   <li>{@code FAILED} — at least one job returned a non-zero exit code</li>
   *   <li>{@code VALIDATION_FAILED} — the YAML configuration is invalid</li>
   * </ul>
   *
   * @param request pipeline execution request containing file path and Git metadata
   * @return HTTP 201 with a {@link PipelineExecutionResponse} on success or failure,
   *         HTTP 400 on validation errors, HTTP 500 on unexpected errors
   */
  @PostMapping("/execute")
  public ResponseEntity<PipelineExecutionResponse> executePipeline(
      @Valid @RequestBody PipelineExecutionRequest request) {

    String executionId = UUID.randomUUID().toString();
    GitMetadata gitMetadata = request.getGitMetadata();

    logger.info("Received execution request (ID: {}): pipeline={}, branch={}, commit={}",
        executionId,
        request.getPipelineName(),
        gitMetadata.getBranch(),
        gitMetadata.getCommitHash());

    Path workspacePath = null;

    try {
      workspacePath = workspaceService.prepareWorkspace(gitMetadata);
      logger.debug("Cloned workspace (ID: {}): {}", executionId, workspacePath);

      Path yamlPath = workspacePath.resolve(request.getPipelineFilePath());
      ExecutionPlan plan = pipelineService.createExecutionPlan(yamlPath);
      logger.info("Created execution plan (ID: {}): {} stages, {} total jobs",
          executionId,
          plan.getStages().size(),
          plan.getStages().stream().mapToInt(s -> s.getJobs().size()).sum());

      ExecutionResult result = executionService.executeSequential(
          plan,
          gitMetadata,
          request.getPipelineName(),
          workspacePath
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
      workspaceService.cleanupWorkspace(workspacePath);
    }
  }
}
