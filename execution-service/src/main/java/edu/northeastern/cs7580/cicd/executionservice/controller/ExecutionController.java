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
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * REST controller responsible for triggering and managing CI/CD pipeline executions.
 *
 * <p>Exposes endpoints under {@code /api/v1/execution} and is built on Spring WebFlux,
 * returning reactive {@link Mono} types to avoid blocking the event loop.</p>
 *
 * <h2>Execution Flow</h2>
 * <ol>
 *   <li>Receives a {@link PipelineExecutionRequest} containing Git metadata and pipeline config.</li>
 *   <li>Offloads the blocking {@link WorkspaceService} (JGit clone) to
 *       {@link Schedulers#boundedElastic()}.</li>
 *   <li>Parses the pipeline file into an {@link ExecutionPlan} via {@link PipelineService}.</li>
 *   <li>Delegates sequential stage/job execution to {@link ExecutionService}.</li>
 *   <li>Cleans up the cloned workspace regardless of execution outcome.</li>
 * </ol>
 *
 * <h2>Response Codes</h2>
 * <ul>
 *   <li>{@code 201 Created} — pipeline run completed (both success and job-level failures)</li>
 *   <li>{@code 400 Bad Request} — pipeline YAML failed validation</li>
 *   <li>{@code 500 Internal Server Error} — unexpected runtime error</li>
 * </ul>
 *
 * @see ExecutionService
 * @see WorkspaceService
 * @see PipelineService
 */
@RestController
@RequestMapping("/api/v1/execution")
public class ExecutionController {

  private static final Logger logger = LoggerFactory.getLogger(ExecutionController.class);

  private final ExecutionService executionService;
  private final WorkspaceService workspaceService;
  private final PipelineService pipelineService;

  /**
   * Primary Spring-managed constructor. Creates a {@link PipelineService} instance
   * via {@link PipelineServiceFactory#create()}.
   *
   * @param executionService service responsible for sequential pipeline execution
   * @param workspaceService service responsible for cloning and cleaning up Git workspaces
   */
  @Autowired
  public ExecutionController(ExecutionService executionService,
                             WorkspaceService workspaceService) {
    this.executionService = executionService;
    this.workspaceService = workspaceService;
    this.pipelineService = PipelineServiceFactory.create();
  }

  /**
   * Package-protected constructor intended for unit testing, allowing a mock
   * {@link PipelineService} to be injected without going through
   * {@link PipelineServiceFactory}.
   *
   * @param executionService service responsible for sequential pipeline execution
   * @param workspaceService service responsible for cloning and cleaning up Git workspaces
   * @param pipelineService  pipeline parsing and validation service (typically a test double)
   */
  protected ExecutionController(ExecutionService executionService,
                                WorkspaceService workspaceService,
                                PipelineService pipelineService) {
    this.executionService = executionService;
    this.workspaceService = workspaceService;
    this.pipelineService = pipelineService;
  }

  /**
   * Triggers a full pipeline execution for the given Git repository and pipeline definition.
   *
   * <p>The method performs the following steps reactively:</p>
   * <ol>
   *   <li>Clones the repository specified in {@link PipelineExecutionRequest#getGitMetadata()}
   *       on a bounded-elastic thread (blocking I/O).</li>
   *   <li>Parses the pipeline file at {@link PipelineExecutionRequest#getPipelineFilePath()}
   *       into an {@link ExecutionPlan}.</li>
   *   <li>Executes all stages and jobs sequentially via
   *       {@link ExecutionService#executeSequential}.</li>
   *   <li>Cleans up the workspace via {@link WorkspaceService#cleanupWorkspace} in a
   *       {@code doFinally} hook, ensuring cleanup on success, failure, and cancellation.</li>
   * </ol>
   *
   * <p>A unique {@code executionId} (UUID) is generated per request and included in all
   * log statements and the response body for traceability.</p>
   *
   * @param request the pipeline execution request containing Git metadata, pipeline name,
   *                and the path to the pipeline definition file; must be a valid
   *                {@link PipelineExecutionRequest}
   * @return a {@link Mono} emitting a {@link ResponseEntity} containing a
   * {@link PipelineExecutionResponse} with one of the following statuses:
   * <ul>
   *   <li>{@code 201 Created} with {@link ExecutionStatus#SUCCESS} if all jobs passed</li>
   *   <li>{@code 201 Created} with {@link ExecutionStatus#FAILED} if a job failed</li>
   *   <li>{@code 400 Bad Request} with {@link ExecutionStatus#VALIDATION_FAILED}
   *       if the pipeline YAML is invalid</li>
   *   <li>{@code 500 Internal Server Error} with {@link ExecutionStatus#FAILED}
   *       on unexpected errors</li>
   * </ul>
   */
  @PostMapping("/execute")
  public Mono<ResponseEntity<PipelineExecutionResponse>> executePipeline(
      @Valid @RequestBody PipelineExecutionRequest request) {

    String executionId = UUID.randomUUID().toString();
    GitMetadata gitMetadata = request.getGitMetadata();

    logger.info("Received execution request (ID: {}): pipeline={}, branch={}, commit={}",
        executionId, request.getPipelineName(),
        gitMetadata.getBranch(), gitMetadata.getCommitHash());

    // WorkspaceService (JGit) is blocking — run on boundedElastic
    return Mono.fromCallable(() -> workspaceService.prepareWorkspace(gitMetadata))
        .subscribeOn(Schedulers.boundedElastic())
        .flatMap(workspacePath -> {
          logger.debug("Cloned workspace (ID: {}): {}", executionId, workspacePath);

          ExecutionPlan plan;
          try {
            plan = pipelineService.createExecutionPlan(
                workspacePath.resolve(request.getPipelineFilePath()));
          } catch (ValidationException e) {
            workspaceService.cleanupWorkspace(workspacePath);
            return Mono.just(validationFailedResponse(executionId, request, e.getMessage()));
          }

          logger.info("Created execution plan (ID: {}): {} stages, {} total jobs",
              executionId,
              plan.getStages().size(),
              plan.getStages().stream().mapToInt(s -> s.getJobs().size()).sum());

          return executionService.executeSequential(plan, gitMetadata,
                  request.getPipelineName(), workspacePath)
              .map(result -> buildResponse(executionId, request, result))
              .doFinally(signal -> workspaceService.cleanupWorkspace(workspacePath));
        })

        .onErrorResume(ValidationException.class, e -> {
          logger.error("Pipeline validation failed (ID: {}): {}", executionId, e.getMessage());
          return Mono.just(validationFailedResponse(executionId, request, e.getMessage()));
        })

        .onErrorResume(e -> {
          logger.error("Unexpected error during pipeline execution (ID: {})", executionId, e);
          return Mono.just(ResponseEntity
              .status(HttpStatus.INTERNAL_SERVER_ERROR)
              .body(PipelineExecutionResponse.builder()
                  .executionId(executionId)
                  .pipelineName(request.getPipelineName())
                  .runNumber(0)
                  .status(ExecutionStatus.FAILED)
                  .message("Internal error: " + e.getMessage())
                  .build()));
        });
  }

  /**
   * Builds an HTTP {@code 201 Created} response from a completed {@link ExecutionResult}.
   *
   * <p>Returns {@link ExecutionStatus#SUCCESS} if all jobs passed, or
   * {@link ExecutionStatus#FAILED} (with the name of the failing job) otherwise.
   * Note that both outcomes use {@code 201} because the pipeline run record was created
   * regardless of job-level success.</p>
   *
   * @param executionId unique identifier for the current execution request
   * @param request     the original pipeline execution request
   * @param result      the aggregated result returned by {@link ExecutionService}
   * @return a {@code 201 Created} {@link ResponseEntity} wrapping a
   * {@link PipelineExecutionResponse}
   */
  private ResponseEntity<PipelineExecutionResponse> buildResponse(
      String executionId, PipelineExecutionRequest request, ExecutionResult result) {

    if (result.isSuccess()) {
      logger.info("Pipeline execution completed successfully (ID: {})", executionId);
      return ResponseEntity.status(HttpStatus.CREATED)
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
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(PipelineExecutionResponse.builder()
            .executionId(executionId)
            .pipelineName(request.getPipelineName())
            .runNumber(result.getRunNumber())
            .status(ExecutionStatus.FAILED)
            .message(String.format("Pipeline failed at job '%s'", result.getFailedJobName()))
            .build());
  }

  /**
   * Builds an HTTP {@code 400 Bad Request} response for pipeline validation failures.
   *
   * <p>Used when {@link PipelineService#createExecutionPlan} throws a
   * {@link ValidationException}, indicating the pipeline YAML is structurally
   * or semantically invalid.</p>
   *
   * @param executionId unique identifier for the current execution request
   * @param request     the original pipeline execution request
   * @param message     the validation error message from the thrown {@link ValidationException}
   * @return a {@code 400 Bad Request} {@link ResponseEntity} wrapping a
   * {@link PipelineExecutionResponse} with status {@link ExecutionStatus#VALIDATION_FAILED}
   */
  private ResponseEntity<PipelineExecutionResponse> validationFailedResponse(
      String executionId, PipelineExecutionRequest request, String message) {
    return ResponseEntity.badRequest()
        .body(PipelineExecutionResponse.builder()
            .executionId(executionId)
            .pipelineName(request.getPipelineName())
            .runNumber(0)
            .status(ExecutionStatus.VALIDATION_FAILED)
            .message("Pipeline validation failed: " + message)
            .build());
  }
}