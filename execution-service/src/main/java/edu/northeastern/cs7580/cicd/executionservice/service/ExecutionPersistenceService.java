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
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Handles all database writes for pipeline execution records.
 *
 * <p>This service is responsible for persisting every level of execution data —
 * pipeline, stage, and job — to PostgreSQL so the Report Service can query them.
 * It is designed with a <b>fail-open</b> strategy: every public method wraps its
 * database call in a try/catch so that a DB outage or transient error never
 * interrupts pipeline execution. Failures are logged as warnings instead.
 *
 * <p><b>Typical call sequence per execution:</b>
 * <ol>
 *   <li>{@link #upsertPipeline} — find or create the pipeline definition row</li>
 *   <li>{@link #createPipelineRun} — open a run record with {@code status=RUNNING},
 *       returns the saved entity with {@code run_no} populated via {@code @Generated}</li>
 *   <li>For each stage: {@link #createStageRun} → jobs execute → {@link #updateStageRun}</li>
 *   <li>For each job: {@link #createJobRun} → job executes → {@link #updateJobRun}</li>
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

  /**
   * Finds an existing pipeline definition row or creates one if none exists.
   *
   * <p>The pipeline is looked up by {@code (repo_id, pipeline_name)} where
   * {@code repo_id} is the SHA-256 hash of the repository URL. This ensures
   * that pipelines with the same name in different repositories do not collide.
   *
   * @param pipelineName logical name of the pipeline (e.g. {@code "deploy-prod"})
   * @param git          Git metadata containing the repository URL
   * @return the surrogate ID of the pipeline row, or {@code null} if the DB call failed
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
   * <p>The {@code run_no} column is omitted from the INSERT and assigned automatically
   * by a PostgreSQL trigger scoped per pipeline. The {@code @Generated} annotation on
   * {@link PipelineRunEntity#runNo} causes Hibernate to issue a SELECT after INSERT,
   * so the returned entity already has {@code runNo} populated — no extra query needed.
   *
   * @param pipelineId surrogate ID of the parent pipeline; if {@code null} this
   *                   method is a no-op and returns {@code null}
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
          .status(ExecutionStatus.RUNNING.name())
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
   * <p>Called once after all stages and jobs have completed (or been skipped).
   * If the row cannot be found or the update fails, a warning is logged and
   * execution continues normally (fail-open).
   *
   * @param runId  surrogate ID of the run row to update; if {@code null} this
   *               method is a no-op
   * @param status final status string — {@code "SUCCESS"} or {@code "FAILED"}
   */
  public void updatePipelineRun(Long runId, String status) {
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

  /**
   * Inserts a new {@code stage_runs} row with {@code status=RUNNING}.
   *
   * @param pipelineRunId surrogate ID of the parent pipeline run; if {@code null}
   *                      this method is a no-op and returns {@code null}
   * @param stageName     logical name of the stage (e.g. {@code "build"}, {@code "test"})
   * @return the surrogate ID of the newly created stage run row, or {@code null} on failure
   */
  public Long createStageRun(Long pipelineRunId, String stageName) {
    if (pipelineRunId == null) {
      return null;
    }
    try {
      OffsetDateTime now = OffsetDateTime.now();
      StageRunEntity entity = StageRunEntity.builder()
          .pipelineRunId(pipelineRunId)
          .stageName(stageName)
          .status(ExecutionStatus.RUNNING.name())
          .startTime(now)
          .createdAt(now)
          .updatedAt(now)
          .build();
      return stageRunRepo.save(entity).getId();
    } catch (Exception e) {
      log.warn("DB: failed to create stage_run '{}' — {}", stageName, e.getMessage());
      return null;
    }
  }

  /**
   * Updates the {@code stage_runs} row with the final status and {@code end_time}.
   *
   * @param stageRunId surrogate ID of the stage run row to update; if {@code null}
   *                   this method is a no-op
   * @param status     final status string — {@code "SUCCESS"} or {@code "FAILED"}
   */
  public void updateStageRun(Long stageRunId, String status) {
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

  /**
   * Inserts a new {@code job_runs} row with {@code status=RUNNING}.
   *
   * <p>A row is created for every job — including jobs that will ultimately be
   * skipped — so the Report Service always has a complete record of every job
   * in the execution.
   *
   * @param stageRunId surrogate ID of the parent stage run; if {@code null} this
   *                   method is a no-op and returns {@code null}
   * @param jobName    logical name of the job (e.g. {@code "compile"}, {@code "lint"})
   * @return the surrogate ID of the newly created job run row, or {@code null} on failure
   */
  public Long createJobRun(Long stageRunId, String jobName) {
    if (stageRunId == null) {
      return null;
    }
    try {
      OffsetDateTime now = OffsetDateTime.now();
      JobRunEntity entity = JobRunEntity.builder()
          .stageRunId(stageRunId)
          .jobName(jobName)
          .status(ExecutionStatus.RUNNING.name())
          .startTime(now)
          .createdAt(now)
          .updatedAt(now)
          .build();
      return jobRunRepo.save(entity).getId();
    } catch (Exception e) {
      log.warn("DB: failed to create job_run '{}' — {}", jobName, e.getMessage());
      return null;
    }
  }

  /**
   * Updates the {@code job_runs} row with the final status and {@code end_time}.
   *
   * @param jobRunId surrogate ID of the job run row to update; if {@code null}
   *                 this method is a no-op
   * @param status   final status string — {@code "SUCCESS"} or {@code "FAILED"}
   */
  public void updateJobRun(Long jobRunId, String status) {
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

  /**
   * Computes the SHA-256 hash of the given string and returns it as a 64-character hex string.
   *
   * <p>Used to derive a fixed-width {@code repo_id} from a Git repository URL,
   * regardless of how long the URL is.
   *
   * @param input the string to hash (e.g. {@code "https://github.com/org/repo.git"})
   * @return lowercase hex-encoded SHA-256 digest
   * @throws IllegalStateException if the SHA-256 algorithm is unavailable
   */
  private static String sha256(String input) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
      StringBuilder sb = new StringBuilder();
      for (byte b : hash) {
        sb.append(String.format("%02x", b));
      }
      return sb.toString();
    } catch (Exception e) {
      throw new IllegalStateException("SHA-256 not available", e);
    }
  }
}