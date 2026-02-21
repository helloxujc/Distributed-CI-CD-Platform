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
import org.apache.logging.log4j.internal.annotation.SuppressFBWarnings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Orchestrates sequential pipeline execution and persists results to the database.
 *
 * <p><b>Execution Flow:</b>
 * <ol>
 *   <li>Upsert the pipeline definition row in {@code pipelines}</li>
 *   <li>Insert a {@code pipeline_runs} row with {@code status=RUNNING}</li>
 *   <li>Pre-create all stage/job rows as {@code PENDING} (for immediate UI visibility)</li>
 *   <li>For each stage: transition {@code PENDING → RUNNING}, execute all jobs,
 *       then update to {@code SUCCESS} or {@code FAILED}</li>
 *   <li>For each job: transition {@code PENDING → RUNNING}, execute in Docker,
 *       then update to {@code SUCCESS} or {@code FAILED}; skipped jobs go
 *       directly from {@code PENDING} to {@code FAILED} without a {@code RUNNING} transition</li>
 *   <li>Update the {@code pipeline_runs} row with final status and {@code end_time}</li>
 * </ol>
 *
 * <p><b>Fail-fast Behaviour:</b>
 * If any job fails, all subsequent jobs are marked {@link JobStatus#SKIPPED}. Execution
 * does not abort mid-loop — every job always produces a DB row.
 *
 * <p><b>Fail-open DB Writes:</b>
 * All database operations are delegated to {@link ExecutionPersistenceService}, which
 * catches every exception internally. A DB outage produces warning logs but never
 * interrupts pipeline execution.
 *
 * <p><b>Thread Safety:</b>
 * Stateless. Each invocation of {@link #executeSequential} is safe to call concurrently.
 */
@SuppressFBWarnings
@Service
public class ExecutionService {

  private static final Logger log = LoggerFactory.getLogger(ExecutionService.class);
  private static final String SKIPPED_MESSAGE = "Job skipped due to previous job failure";
  /** Key used inside the per-stage map to store the stage's own DB id. */
  private static final String STAGE_RUN_ID_KEY = "__stageRunId__";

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
   * <p>The {@code run_no} is read directly from the saved entity (populated by
   * {@code @Generated} after INSERT) — no extra query needed.
   *
   * @param plan         validated execution plan produced by the pipeline library
   * @param gitMetadata  repository metadata (URL, branch, commit hash)
   * @param pipelineName logical name of the pipeline
   * @return the complete execution result, including all job outcomes and the
   *         database-assigned {@code run_no}
   */
  public ExecutionResult executeSequential(ExecutionPlan plan,
                                           GitMetadata gitMetadata,
                                           String pipelineName) {
    // 1. Persist pipeline definition + open run
    Long pipelineId = persistenceService.upsertPipeline(pipelineName, gitMetadata);
    PipelineRunEntity pipelineRun = persistenceService.createPipelineRun(pipelineId, gitMetadata);
    Long pipelineRunId = pipelineRun != null ? pipelineRun.getId() : null;
    int runNo = pipelineRun != null ? pipelineRun.getRunNo() : 0;

    // 2. Pre-create all stage/job rows as PENDING (UI can render the plan immediately)
    Map<String, Map<String, Long>> idMap =
        persistenceService.preCreateStagesAndJobs(pipelineRunId, plan);

    // 3. Clone repo and run
    var workspacePath = workspaceService.prepareWorkspace(gitMetadata);
    ExecutionResult result;
    try {
      result = executeWithWorkspace(plan, workspacePath, idMap);
    } finally {
      workspaceService.cleanupWorkspace(workspacePath);
    }

    // 4. Close the pipeline run
    ExecutionStatus finalStatus = result.isSuccess()
        ? ExecutionStatus.SUCCESS
        : ExecutionStatus.FAILED;
    persistenceService.updatePipelineRun(pipelineRunId, finalStatus);

    return ExecutionResult.builder()
        .jobResults(result.getJobResults())
        .success(result.isSuccess())
        .failedJobName(result.getFailedJobName())
        .runNumber(runNo)
        .build();
  }

  // -------------------------------------------------------------------------
  // Private — execution loop
  // -------------------------------------------------------------------------

  /**
   * Iterates over every stage and job in the plan, running each job in Docker and
   * recording the outcome using the pre-created DB row IDs in {@code idMap}.
   *
   * <p>A job is skipped (without executing) when:
   * <ul>
   *   <li>An earlier job has already failed ({@code pipelineFailed == true}), or</li>
   *   <li>One or more of the job's declared dependencies did not complete successfully.</li>
   * </ul>
   *
   * @param plan          the execution plan
   * @param workspacePath path to the cloned repository workspace
   * @param idMap         stage name → ({@value #STAGE_RUN_ID_KEY} → stage DB id,
   *                      job name → job DB id); produced by
   *                      {@link ExecutionPersistenceService#preCreateStagesAndJobs}
   * @return the complete execution result
   */
  private ExecutionResult executeWithWorkspace(ExecutionPlan plan,
                                               java.nio.file.Path workspacePath,
                                               Map<String, Map<String, Long>> idMap) {
    List<JobResult> jobResults = new ArrayList<>();
    Map<String, JobStatus> jobStatusMap = new HashMap<>();
    boolean pipelineFailed = false;
    String failedJobName = null;

    log.info("Starting pipeline execution: {} stage(s)", plan.getStages().size());

    for (StageExecution stage : plan.getStages()) {
      Map<String, Long> stageIds = idMap.getOrDefault(stage.getStageName(), Map.of());
      Long stageRunId = stageIds.get(STAGE_RUN_ID_KEY);
      boolean stageFailed = false;
      boolean stageSkipped = pipelineFailed;

      if (!stageSkipped) {
        persistenceService.markStageRunning(stageRunId);
      }

      for (Job job : stage.getJobs()) {
        Long jobRunId = stageIds.get(job.getName());
        JobResult jobResult;

        if (pipelineFailed || !canRun(job, jobStatusMap)) {
          jobResult = skippedResult(job.getName());
          log.info("Job '{}' skipped", job.getName());
        } else {
          persistenceService.markJobRunning(jobRunId);
          log.info("Executing job '{}'", job.getName());
          jobResult = runInDocker(job, workspacePath);
          log.info("Job '{}' finished: {}", job.getName(), jobResult.getStatus());

          if (jobResult.getStatus() == JobStatus.FAILED) {
            pipelineFailed = true;
            stageFailed = true;
            failedJobName = job.getName();
          }
        }

        jobResults.add(jobResult);
        jobStatusMap.put(job.getName(), jobResult.getStatus());
        persistenceService.updateJobRun(jobRunId, toDbStatus(jobResult.getStatus()));
      }

      ExecutionStatus stageStatus = (stageFailed || stageSkipped)
          ? ExecutionStatus.FAILED
          : ExecutionStatus.SUCCESS;
      persistenceService.updateStageRun(stageRunId, stageStatus);
    }

    boolean success = !pipelineFailed;
    if (success) log.info("All jobs completed successfully");

    return ExecutionResult.builder()
        .jobResults(jobResults)
        .success(success)
        .failedJobName(failedJobName)
        .build();
  }

  /**
   * Delegates job execution to {@link DockerExecutor} and wraps any thrown exception
   * in a {@link JobStatus#FAILED} result so the caller never has to handle exceptions.
   */
  private JobResult runInDocker(Job job, java.nio.file.Path workspacePath) {
    try {
      return dockerExecutor.executeJob(job, workspacePath);
    } catch (Exception e) {
      log.error("Docker error for job '{}': {}", job.getName(), e.getMessage(), e);
      return JobResult.builder()
          .jobName(job.getName())
          .status(JobStatus.FAILED)
          .output("Docker execution error: " + e.getMessage())
          .exitCode(1)
          .executionTime(Duration.ZERO)
          .build();
    }
  }

  /** Builds a {@link JobStatus#SKIPPED} result for a job that was not executed. */
  private static JobResult skippedResult(String jobName) {
    return JobResult.builder()
        .jobName(jobName)
        .status(JobStatus.SKIPPED)
        .output(SKIPPED_MESSAGE)
        .exitCode(0)
        .executionTime(null)
        .build();
  }

  /**
   * Returns {@code true} if all of the job's declared dependencies completed successfully.
   *
   * <p>A job with no {@code needs} declaration is always eligible to run. A dependency
   * absent from {@code statusMap} is treated as {@link JobStatus#SKIPPED}, which causes
   * the dependent job to be skipped as well.
   */
  private boolean canRun(Job job, Map<String, JobStatus> statusMap) {
    List<String> needs = job.getNeeds();
    if (needs == null || needs.isEmpty()) return true;
    return needs.stream()
        .allMatch(dep -> statusMap.getOrDefault(dep, JobStatus.SKIPPED) == JobStatus.COMPLETED);
  }

  /**
   * Maps a {@link JobStatus} to the {@link ExecutionStatus} stored in the database.
   *
   * <p>Mapping rules:
   * <ul>
   *   <li>{@link JobStatus#COMPLETED} → {@link ExecutionStatus#SUCCESS}</li>
   *   <li>{@link JobStatus#FAILED} → {@link ExecutionStatus#FAILED}</li>
   *   <li>{@link JobStatus#SKIPPED} → {@link ExecutionStatus#FAILED} — a skipped job
   *       means something earlier in the pipeline failed; recording it as {@code SUCCESS}
   *       would misrepresent the run outcome</li>
   * </ul>
   *
   * @param status the job status to convert
   * @return {@link ExecutionStatus#SUCCESS} if the job completed, {@link ExecutionStatus#FAILED}
   *         otherwise
   */
  private static ExecutionStatus toDbStatus(JobStatus status) {
    return status == JobStatus.COMPLETED
        ? ExecutionStatus.SUCCESS
        : ExecutionStatus.FAILED;
  }
}