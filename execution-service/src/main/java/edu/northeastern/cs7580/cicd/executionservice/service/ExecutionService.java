package edu.northeastern.cs7580.cicd.executionservice.service;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
import edu.northeastern.cs7580.cicd.executionservice.executor.DockerExecutor;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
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
 *   <li>Insert a {@code pipeline_runs} row with {@code status=running}</li>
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
  private final ExecutionPersistenceService persistenceService;  // ← new

  public ExecutionService(DockerExecutor dockerExecutor,
                          WorkspaceService workspaceService,
                          ExecutionPersistenceService persistenceService) {
    this.dockerExecutor = dockerExecutor;
    this.workspaceService = workspaceService;
    this.persistenceService = persistenceService;
  }

  /**
   * Executes the provided execution plan sequentially.
   * Persists run records to DB (fail-open — DB errors do not stop execution).
   *
   * @param plan         the execution plan
   * @param gitMetadata  repository metadata
   * @param pipelineName logical name of the pipeline (used for DB upsert)
   * @return the execution result
   */
  public ExecutionResult executeSequential(ExecutionPlan plan,
                                           GitMetadata gitMetadata,
                                           String pipelineName) {
    // ── DB: upsert pipeline definition + create run row ──────────────────
    Long pipelineId = persistenceService.upsertPipeline(pipelineName, gitMetadata);
    Long pipelineRunId = persistenceService.createPipelineRun(pipelineId, gitMetadata);

    var workspacePath = workspaceService.prepareWorkspace(gitMetadata);
    ExecutionResult result;
    try {
      result = executeSequentialWithWorkspace(plan, workspacePath, pipelineRunId);
    } finally {
      workspaceService.cleanupWorkspace(workspacePath);
    }

    // ── DB: update pipeline_run with final status ─────────────────────────
    String finalStatus = result.isSuccess() ? "success" : "failed";
    persistenceService.updatePipelineRun(pipelineRunId, finalStatus);

    return result;
  }

  private ExecutionResult executeSequentialWithWorkspace(ExecutionPlan plan,
                                                         java.nio.file.Path workspacePath,
                                                         Long pipelineRunId) {
    List<JobResult> jobResults = new ArrayList<>();
    Map<String, JobStatus> jobStatusMap = new HashMap<>();
    boolean failed = false;
    String failedJobName = null;

    logger.info("Starting pipeline execution: {} stages", plan.getStages().size());

    for (StageExecution stage : plan.getStages()) {
      // ── DB: create stage_run ──────────────────────────────────────────
      Long stageRunId = persistenceService.createStageRun(pipelineRunId, stage.getStageName());

      boolean stageFailed = false;

      for (Job job : stage.getJobs()) {
        // ── DB: create job_run ──────────────────────────────────────────
        Long jobRunId = persistenceService.createJobRun(stageRunId, job.getName());

        JobResult jobResult;

        if (failed || !canRun(job, jobStatusMap)) {
          // skip — previous failure or unmet dependency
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

        // ── DB: update job_run ──────────────────────────────────────────
        String jobStatus = toDbStatus(jobResult.getStatus());
        persistenceService.updateJobRun(jobRunId, jobStatus);
      }

      // ── DB: update stage_run ───────────────────────────────────────────
      String stageStatus = stageFailed ? "failed" : (failed ? "failed" : "success");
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

  private boolean canRun(Job job, Map<String, JobStatus> statusMap) {
    List<String> needs = job.getNeeds();
    if (needs == null) {
      return true;
    }
    return needs.stream()
        .allMatch(dep -> statusMap.getOrDefault(dep, JobStatus.SKIPPED) == JobStatus.COMPLETED);
  }

  private String toDbStatus(JobStatus status) {
    return switch (status) {
      case COMPLETED -> "success";
      case FAILED -> "failed";
      case SKIPPED -> "failed";
      default -> "failed";
    };
  }
}