package edu.northeastern.cs7580.cicd.executionservice.service;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
import edu.northeastern.cs7580.cicd.executionservice.entity.JobRunEntity;
import edu.northeastern.cs7580.cicd.executionservice.entity.PipelineEntity;
import edu.northeastern.cs7580.cicd.executionservice.entity.PipelineRunEntity;
import edu.northeastern.cs7580.cicd.executionservice.entity.StageRunEntity;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus;
import edu.northeastern.cs7580.cicd.executionservice.repository.JobRunRepository;
import edu.northeastern.cs7580.cicd.executionservice.repository.PipelineRepository;
import edu.northeastern.cs7580.cicd.executionservice.repository.PipelineRunRepository;
import edu.northeastern.cs7580.cicd.executionservice.repository.StageRunRepository;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import edu.northeastern.cs7580.cicd.pipelinelib.model.StageExecution;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Handles all database writes for pipeline execution records.
 *
 * <p>This service persists every level of execution data — pipeline, stage, and job —
 * to PostgreSQL so the Report Service can query them. It uses a <b>fail-open</b>
 * strategy: every public method wraps its database call in a try/catch so that a DB
 * outage or transient error never interrupts pipeline execution. Failures are logged
 * as warnings instead.
 *
 * <p><b>Typical call sequence per execution:</b>
 * <ol>
 *   <li>{@link #upsertPipeline} — find or create the pipeline definition row</li>
 *   <li>{@link #createPipelineRun} — open a run record with {@code status=RUNNING}</li>
 *   <li>{@link #preCreateStagesAndJobs} — insert all stage/job rows as {@code PENDING}
 *       so the UI can display the full plan immediately; returns a map of name → DB id</li>
 *   <li>For each stage: {@link #markStageRunning} ({@code PENDING → RUNNING}), execute
 *       all jobs, then {@link #updateStageRun} ({@code RUNNING → SUCCESS | FAILED});
 *       skipped stages go directly {@code PENDING → FAILED}</li>
 *   <li>For each job: {@link #markJobRunning} ({@code PENDING → RUNNING}), execute in
 *       Docker, then {@link #updateJobRun} ({@code RUNNING → SUCCESS | FAILED});
 *       skipped jobs go directly {@code PENDING → FAILED}</li>
 *   <li>{@link #updatePipelineRun} — close the run record with final status</li>
 * </ol>
 *
 * @see ExecutionService
 */
@Service
public class ExecutionPersistenceService {

  private static final Logger log = LoggerFactory.getLogger(ExecutionPersistenceService.class);

  private final PipelineRepository pipelineRepo;
  private final PipelineRunRepository pipelineRunRepo;
  private final StageRunRepository stageRunRepo;
  private final JobRunRepository jobRunRepo;

  /**
   * Constructs an {@code ExecutionPersistenceService} with the required repositories.
   *
   * @param pipelineRepo    repository for {@code pipelines} table
   * @param pipelineRunRepo repository for {@code pipeline_runs} table
   * @param stageRunRepo    repository for {@code stage_runs} table
   * @param jobRunRepo      repository for {@code job_runs} table
   */
  public ExecutionPersistenceService(PipelineRepository pipelineRepo,
                                     PipelineRunRepository pipelineRunRepo,
                                     StageRunRepository stageRunRepo,
                                     JobRunRepository jobRunRepo) {
    this.pipelineRepo = pipelineRepo;
    this.pipelineRunRepo = pipelineRunRepo;
    this.stageRunRepo = stageRunRepo;
    this.jobRunRepo = jobRunRepo;
  }

  // -------------------------------------------------------------------------
  // Pipeline
  // -------------------------------------------------------------------------

  /**
   * Finds an existing pipeline definition row or creates one if none exists.
   *
   * <p>The pipeline is keyed by {@code (repo_id, pipeline_name)} where {@code repo_id}
   * is the SHA-256 hash of the repository URL.
   *
   * @param pipelineName logical name of the pipeline
   * @param git          Git metadata containing the repository URL
   * @return surrogate ID of the pipeline row, or {@code null} on DB failure
   */
  public Long upsertPipeline(String pipelineName, GitMetadata git) {
    try {
      String repoId = sha256(git.getRepositoryUrl());
      return pipelineRepo
          .findByRepoIdAndPipelineName(repoId, pipelineName)
          .map(PipelineEntity::getId)
          .orElseGet(() -> {
            OffsetDateTime now = OffsetDateTime.now();
            PipelineEntity entity = PipelineEntity.builder()
                .repoId(repoId)
                .pipelineName(pipelineName)
                .gitRepo(git.getRepositoryUrl())
                .createdAt(now)
                .updatedAt(now)
                .build();
            return pipelineRepo.save(entity).getId();
          });
    } catch (Exception e) {
      log.warn("DB: failed to upsert pipeline '{}' — {}", pipelineName, e.getMessage());
      return null;
    }
  }

  /**
   * Inserts a new {@code pipeline_runs} row with {@code status=RUNNING} and returns
   * the saved entity.
   *
   * <p>The {@code run_no} column is assigned automatically by a PostgreSQL trigger
   * and read back via {@code @Generated} — no extra query needed.
   *
   * @param pipelineId surrogate ID of the parent pipeline; {@code null} is a no-op
   * @param git        Git metadata (branch and commit hash) to record on the run
   * @return the saved {@link PipelineRunEntity} with {@code id} and {@code runNo}
   *         populated, or {@code null} on DB failure
   */
  public PipelineRunEntity createPipelineRun(Long pipelineId, GitMetadata git) {
    if (pipelineId == null) {
      return null;
    }

    try {
      OffsetDateTime now = OffsetDateTime.now();
      PipelineRunEntity entity = PipelineRunEntity.builder()
          .pipelineId(pipelineId)
          .status(ExecutionStatus.RUNNING)
          .gitBranch(git.getBranch())
          .gitHash(git.getCommitHash())
          .startTime(now)
          .createdAt(now)
          .updatedAt(now)
          .build();
      return pipelineRunRepo.save(entity);
    } catch (Exception e) {
      log.warn("DB: failed to create pipeline_run — {}", e.getMessage());
      return null;
    }
  }

  /**
   * Updates the {@code pipeline_runs} row with the final status and {@code end_time}.
   *
   * @param runId  surrogate ID of the row to update; {@code null} is a no-op
   * @param status final status — {@link ExecutionStatus#SUCCESS} or {@link ExecutionStatus#FAILED}
   */
  public void updatePipelineRun(Long runId, ExecutionStatus status) {
    if (runId == null) {
      return;
    }

    try {
      pipelineRunRepo.findById(runId).ifPresent(entity -> {
        entity.setStatus(status);
        entity.setEndTime(OffsetDateTime.now());
        entity.setUpdatedAt(OffsetDateTime.now());
        pipelineRunRepo.save(entity);
      });
    } catch (Exception e) {
      log.warn("DB: failed to update pipeline_run id={} — {}", runId, e.getMessage());
    }
  }

  // -------------------------------------------------------------------------
  // Stage / Job — pre-creation (PENDING rows for immediate UI visibility)
  // -------------------------------------------------------------------------

  /**
   * Pre-creates all stage and job rows as {@code PENDING} so the UI can render the
   * full execution plan before any job starts running.
   *
   * <p>Returns a two-level map:
   * <pre>
   *   stageName → { "__stageRunId__" → id, jobName → id, … }
   * </pre>
   * The caller must pass these IDs to {@link #markStageRunning}, {@link #updateStageRun},
   * and {@link #updateJobRun} instead of creating new rows during execution.
   *
   * @param pipelineRunId parent pipeline run ID; {@code null} is a no-op (returns empty map)
   * @param plan          execution plan containing all stages and jobs
   * @return map of stage name → (key → DB id); never {@code null}
   */
  public Map<String, Map<String, Long>> preCreateStagesAndJobs(Long pipelineRunId,
                                                               ExecutionPlan plan) {
    Map<String, Map<String, Long>> result = new LinkedHashMap<>();
    if (pipelineRunId == null) {
      return result;
    }

    try {
      for (StageExecution stage : plan.getStages()) {
        Long stageRunId = insertStageRun(pipelineRunId, stage.getStageName(),
            ExecutionStatus.PENDING);
        Map<String, Long> stageEntry = new LinkedHashMap<>();
        stageEntry.put("__stageRunId__", stageRunId);
        for (Job job : stage.getJobs()) {
          Long jobRunId = insertJobRun(stageRunId, job.getName(), ExecutionStatus.PENDING);
          stageEntry.put(job.getName(), jobRunId);
        }
        result.put(stage.getStageName(), stageEntry);
      }
    } catch (Exception e) {
      log.warn("DB: failed to pre-create stages/jobs — {}", e.getMessage());
    }
    return result;
  }

  // -------------------------------------------------------------------------
  // Stage
  // -------------------------------------------------------------------------

  /**
   * Transitions a {@code stage_runs} row from {@code PENDING} to {@code RUNNING}.
   *
   * @param stageRunId DB id of the row; {@code null} is a no-op
   */
  public void markStageRunning(Long stageRunId) {
    if (stageRunId == null) {
      return;
    }

    try {
      stageRunRepo.findById(stageRunId).ifPresent(entity -> {
        entity.setStatus(ExecutionStatus.RUNNING);
        entity.setStartTime(OffsetDateTime.now());
        entity.setUpdatedAt(OffsetDateTime.now());
        stageRunRepo.save(entity);
      });
    } catch (Exception e) {
      log.warn("DB: failed to mark stage_run id={} as RUNNING — {}", stageRunId, e.getMessage());
    }
  }

  /**
   * Updates a {@code stage_runs} row with the final status and {@code end_time}.
   *
   * @param stageRunId DB id of the row; {@code null} is a no-op
   * @param status     final status — {@link ExecutionStatus#SUCCESS} or
   *                   {@link ExecutionStatus#FAILED}
   */
  public void updateStageRun(Long stageRunId, ExecutionStatus status) {
    if (stageRunId == null) {
      return;
    }

    try {
      stageRunRepo.findById(stageRunId).ifPresent(entity -> {
        entity.setStatus(status);
        entity.setEndTime(OffsetDateTime.now());
        entity.setUpdatedAt(OffsetDateTime.now());
        stageRunRepo.save(entity);
      });
    } catch (Exception e) {
      log.warn("DB: failed to update stage_run id={} — {}", stageRunId, e.getMessage());
    }
  }

  // -------------------------------------------------------------------------
  // Job
  // -------------------------------------------------------------------------

  /**
   * Transitions a {@code job_runs} row from {@code PENDING} to {@code RUNNING}.
   *
   * @param jobRunId DB id of the row; {@code null} is a no-op
   */
  public void markJobRunning(Long jobRunId) {
    if (jobRunId == null) {
      return;
    }

    try {
      jobRunRepo.findById(jobRunId).ifPresent(entity -> {
        entity.setStatus(ExecutionStatus.RUNNING);
        entity.setStartTime(OffsetDateTime.now());
        entity.setUpdatedAt(OffsetDateTime.now());
        jobRunRepo.save(entity);
      });
    } catch (Exception e) {
      log.warn("DB: failed to mark job_run id={} as RUNNING — {}", jobRunId, e.getMessage());
    }
  }

  /**
   * Updates a {@code job_runs} row with the final status and {@code end_time}.
   *
   * @param jobRunId DB id of the row; {@code null} is a no-op
   * @param status   final status — {@link ExecutionStatus#SUCCESS} or
   *                 {@link ExecutionStatus#FAILED}
   */
  public void updateJobRun(Long jobRunId, ExecutionStatus status) {
    if (jobRunId == null) {
      return;
    }

    try {
      jobRunRepo.findById(jobRunId).ifPresent(entity -> {
        entity.setStatus(status);
        entity.setEndTime(OffsetDateTime.now());
        entity.setUpdatedAt(OffsetDateTime.now());
        jobRunRepo.save(entity);
      });
    } catch (Exception e) {
      log.warn("DB: failed to update job_run id={} — {}", jobRunId, e.getMessage());
    }
  }

  // -------------------------------------------------------------------------
  // Internal helpers
  // -------------------------------------------------------------------------

  /**
   * Inserts a {@code stage_runs} row with the given initial status; returns its id.
   *
   * @param pipelineRunId surrogate ID of the parent pipeline run
   * @param stageName     logical name of the stage (e.g. {@code "build"}, {@code "test"})
   * @param status        initial status — typically {@link ExecutionStatus#PENDING}
   * @return surrogate ID of the newly inserted row
   */
  private Long insertStageRun(Long pipelineRunId, String stageName, ExecutionStatus status) {
    OffsetDateTime now = OffsetDateTime.now();
    StageRunEntity entity = StageRunEntity.builder()
        .pipelineRunId(pipelineRunId)
        .stageName(stageName)
        .status(status)
        .startTime(now)
        .createdAt(now)
        .updatedAt(now)
        .build();
    return stageRunRepo.save(entity).getId();
  }

  /**
   * Inserts a {@code job_runs} row with the given initial status; returns its id.
   *
   * @param stageRunId surrogate ID of the parent stage run
   * @param jobName    logical name of the job (e.g. {@code "compile"}, {@code "lint"})
   * @param status     initial status — typically {@link ExecutionStatus#PENDING}
   * @return surrogate ID of the newly inserted row
   */
  private Long insertJobRun(Long stageRunId, String jobName, ExecutionStatus status) {
    OffsetDateTime now = OffsetDateTime.now();
    JobRunEntity entity = JobRunEntity.builder()
        .stageRunId(stageRunId)
        .jobName(jobName)
        .status(status)
        .startTime(now)
        .createdAt(now)
        .updatedAt(now)
        .build();
    return jobRunRepo.save(entity).getId();
  }

  /**
   * Computes the SHA-256 hash of the given string as a 64-character hex string.
   *
   * @param input the string to hash (e.g. {@code "https://github.com/org/repo.git"})
   * @return lowercase hex-encoded SHA-256 digest
   * @throws IllegalStateException if SHA-256 is unavailable on this JVM
   */
  private static String sha256(String input) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
      StringBuilder sb = new StringBuilder(64);
      for (byte b : hash) {
        sb.append(String.format("%02x", b));
      }
      return sb.toString();
    } catch (Exception e) {
      throw new IllegalStateException("SHA-256 not available", e);
    }
  }
}