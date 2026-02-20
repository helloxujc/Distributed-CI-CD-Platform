package edu.northeastern.cs7580.cicd.executionservice.service;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
import edu.northeastern.cs7580.cicd.executionservice.entity.PipelineRunEntity;
import edu.northeastern.cs7580.cicd.executionservice.executor.DockerExecutor;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus;
import edu.northeastern.cs7580.cicd.executionservice.model.JobResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobStatus;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import edu.northeastern.cs7580.cicd.pipelinelib.model.StageExecution;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Orchestrates sequential pipeline execution and persists results to the database.
 *
 * <p>This service is the core execution engine of the Execution Service. It receives
 * a validated {@link ExecutionPlan}, executes each job sequentially inside Docker
 * containers, and writes execution records to PostgreSQL at every level
 * (pipeline → stage → job) so the Report Service can query them.
 *
 * <p><b>Execution Flow:</b>
 * <ol>
 *   <li>Upsert the pipeline definition row in {@code pipelines}</li>
 *   <li>Insert a {@code pipeline_runs} row with {@code status=RUNNING}</li>
 *   <li>For each stage: insert a {@code stage_runs} row</li>
 *   <li>For each job: insert a {@code job_runs} row, execute, then update status</li>
 *   <li>Update the {@code stage_runs} row with final status</li>
 *   <li>Update the {@code pipeline_runs} row with final status and {@code end_time}</li>
 * </ol>
 *
 * <p><b>Fail-fast Behaviour:</b>
 * If any job fails, all subsequent jobs are marked {@link JobStatus#SKIPPED} and
 * recorded in the DB. Execution does not stop mid-loop; every job produces a DB row
 * regardless of whether it was actually executed.
 *
 * <p><b>Fail-open DB Writes:</b>
 * All database operations are delegated to {@link ExecutionPersistenceService}, which
 * wraps every call in a try/catch. A DB outage will produce warning logs but will
 * never interrupt pipeline execution.
 *
 * <p><b>Thread Safety:</b>
 * This service is stateless. Each invocation of {@link #executeSequential} creates
 * its own local state and is safe to call concurrently.
 */
@Service
public class ExecutionService {

  private static final Logger logger = LoggerFactory.getLogger(ExecutionService.class);
  private static final String SKIPPED_MESSAGE = "Job skipped due to previous job failure";

  private final DockerExecutor dockerExecutor;
  private final WorkspaceService workspaceService;
  private final ExecutionPersistenceService persistenceService;

  /**
   * Constructs an {@code ExecutionService} with the required collaborators.
   *
   * @param dockerExecutor     executes individual jobs inside Docker containers
   * @param workspaceService   clones the repository and prepares a local workspace
   * @param persistenceService writes and updates execution records in PostgreSQL
   */
  public ExecutionService(DockerExecutor dockerExecutor,
                          WorkspaceService workspaceService,
                          ExecutionPersistenceService persistenceService) {
    this.dockerExecutor = dockerExecutor;
    this.workspaceService = workspaceService;
    this.persistenceService = persistenceService;
  }

  /**
   * Executes the provided plan sequentially and persists all results to the database.
   *
   * <p>Before execution begins, the pipeline definition is upserted in the
   * {@code pipelines} table and a {@code pipeline_runs} row is created with
   * {@code status=RUNNING}. The {@code run_no} is read directly from the saved
   * entity (populated by {@code @Generated} after INSERT) — no extra query needed.
   *
   * <p>After execution completes (regardless of outcome), the run row is updated
   * with the final status and {@code end_time}. The workspace is always cleaned up
   * in a {@code finally} block.
   *
   * @param plan         validated execution plan produced by the pipeline library
   * @param gitMetadata  repository metadata (URL, branch, commit hash)
   * @param pipelineName logical name of the pipeline, used to look up or create
   *                     the pipeline definition row
   * @return the complete execution result containing all job outcomes and the
   *         {@code run_no} assigned by the database trigger
   */
  public ExecutionResult executeSequential(ExecutionPlan plan,
                                           GitMetadata gitMetadata,
                                           String pipelineName) {
    Long pipelineId = persistenceService.upsertPipeline(pipelineName, gitMetadata);
    PipelineRunEntity pipelineRun = persistenceService.createPipelineRun(pipelineId, gitMetadata);
    Long pipelineRunId = pipelineRun != null ? pipelineRun.getId() : null;
    Integer runNo = pipelineRun != null ? pipelineRun.getRunNo() : 0;

    var workspacePath = workspaceService.prepareWorkspace(gitMetadata);
    ExecutionResult result;
    try {
      result = executeSequentialWithWorkspace(plan, workspacePath, pipelineRunId);
    } finally {
      workspaceService.cleanupWorkspace(workspacePath);
    }

    String finalStatus = result.isSuccess()
        ? ExecutionStatus.SUCCESS.name()
        : ExecutionStatus.FAILED.name();
    persistenceService.updatePipelineRun(pipelineRunId, finalStatus);

    return ExecutionResult.builder()
        .jobResults(result.getJobResults())
        .success(result.isSuccess())
        .failedJobName(result.getFailedJobName())
        .runNumber(runNo)
        .build();
  }

  /**
   * Iterates over every stage and job in the execution plan, running each job in Docker
   * and recording the outcome in the database.
   *
   * <p>A job is skipped (without executing) when:
   * <ul>
   *   <li>An earlier job has already failed ({@code failed == true}), or</li>
   *   <li>One or more of the job's declared dependencies did not complete successfully.</li>
   * </ul>
   *
   * <p>Every job — whether executed or skipped — produces a {@code job_runs} row so
   * the Report Service always has a complete picture of the run.
   *
   * @param plan          the execution plan
   * @param workspacePath path to the cloned repository workspace
   * @param pipelineRunId DB id of the {@code pipeline_runs} row, may be {@code null}
   *                      if the initial DB write failed (fail-open)
   * @return the complete execution result
   */
  private ExecutionResult executeSequentialWithWorkspace(ExecutionPlan plan,
                                                         java.nio.file.Path workspacePath,
                                                         Long pipelineRunId) {
    List<JobResult> jobResults = new ArrayList<>();
    Map<String, JobStatus> jobStatusMap = new HashMap<>();
    boolean failed = false;
    String failedJobName = null;

    logger.info("Starting pipeline execution: {} stages", plan.getStages().size());

    for (StageExecution stage : plan.getStages()) {
      Long stageRunId = persistenceService.createStageRun(pipelineRunId, stage.getStageName());
      boolean stageFailed = false;

      for (Job job : stage.getJobs()) {
        Long jobRunId = persistenceService.createJobRun(stageRunId, job.getName());
        JobResult jobResult;

        if (failed || !canRun(job, jobStatusMap)) {
          jobResult = JobResult.builder()
              .jobName(job.getName())
              .status(JobStatus.SKIPPED)
              .output(SKIPPED_MESSAGE)
              .exitCode(0)
              .executionTime(null)
              .build();
          logger.info("Job '{}' skipped", job.getName());
        } else {
          logger.info("Executing job: {}", job.getName());
          try {
            jobResult = dockerExecutor.executeJob(job, workspacePath);
          } catch (Exception e) {
            logger.error("Docker error for job '{}': {}", job.getName(), e.getMessage(), e);
            jobResult = JobResult.builder()
                .jobName(job.getName())
                .status(JobStatus.FAILED)
                .output("Docker execution error: " + e.getMessage())
                .exitCode(1)
                .executionTime(Duration.ZERO)
                .build();
          }
          logger.info("Job '{}' finished: {}", job.getName(), jobResult.getStatus());

          if (jobResult.getStatus() == JobStatus.FAILED) {
            failed = true;
            stageFailed = true;
            failedJobName = job.getName();
          }
        }

        jobResults.add(jobResult);
        jobStatusMap.put(job.getName(), jobResult.getStatus());
        persistenceService.updateJobRun(jobRunId, toDbStatus(jobResult.getStatus()));
      }

      String stageStatus = stageFailed
          ? ExecutionStatus.FAILED.name()
          : ExecutionStatus.SUCCESS.name();
      persistenceService.updateStageRun(stageRunId, stageStatus);
    }

    boolean success = !failed;
    if (success) {
      logger.info("All jobs completed successfully");
    }

    return ExecutionResult.builder()
        .jobResults(jobResults)
        .success(success)
        .failedJobName(failedJobName)
        .build();
  }

  /**
   * Returns {@code true} if all of the job's declared dependencies completed successfully.
   *
   * <p>A job with no {@code needs} declaration is always eligible to run.
   * A dependency that is absent from {@code statusMap} is treated as
   * {@link JobStatus#SKIPPED}, which means the dependent job will also be skipped.
   *
   * @param job       the job to check
   * @param statusMap map of job name to its completed {@link JobStatus}
   * @return {@code true} if the job may be executed
   */
  private boolean canRun(Job job, Map<String, JobStatus> statusMap) {
    List<String> needs = job.getNeeds();
    if (needs == null) {
      return true;
    }
    return needs.stream()
        .allMatch(dep -> statusMap.getOrDefault(dep, JobStatus.SKIPPED) == JobStatus.COMPLETED);
  }

  /**
   * Converts a {@link JobStatus} to the string value stored in the database.
   *
   * <p>{@link JobStatus#SKIPPED} is mapped to {@code "FAILED"} because a skipped job
   * indicates that something earlier in the pipeline failed; treating it as a success
   * would misrepresent the stage outcome.
   *
   * @param status the job status to convert
   * @return {@code "SUCCESS"} if the job completed, {@code "FAILED"} otherwise
   */
  private String toDbStatus(JobStatus status) {
    return status == JobStatus.COMPLETED
        ? ExecutionStatus.SUCCESS.name()
        : ExecutionStatus.FAILED.name();
  }
}