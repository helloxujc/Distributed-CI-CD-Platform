package edu.northeastern.cs7580.cicd.executionservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExecutionPersistenceServiceTest {

  @Mock private PipelineRepository pipelineRepo;
  @Mock private PipelineRunRepository pipelineRunRepo;
  @Mock private StageRunRepository stageRunRepo;
  @Mock private JobRunRepository jobRunRepo;

  private ExecutionPersistenceService service;
  private GitMetadata git;

  @BeforeEach
  void setUp() {
    service = new ExecutionPersistenceService(
        pipelineRepo, pipelineRunRepo, stageRunRepo, jobRunRepo);

    git = GitMetadata.builder()
        .repositoryUrl("https://github.com/org/repo.git")
        .branch("main")
        .commitHash("a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2")
        .build();
  }

  // ── upsertPipeline ──────────────────────────────────────────────────────────

  @Test
  void upsertPipeline_shouldReturnExistingId_whenPipelineExists() {
    PipelineEntity existing = PipelineEntity.builder().id(42L).build();
    when(pipelineRepo.findByRepoIdAndPipelineName(any(), any()))
        .thenReturn(Optional.of(existing));

    Long result = service.upsertPipeline("deploy-prod", git);

    assertThat(result).isEqualTo(42L);
    verify(pipelineRepo, never()).save(any());
  }

  @Test
  void upsertPipeline_shouldInsertAndReturnNewId_whenPipelineNotFound() {
    PipelineEntity saved = PipelineEntity.builder().id(99L).build();
    when(pipelineRepo.findByRepoIdAndPipelineName(any(), any()))
        .thenReturn(Optional.empty());
    when(pipelineRepo.save(any())).thenReturn(saved);

    Long result = service.upsertPipeline("deploy-prod", git);

    assertThat(result).isEqualTo(99L);
    verify(pipelineRepo).save(any(PipelineEntity.class));
  }

  @Test
  void upsertPipeline_shouldReturnNull_whenDbThrows() {
    when(pipelineRepo.findByRepoIdAndPipelineName(any(), any()))
        .thenThrow(new RuntimeException("DB down"));

    Long result = service.upsertPipeline("deploy-prod", git);

    assertThat(result).isNull();
  }

  // ── createPipelineRun ───────────────────────────────────────────────────────

  @Test
  void createPipelineRun_shouldSaveAndReturnEntity() {
    PipelineRunEntity saved = PipelineRunEntity.builder()
        .id(1L).pipelineId(10L).runNo(1).status(ExecutionStatus.RUNNING)
        .gitBranch("main").gitHash("a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2")
        .startTime(OffsetDateTime.now()).createdAt(OffsetDateTime.now())
        .updatedAt(OffsetDateTime.now()).build();
    when(pipelineRunRepo.save(any())).thenReturn(saved);

    PipelineRunEntity result = service.createPipelineRun(10L, git);

    assertThat(result).isNotNull();
    assertThat(result.getId()).isEqualTo(1L);
    assertThat(result.getRunNo()).isEqualTo(1);
    assertThat(result.getStatus()).isEqualTo(ExecutionStatus.RUNNING);
    verify(pipelineRunRepo).save(any(PipelineRunEntity.class));
  }

  @Test
  void createPipelineRun_shouldReturnNull_whenPipelineIdIsNull() {
    PipelineRunEntity result = service.createPipelineRun(null, git);

    assertThat(result).isNull();
    verify(pipelineRunRepo, never()).save(any());
  }

  @Test
  void createPipelineRun_shouldReturnNull_whenDbThrows() {
    when(pipelineRunRepo.save(any())).thenThrow(new RuntimeException("DB down"));

    PipelineRunEntity result = service.createPipelineRun(10L, git);

    assertThat(result).isNull();
  }

  // ── updatePipelineRun ───────────────────────────────────────────────────────

  @Test
  void updatePipelineRun_shouldUpdateStatusAndEndTime() {
    PipelineRunEntity entity = PipelineRunEntity.builder()
        .id(1L).pipelineId(10L).status(ExecutionStatus.RUNNING)
        .gitBranch("main").gitHash("a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2")
        .startTime(OffsetDateTime.now()).createdAt(OffsetDateTime.now())
        .updatedAt(OffsetDateTime.now()).build();
    when(pipelineRunRepo.findById(1L)).thenReturn(Optional.of(entity));
    when(pipelineRunRepo.save(any())).thenReturn(entity);

    service.updatePipelineRun(1L, ExecutionStatus.SUCCESS);

    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.SUCCESS);
    assertThat(entity.getEndTime()).isNotNull();
    verify(pipelineRunRepo).save(entity);
  }

  @Test
  void updatePipelineRun_shouldBeNoOp_whenRunIdIsNull() {
    service.updatePipelineRun(null, ExecutionStatus.SUCCESS);

    verify(pipelineRunRepo, never()).findById(any());
  }

  @Test
  void updatePipelineRun_shouldNotThrow_whenDbThrows() {
    when(pipelineRunRepo.findById(1L)).thenThrow(new RuntimeException("DB down"));

    service.updatePipelineRun(1L, ExecutionStatus.SUCCESS);
    // no exception — fail-open
  }

  // ── preCreateStagesAndJobs ──────────────────────────────────────────────────

  @Test
  void preCreateStagesAndJobs_shouldReturnPopulatedIdMap() {
    ExecutionPlan plan = buildPlan();

    StageRunEntity savedStage = StageRunEntity.builder()
        .id(5L).pipelineRunId(1L).stageName("build")
        .status(ExecutionStatus.PENDING).startTime(OffsetDateTime.now())
        .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
    JobRunEntity savedJob = JobRunEntity.builder()
        .id(20L).stageRunId(5L).jobName("compile")
        .status(ExecutionStatus.PENDING).startTime(OffsetDateTime.now())
        .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();

    when(stageRunRepo.save(any())).thenReturn(savedStage);
    when(jobRunRepo.save(any())).thenReturn(savedJob);

    Map<String, Map<String, Long>> result = service.preCreateStagesAndJobs(1L, plan);

    assertThat(result).containsKey("build");
    assertThat(result.get("build").get("__stageRunId__")).isEqualTo(5L);
    assertThat(result.get("build").get("compile")).isEqualTo(20L);
    verify(stageRunRepo).save(any(StageRunEntity.class));
    verify(jobRunRepo).save(any(JobRunEntity.class));
  }

  @Test
  void preCreateStagesAndJobs_shouldReturnEmptyMap_whenPipelineRunIdIsNull() {
    Map<String, Map<String, Long>> result = service.preCreateStagesAndJobs(null, buildPlan());

    assertThat(result).isEmpty();
    verify(stageRunRepo, never()).save(any());
    verify(jobRunRepo, never()).save(any());
  }

  @Test
  void preCreateStagesAndJobs_shouldReturnEmptyMap_whenDbThrows() {
    when(stageRunRepo.save(any())).thenThrow(new RuntimeException("DB down"));

    Map<String, Map<String, Long>> result = service.preCreateStagesAndJobs(1L, buildPlan());

    assertThat(result).isEmpty();
    // no exception — fail-open
  }

  // ── markStageRunning ────────────────────────────────────────────────────────

  @Test
  void markStageRunning_shouldUpdateStatusToRunning() {
    StageRunEntity entity = StageRunEntity.builder()
        .id(5L).pipelineRunId(1L).stageName("build")
        .status(ExecutionStatus.PENDING).startTime(OffsetDateTime.now())
        .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
    when(stageRunRepo.findById(5L)).thenReturn(Optional.of(entity));
    when(stageRunRepo.save(any())).thenReturn(entity);

    service.markStageRunning(5L);

    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.RUNNING);
    verify(stageRunRepo).save(entity);
  }

  @Test
  void markStageRunning_shouldBeNoOp_whenStageRunIdIsNull() {
    service.markStageRunning(null);

    verify(stageRunRepo, never()).findById(any());
  }

  @Test
  void markStageRunning_shouldNotThrow_whenDbThrows() {
    when(stageRunRepo.findById(5L)).thenThrow(new RuntimeException("DB down"));

    service.markStageRunning(5L);
    // no exception — fail-open
  }

  // ── updateStageRun ──────────────────────────────────────────────────────────

  @Test
  void updateStageRun_shouldUpdateStatusAndEndTime() {
    StageRunEntity entity = StageRunEntity.builder()
        .id(5L).pipelineRunId(1L).stageName("build")
        .status(ExecutionStatus.RUNNING).startTime(OffsetDateTime.now())
        .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
    when(stageRunRepo.findById(5L)).thenReturn(Optional.of(entity));
    when(stageRunRepo.save(any())).thenReturn(entity);

    service.updateStageRun(5L, ExecutionStatus.SUCCESS);

    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.SUCCESS);
    assertThat(entity.getEndTime()).isNotNull();
    verify(stageRunRepo).save(entity);
  }

  @Test
  void updateStageRun_shouldBeNoOp_whenStageRunIdIsNull() {
    service.updateStageRun(null, ExecutionStatus.SUCCESS);

    verify(stageRunRepo, never()).findById(any());
  }

  @Test
  void updateStageRun_shouldNotThrow_whenDbThrows() {
    when(stageRunRepo.findById(5L)).thenThrow(new RuntimeException("DB down"));

    service.updateStageRun(5L, ExecutionStatus.FAILED);
    // no exception — fail-open
  }

  // ── markJobRunning ──────────────────────────────────────────────────────────

  @Test
  void markJobRunning_shouldUpdateStatusToRunning() {
    JobRunEntity entity = JobRunEntity.builder()
        .id(20L).stageRunId(5L).jobName("compile")
        .status(ExecutionStatus.PENDING).startTime(OffsetDateTime.now())
        .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
    when(jobRunRepo.findById(20L)).thenReturn(Optional.of(entity));
    when(jobRunRepo.save(any())).thenReturn(entity);

    service.markJobRunning(20L);

    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.RUNNING);
    verify(jobRunRepo).save(entity);
  }

  @Test
  void markJobRunning_shouldBeNoOp_whenJobRunIdIsNull() {
    service.markJobRunning(null);

    verify(jobRunRepo, never()).findById(any());
  }

  @Test
  void markJobRunning_shouldNotThrow_whenDbThrows() {
    when(jobRunRepo.findById(20L)).thenThrow(new RuntimeException("DB down"));

    service.markJobRunning(20L);
    // no exception — fail-open
  }

  // ── updateJobRun ─────────────────────────────────────────────────────────────

  @Test
  void updateJobRun_shouldUpdateStatusAndEndTime() {
    JobRunEntity entity = JobRunEntity.builder()
        .id(20L).stageRunId(5L).jobName("compile")
        .status(ExecutionStatus.RUNNING).startTime(OffsetDateTime.now())
        .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
    when(jobRunRepo.findById(20L)).thenReturn(Optional.of(entity));
    when(jobRunRepo.save(any())).thenReturn(entity);

    service.updateJobRun(20L, ExecutionStatus.SUCCESS);

    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.SUCCESS);
    assertThat(entity.getEndTime()).isNotNull();
    verify(jobRunRepo).save(entity);
  }

  @Test
  void updateJobRun_shouldBeNoOp_whenJobRunIdIsNull() {
    service.updateJobRun(null, ExecutionStatus.SUCCESS);

    verify(jobRunRepo, never()).findById(any());
  }

  @Test
  void updateJobRun_shouldNotThrow_whenDbThrows() {
    when(jobRunRepo.findById(20L)).thenThrow(new RuntimeException("DB down"));

    service.updateJobRun(20L, ExecutionStatus.FAILED);
    // no exception — fail-open
  }

  // ── helpers ──────────────────────────────────────────────────────────────────

  /** Builds a minimal single-stage, single-job {@link ExecutionPlan} for testing. */
  private ExecutionPlan buildPlan() {
    Job job = Job.builder().name("compile").build();
    StageExecution stage = StageExecution.builder()
        .stageName("build")
        .jobs(List.of(job))
        .build();
    return ExecutionPlan.builder().stages(List.of(stage)).build();
  }
}