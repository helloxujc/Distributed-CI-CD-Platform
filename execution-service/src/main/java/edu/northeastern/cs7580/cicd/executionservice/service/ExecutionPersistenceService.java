package edu.northeastern.cs7580.cicd.executionservice.service;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
import edu.northeastern.cs7580.cicd.executionservice.entity.JobRunEntity;
import edu.northeastern.cs7580.cicd.executionservice.entity.PipelineEntity;
import edu.northeastern.cs7580.cicd.executionservice.entity.PipelineRunEntity;
import edu.northeastern.cs7580.cicd.executionservice.entity.StageRunEntity;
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
 * <p>Every public method is wrapped in try/catch so that DB failures
 * never break pipeline execution (fail-open design).
 */
@Service
public class ExecutionPersistenceService {

  private static final Logger log = LoggerFactory.getLogger(ExecutionPersistenceService.class);

  private final PipelineRepository pipelineRepo;
  private final PipelineRunRepository pipelineRunRepo;
  private final StageRunRepository stageRunRepo;
  private final JobRunRepository jobRunRepo;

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
   * Upserts the pipeline definition row and returns the pipeline ID.
   * Returns null on DB failure (fail-open).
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
   * Creates a pipeline_runs row with status=running and returns the run ID.
   * Returns null on DB failure.
   */
  public Long createPipelineRun(Long pipelineId, GitMetadata git) {
    if (pipelineId == null) {
      return null;
    }
    try {
      OffsetDateTime now = OffsetDateTime.now();
      PipelineRunEntity entity = PipelineRunEntity.builder()
          .pipelineId(pipelineId)
          .status("running")
          .gitBranch(git.getBranch())
          .gitHash(git.getCommitHash())
          .startTime(now)
          .createdAt(now)
          .updatedAt(now)
          .build();
      return pipelineRunRepo.save(entity).getId();
    } catch (Exception e) {
      log.warn("DB: failed to create pipeline_run — {}", e.getMessage());
      return null;
    }
  }

  /**
   * Updates the pipeline_run with final status and end_time.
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
   * Creates a stage_runs row with status=running and returns the stage run ID.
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
          .status("running")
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
   * Updates the stage_run with final status and end_time.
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
   * Creates a job_runs row with status=running and returns the job run ID.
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
          .status("running")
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
   * Updates the job_run with final status and end_time.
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

  // ── helpers ──────────────────────────────────────────────────────────────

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