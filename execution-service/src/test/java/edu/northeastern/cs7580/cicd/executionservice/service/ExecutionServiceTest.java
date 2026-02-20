package edu.northeastern.cs7580.cicd.executionservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
import edu.northeastern.cs7580.cicd.executionservice.entity.PipelineRunEntity;
import edu.northeastern.cs7580.cicd.executionservice.executor.DockerExecutor;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobStatus;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import edu.northeastern.cs7580.cicd.pipelinelib.model.StageExecution;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for {@link ExecutionService}.
 *
 * <p>These tests validate that the service:
 * <ul>
 *   <li>Prepares a workspace once per execution.</li>
 *   <li>Executes jobs in topological order via {@link DockerExecutor}.</li>
 *   <li>Stops on first failure and marks remaining jobs as SKIPPED.</li>
 *   <li>Always cleans up the prepared workspace.</li>
 *   <li>Persists execution records via {@link ExecutionPersistenceService}.</li>
 *   <li>Returns the {@code run_no} from the DB via {@link ExecutionResult#getRunNumber()}.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class ExecutionServiceTest {

  private static final Path WORKSPACE = Path.of("tmp-workspace");
  private static final String PIPELINE_NAME = "test-pipeline";

  @Mock private DockerExecutor dockerExecutor;
  @Mock private WorkspaceService workspaceService;
  @Mock private ExecutionPersistenceService persistenceService;

  private ExecutionService executionService;

  @BeforeEach
  void setUp() {
    executionService = new ExecutionService(dockerExecutor, workspaceService, persistenceService);

    // default stubs for persistence — override per test if needed
    when(persistenceService.upsertPipeline(anyString(), any())).thenReturn(1L);
    when(persistenceService.createPipelineRun(any(), any())).thenReturn(
        PipelineRunEntity.builder().id(10L).runNo(1).build());
    when(persistenceService.createStageRun(any(), any())).thenReturn(100L);
    when(persistenceService.createJobRun(any(), any())).thenReturn(1000L);
  }

  // ── success scenarios ──────────────────────────────────────────────────────

  @Test
  void executeSequential_allJobsSucceed() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");
    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(completed("build"));
    when(dockerExecutor.executeJob(job2, WORKSPACE)).thenReturn(completed("test"));
    when(dockerExecutor.executeJob(job3, WORKSPACE)).thenReturn(completed("deploy"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.getFailedJobName()).isNull();
    assertThat(result.getJobResults()).hasSize(3);
    assertThat(result.getJobResults()).allMatch(r -> r.getStatus() == JobStatus.COMPLETED);

    verify(dockerExecutor, times(3)).executeJob(any(Job.class), eq(WORKSPACE));
    verify(workspaceService).cleanupWorkspace(WORKSPACE);
  }

  @Test
  void executeSequential_shouldReturnRunNumberFromDb() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);
    when(persistenceService.createPipelineRun(any(), any())).thenReturn(
        PipelineRunEntity.builder().id(10L).runNo(5).build());

    ExecutionPlan plan = planWithJobs(job("build"));
    when(dockerExecutor.executeJob(any(), eq(WORKSPACE))).thenReturn(completed("build"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    assertThat(result.getRunNumber()).isEqualTo(5);
  }

  @Test
  void executeSequential_shouldReturnZeroRunNumber_whenPipelineRunIsNull() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);
    when(persistenceService.createPipelineRun(any(), any())).thenReturn(null);

    ExecutionPlan plan = planWithJobs(job("build"));
    when(dockerExecutor.executeJob(any(), eq(WORKSPACE))).thenReturn(completed("build"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    assertThat(result.getRunNumber()).isEqualTo(0);
  }

  @Test
  void executeSequential_singleJobSuccess() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    ExecutionPlan plan = planWithJobs(job1);
    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(completed("build"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.getJobResults()).hasSize(1);
    verify(workspaceService).cleanupWorkspace(WORKSPACE);
  }

  // ── failure scenarios ──────────────────────────────────────────────────────

  @Test
  void executeSequential_firstJobFails_remainingSkipped() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");
    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(failed("build"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    assertThat(result.isSuccess()).isFalse();
    assertThat(result.getFailedJobName()).isEqualTo("build");
    assertThat(result.getJobResults().get(0).getStatus()).isEqualTo(JobStatus.FAILED);
    assertThat(result.getJobResults().get(1).getStatus()).isEqualTo(JobStatus.SKIPPED);
    assertThat(result.getJobResults().get(2).getStatus()).isEqualTo(JobStatus.SKIPPED);

    verify(dockerExecutor, times(1)).executeJob(any(), any());
    verify(dockerExecutor, never()).executeJob(job2, WORKSPACE);
    verify(dockerExecutor, never()).executeJob(job3, WORKSPACE);
    verify(workspaceService).cleanupWorkspace(WORKSPACE);
  }

  @Test
  void executeSequential_middleJobFails() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");
    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(completed("build"));
    when(dockerExecutor.executeJob(job2, WORKSPACE)).thenReturn(failed("test"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    assertThat(result.isSuccess()).isFalse();
    assertThat(result.getFailedJobName()).isEqualTo("test");
    assertThat(result.getJobResults().get(0).getStatus()).isEqualTo(JobStatus.COMPLETED);
    assertThat(result.getJobResults().get(1).getStatus()).isEqualTo(JobStatus.FAILED);
    assertThat(result.getJobResults().get(2).getStatus()).isEqualTo(JobStatus.SKIPPED);

    verify(dockerExecutor, times(2)).executeJob(any(), any());
    verify(workspaceService).cleanupWorkspace(WORKSPACE);
  }

  @Test
  void executeSequential_lastJobFails() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");
    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(completed("build"));
    when(dockerExecutor.executeJob(job2, WORKSPACE)).thenReturn(completed("test"));
    when(dockerExecutor.executeJob(job3, WORKSPACE)).thenReturn(failed("deploy"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    assertThat(result.isSuccess()).isFalse();
    assertThat(result.getFailedJobName()).isEqualTo("deploy");
    assertThat(result.getJobResults()).allSatisfy(r ->
        assertThat(r.getStatus()).isNotEqualTo(JobStatus.SKIPPED));
    verify(dockerExecutor, times(3)).executeJob(any(), any());
  }

  @Test
  void executeSequential_skippedJob_shouldHaveCorrectOutputAndExitCode() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    ExecutionPlan plan = planWithJobs(job1, job2);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(failed("build"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    JobResult skipped = result.getJobResults().get(1);
    assertThat(skipped.getStatus()).isEqualTo(JobStatus.SKIPPED);
    assertThat(skipped.getOutput()).isEqualTo("Job skipped due to previous job failure");
    assertThat(skipped.getExitCode()).isEqualTo(0);
    assertThat(skipped.getExecutionTime()).isNull();
  }

  // ── docker exception ───────────────────────────────────────────────────────

  @Test
  void executeSequential_dockerException_treatedAsFailure() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    ExecutionPlan plan = planWithJobs(job1);
    when(dockerExecutor.executeJob(job1, WORKSPACE))
        .thenThrow(new RuntimeException("boom"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    assertThat(result.isSuccess()).isFalse();
    assertThat(result.getFailedJobName()).isEqualTo("build");

    JobResult first = result.getJobResults().get(0);
    assertThat(first.getStatus()).isEqualTo(JobStatus.FAILED);
    assertThat(first.getExitCode()).isEqualTo(1);
    assertThat(first.getOutput()).contains("Docker execution error");
  }

  @Test
  void executeSequential_dockerException_skipsRemainingJobs() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");
    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE))
        .thenThrow(new RuntimeException("boom"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    assertThat(result.getJobResults().get(0).getStatus()).isEqualTo(JobStatus.FAILED);
    assertThat(result.getJobResults().get(1).getStatus()).isEqualTo(JobStatus.SKIPPED);
    assertThat(result.getJobResults().get(2).getStatus()).isEqualTo(JobStatus.SKIPPED);

    verify(dockerExecutor, times(1)).executeJob(any(), any());
    verify(workspaceService).cleanupWorkspace(WORKSPACE);
  }

  // ── workspace cleanup ──────────────────────────────────────────────────────

  @Test
  void executeSequential_workspaceAlwaysCleaned_evenOnDockerException() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    ExecutionPlan plan = planWithJobs(job1);
    when(dockerExecutor.executeJob(job1, WORKSPACE))
        .thenThrow(new RuntimeException("boom"));

    executionService.executeSequential(plan, meta, PIPELINE_NAME);

    verify(workspaceService).cleanupWorkspace(WORKSPACE);
  }

  // ── multiple stages ────────────────────────────────────────────────────────

  @Test
  void executeSequential_multipleStages_allSucceed() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");
    Job job4 = job("notify");
    ExecutionPlan plan = planWithTwoStages(List.of(job1, job2), List.of(job3, job4));

    when(dockerExecutor.executeJob(any(), eq(WORKSPACE))).thenReturn(completed("job"));

    ExecutionResult result = executionService.executeSequential(plan, meta, PIPELINE_NAME);

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.getJobResults()).hasSize(4);
    verify(dockerExecutor, times(4)).executeJob(any(), any());
  }

  // ── execution order ────────────────────────────────────────────────────────

  @Test
  void executeSequential_jobsExecutedInOrder() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");
    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(any(), eq(WORKSPACE))).thenReturn(completed("job"));

    executionService.executeSequential(plan, meta, PIPELINE_NAME);

    var order = inOrder(dockerExecutor);
    order.verify(dockerExecutor).executeJob(job1, WORKSPACE);
    order.verify(dockerExecutor).executeJob(job2, WORKSPACE);
    order.verify(dockerExecutor).executeJob(job3, WORKSPACE);
  }

  // ── persistence integration ────────────────────────────────────────────────

  @Test
  void executeSequential_shouldCallPersistenceInCorrectOrder() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    ExecutionPlan plan = planWithJobs(job1);
    when(dockerExecutor.executeJob(any(), eq(WORKSPACE))).thenReturn(completed("build"));

    executionService.executeSequential(plan, meta, PIPELINE_NAME);

    var order = inOrder(persistenceService);
    order.verify(persistenceService).upsertPipeline(eq(PIPELINE_NAME), eq(meta));
    order.verify(persistenceService).createPipelineRun(eq(1L), eq(meta));
    order.verify(persistenceService).createStageRun(eq(10L), anyString());
    order.verify(persistenceService).createJobRun(eq(100L), eq("build"));
    order.verify(persistenceService).updateJobRun(eq(1000L), anyString());
    order.verify(persistenceService).updateStageRun(eq(100L), anyString());
    order.verify(persistenceService).updatePipelineRun(eq(10L), anyString());
  }

  // ── helpers ────────────────────────────────────────────────────────────────

  private GitMetadata defaultMeta() {
    return GitMetadata.builder()
        .repositoryUrl("https://github.com/org/repo.git")
        .branch("main")
        .commitHash("a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2")
        .build();
  }

  private ExecutionPlan planWithJobs(Job... jobs) {
    StageExecution stage = StageExecution.builder()
        .stageName("stage")
        .jobs(List.of(jobs))
        .build();
    return ExecutionPlan.builder()
        .stages(List.of(stage))
        .jobDependencies(Map.of())
        .build();
  }

  private ExecutionPlan planWithTwoStages(List<Job> stage1Jobs, List<Job> stage2Jobs) {
    return ExecutionPlan.builder()
        .stages(List.of(
            StageExecution.builder().stageName("stage1").jobs(stage1Jobs).build(),
            StageExecution.builder().stageName("stage2").jobs(stage2Jobs).build()
        ))
        .jobDependencies(Map.of())
        .build();
  }

  private Job job(String name) {
    return Job.builder()
        .name(name)
        .image("alpine:latest")
        .script(List.of("echo hi"))
        .needs(List.of())
        .build();
  }

  private JobResult completed(String jobName) {
    return JobResult.builder()
        .jobName(jobName).status(JobStatus.COMPLETED)
        .output("Success").exitCode(0).executionTime(Duration.ofSeconds(10))
        .build();
  }

  private JobResult failed(String jobName) {
    return JobResult.builder()
        .jobName(jobName).status(JobStatus.FAILED)
        .output("Failed").exitCode(1).executionTime(Duration.ofSeconds(5))
        .build();
  }
}