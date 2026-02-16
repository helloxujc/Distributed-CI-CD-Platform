package edu.northeastern.cs7580.cicd.executionservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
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
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class ExecutionServiceTest {

  private static final Path WORKSPACE = Path.of("tmp-workspace");

  @Mock
  private DockerExecutor dockerExecutor;

  @Mock
  private WorkspaceService workspaceService;

  @InjectMocks
  private ExecutionService executionService;

  @Test
  void testExecuteSequential_allJobsSucceed() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");

    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(completed("build"));
    when(dockerExecutor.executeJob(job2, WORKSPACE)).thenReturn(completed("test"));
    when(dockerExecutor.executeJob(job3, WORKSPACE)).thenReturn(completed("deploy"));

    ExecutionResult result = executionService.executeSequential(plan, meta);

    assertTrue(result.isSuccess());
    assertNull(result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());

    verify(dockerExecutor, times(3)).executeJob(any(Job.class), eq(WORKSPACE));
    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));

    assertTrue(result.getJobResults().stream().allMatch(r -> r.getStatus() == JobStatus.COMPLETED));
  }

  @Test
  void testExecuteSequential_firstJobFails() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");

    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(failed("build"));

    ExecutionResult result = executionService.executeSequential(plan, meta);

    assertFalse(result.isSuccess());
    assertEquals("build", result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());

    verify(dockerExecutor, times(1)).executeJob(any(Job.class), eq(WORKSPACE));
    verify(dockerExecutor).executeJob(job1, WORKSPACE);
    verify(dockerExecutor, never()).executeJob(job2, WORKSPACE);
    verify(dockerExecutor, never()).executeJob(job3, WORKSPACE);

    assertEquals(JobStatus.FAILED, result.getJobResults().get(0).getStatus());
    assertEquals(JobStatus.SKIPPED, result.getJobResults().get(1).getStatus());
    assertEquals(JobStatus.SKIPPED, result.getJobResults().get(2).getStatus());

    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  @Test
  void testExecuteSequential_middleJobFails() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");

    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(completed("build"));
    when(dockerExecutor.executeJob(job2, WORKSPACE)).thenReturn(failed("test"));

    ExecutionResult result = executionService.executeSequential(plan, meta);

    assertFalse(result.isSuccess());
    assertEquals("test", result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());

    assertEquals(JobStatus.COMPLETED, result.getJobResults().get(0).getStatus());
    assertEquals(JobStatus.FAILED, result.getJobResults().get(1).getStatus());
    assertEquals(JobStatus.SKIPPED, result.getJobResults().get(2).getStatus());

    verify(dockerExecutor, times(2)).executeJob(any(Job.class), eq(WORKSPACE));
    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  @Test
  void testExecuteSequential_lastJobFails() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");

    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(completed("build"));
    when(dockerExecutor.executeJob(job2, WORKSPACE)).thenReturn(completed("test"));
    when(dockerExecutor.executeJob(job3, WORKSPACE)).thenReturn(failed("deploy"));

    ExecutionResult result = executionService.executeSequential(plan, meta);

    assertFalse(result.isSuccess());
    assertEquals("deploy", result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());

    assertEquals(JobStatus.COMPLETED, result.getJobResults().get(0).getStatus());
    assertEquals(JobStatus.COMPLETED, result.getJobResults().get(1).getStatus());
    assertEquals(JobStatus.FAILED, result.getJobResults().get(2).getStatus());

    verify(dockerExecutor, times(3)).executeJob(any(Job.class), eq(WORKSPACE));
    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  @Test
  void testExecuteSequential_singleJobSuccess() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    ExecutionPlan plan = planWithJobs(job1);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(completed("build"));

    ExecutionResult result = executionService.executeSequential(plan, meta);

    assertTrue(result.isSuccess());
    assertNull(result.getFailedJobName());
    assertEquals(1, result.getJobResults().size());

    verify(dockerExecutor, times(1)).executeJob(job1, WORKSPACE);
    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  @Test
  void testExecuteSequential_singleJobFailure() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    ExecutionPlan plan = planWithJobs(job1);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(failed("build"));

    ExecutionResult result = executionService.executeSequential(plan, meta);

    assertFalse(result.isSuccess());
    assertEquals("build", result.getFailedJobName());
    assertEquals(1, result.getJobResults().size());
    assertEquals(JobStatus.FAILED, result.getJobResults().get(0).getStatus());

    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  @Test
  void testExecuteSequential_multipleStages() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");
    Job job4 = job("integration-test");

    ExecutionPlan plan = planWithTwoStages(List.of(job1, job2), List.of(job3, job4));

    when(dockerExecutor.executeJob(any(Job.class), eq(WORKSPACE))).thenReturn(completed("job"));

    ExecutionResult result = executionService.executeSequential(plan, meta);

    assertTrue(result.isSuccess());
    assertEquals(4, result.getJobResults().size());

    verify(dockerExecutor, times(4)).executeJob(any(Job.class), eq(WORKSPACE));
    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  @Test
  void testExecuteSequential_verifyJobExecutionOrder() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");

    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(any(Job.class), eq(WORKSPACE))).thenReturn(completed("job"));

    executionService.executeSequential(plan, meta);

    var order = inOrder(dockerExecutor);
    order.verify(dockerExecutor).executeJob(job1, WORKSPACE);
    order.verify(dockerExecutor).executeJob(job2, WORKSPACE);
    order.verify(dockerExecutor).executeJob(job3, WORKSPACE);

    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  @Test
  void testSkipRemainingJobs_correctOutputMessage() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");

    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE)).thenReturn(completed("build"));
    when(dockerExecutor.executeJob(job2, WORKSPACE)).thenReturn(failed("test"));

    ExecutionResult result = executionService.executeSequential(plan, meta);

    JobResult skippedJob = result.getJobResults().get(2);
    assertEquals(JobStatus.SKIPPED, skippedJob.getStatus());
    assertEquals("Job skipped due to previous job failure", skippedJob.getOutput());
    assertEquals(0, skippedJob.getExitCode());
    assertNull(skippedJob.getExecutionTime());

    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  @Test
  void testExecuteSequential_dockerExceptionTreatedAsFailure() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    ExecutionPlan plan = planWithJobs(job1);

    when(dockerExecutor.executeJob(job1, WORKSPACE))
        .thenThrow(new RuntimeException("boom"));

    ExecutionResult result = executionService.executeSequential(plan, meta);

    assertFalse(result.isSuccess());
    assertEquals("build", result.getFailedJobName());
    assertEquals(1, result.getJobResults().size());

    JobResult first = result.getJobResults().get(0);
    assertEquals(JobStatus.FAILED, first.getStatus());
    assertEquals(1, first.getExitCode());
    assertTrue(first.getOutput().contains("Docker execution error"));

    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  @Test
  void testExecuteSequential_dockerExceptionSkipsRemainingJobs() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    Job job2 = job("test");
    Job job3 = job("deploy");
    ExecutionPlan plan = planWithJobs(job1, job2, job3);

    when(dockerExecutor.executeJob(job1, WORKSPACE))
        .thenThrow(new RuntimeException("boom"));

    ExecutionResult result = executionService.executeSequential(plan, meta);

    assertFalse(result.isSuccess());
    assertEquals("build", result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());

    assertEquals(JobStatus.FAILED, result.getJobResults().get(0).getStatus());
    assertSkipped(result.getJobResults().get(1));
    assertSkipped(result.getJobResults().get(2));

    verify(dockerExecutor, times(1)).executeJob(any(Job.class), eq(WORKSPACE));
    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  @Test
  void testExecuteSequential_workspaceAlwaysCleanedWhenDockerThrows() {
    GitMetadata meta = defaultMeta();
    when(workspaceService.prepareWorkspace(eq(meta))).thenReturn(WORKSPACE);

    Job job1 = job("build");
    ExecutionPlan plan = planWithJobs(job1);

    when(dockerExecutor.executeJob(job1, WORKSPACE))
        .thenThrow(new RuntimeException("boom"));

    executionService.executeSequential(plan, meta);

    verify(workspaceService, times(1)).cleanupWorkspace(eq(WORKSPACE));
  }

  private void assertSkipped(JobResult r) {
    assertEquals(JobStatus.SKIPPED, r.getStatus());
    assertEquals(0, r.getExitCode());
    assertNull(r.getExecutionTime());
  }
  
  private GitMetadata defaultMeta() {
    // MINIMAL CHANGE: use builder to avoid relying on setters.
    return GitMetadata.builder()
        .repositoryUrl("repo")
        .branch("main")
        .commitHash("abc")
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
    StageExecution stage1 = StageExecution.builder()
        .stageName("stage1")
        .jobs(stage1Jobs)
        .build();
    StageExecution stage2 = StageExecution.builder()
        .stageName("stage2")
        .jobs(stage2Jobs)
        .build();
    return ExecutionPlan.builder()
        .stages(List.of(stage1, stage2))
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
        .jobName(jobName)
        .status(JobStatus.COMPLETED)
        .output("Success")
        .exitCode(0)
        .executionTime(Duration.ofSeconds(10))
        .build();
  }

  private JobResult failed(String jobName) {
    return JobResult.builder()
        .jobName(jobName)
        .status(JobStatus.FAILED)
        .output("Failed")
        .exitCode(1)
        .executionTime(Duration.ofSeconds(5))
        .build();
  }
}
