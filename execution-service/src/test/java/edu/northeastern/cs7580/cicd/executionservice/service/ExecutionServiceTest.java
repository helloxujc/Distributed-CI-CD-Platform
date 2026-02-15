package edu.northeastern.cs7580.cicd.executionservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.northeastern.cs7580.cicd.executionservice.executor.DockerExecutor;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobStatus;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import edu.northeastern.cs7580.cicd.pipelinelib.model.StageExecution;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for {@link ExecutionService}.
 */
@ExtendWith(MockitoExtension.class)
class ExecutionServiceTest {

  @Mock
  private DockerExecutor dockerExecutor;

  @Mock
  private ExecutionPlan executionPlan;

  @InjectMocks
  private ExecutionService executionService;

  private Job job1;
  private Job job2;
  private Job job3;

  @Test
  void testExecuteSequential_allJobsSucceed() {
    job1 = mock(Job.class);
    job2 = mock(Job.class);
    job3 = mock(Job.class);

    when(job1.getName()).thenReturn("build");
    when(job2.getName()).thenReturn("test");
    when(job3.getName()).thenReturn("deploy");
    // Arrange
    StageExecution stage = mock(StageExecution.class);
    when(stage.getJobs()).thenReturn(Arrays.asList(job1, job2, job3));
    when(executionPlan.getStages()).thenReturn(Collections.singletonList(stage));

    JobResult result1 = createCompletedResult("build");
    JobResult result2 = createCompletedResult("test");
    JobResult result3 = createCompletedResult("deploy");

    when(dockerExecutor.executeJob(job1)).thenReturn(result1);
    when(dockerExecutor.executeJob(job2)).thenReturn(result2);
    when(dockerExecutor.executeJob(job3)).thenReturn(result3);

    // Act
    ExecutionResult result = executionService.executeSequential(executionPlan);

    // Assert
    assertTrue(result.isSuccess());
    assertNull(result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());
    verify(dockerExecutor, times(3)).executeJob(any(Job.class));

    // Verify all jobs executed in order
    assertTrue(result.getJobResults().stream()
        .allMatch(r -> r.getStatus() == JobStatus.COMPLETED));
  }

  @Test
  void testExecuteSequential_firstJobFails() {
    job1 = mock(Job.class);
    job2 = mock(Job.class);
    job3 = mock(Job.class);

    when(job1.getName()).thenReturn("build");
    when(job2.getName()).thenReturn("test");
    when(job3.getName()).thenReturn("deploy");
    // Arrange
    StageExecution stage = mock(StageExecution.class);
    when(stage.getJobs()).thenReturn(Arrays.asList(job1, job2, job3));
    when(executionPlan.getStages()).thenReturn(Collections.singletonList(stage));

    JobResult failedResult = createFailedResult("build");
    when(dockerExecutor.executeJob(job1)).thenReturn(failedResult);

    // Act
    ExecutionResult result = executionService.executeSequential(executionPlan);

    // Assert
    assertFalse(result.isSuccess());
    assertEquals("build", result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());

    // Verify only first job executed
    verify(dockerExecutor, times(1)).executeJob(any(Job.class));
    verify(dockerExecutor).executeJob(job1);
    verify(dockerExecutor, never()).executeJob(job2);
    verify(dockerExecutor, never()).executeJob(job3);

    // Verify remaining jobs are skipped
    assertEquals(JobStatus.FAILED, result.getJobResults().get(0).getStatus());
    assertEquals(JobStatus.SKIPPED, result.getJobResults().get(1).getStatus());
    assertEquals(JobStatus.SKIPPED, result.getJobResults().get(2).getStatus());
  }

  @Test
  void testExecuteSequential_middleJobFails() {
    job1 = mock(Job.class);
    job2 = mock(Job.class);
    job3 = mock(Job.class);

    when(job1.getName()).thenReturn("build");
    when(job2.getName()).thenReturn("test");
    when(job3.getName()).thenReturn("deploy");
    // Arrange
    StageExecution stage = mock(StageExecution.class);
    when(stage.getJobs()).thenReturn(Arrays.asList(job1, job2, job3));
    when(executionPlan.getStages()).thenReturn(Collections.singletonList(stage));

    JobResult result1 = createCompletedResult("build");
    JobResult result2 = createFailedResult("test");

    when(dockerExecutor.executeJob(job1)).thenReturn(result1);
    when(dockerExecutor.executeJob(job2)).thenReturn(result2);

    // Act
    ExecutionResult result = executionService.executeSequential(executionPlan);

    // Assert
    assertFalse(result.isSuccess());
    assertEquals("test", result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());

    // Verify first two jobs executed, third skipped
    verify(dockerExecutor, times(2)).executeJob(any(Job.class));
    assertEquals(JobStatus.COMPLETED, result.getJobResults().get(0).getStatus());
    assertEquals(JobStatus.FAILED, result.getJobResults().get(1).getStatus());
    assertEquals(JobStatus.SKIPPED, result.getJobResults().get(2).getStatus());
  }

  @Test
  void testExecuteSequential_lastJobFails() {
    job1 = mock(Job.class);
    job2 = mock(Job.class);
    job3 = mock(Job.class);

    when(job1.getName()).thenReturn("build");
    when(job2.getName()).thenReturn("test");
    when(job3.getName()).thenReturn("deploy");
    // Arrange
    StageExecution stage = mock(StageExecution.class);
    when(stage.getJobs()).thenReturn(Arrays.asList(job1, job2, job3));
    when(executionPlan.getStages()).thenReturn(Collections.singletonList(stage));

    JobResult result1 = createCompletedResult("build");
    JobResult result2 = createCompletedResult("test");
    JobResult result3 = createFailedResult("deploy");

    when(dockerExecutor.executeJob(job1)).thenReturn(result1);
    when(dockerExecutor.executeJob(job2)).thenReturn(result2);
    when(dockerExecutor.executeJob(job3)).thenReturn(result3);

    // Act
    ExecutionResult result = executionService.executeSequential(executionPlan);

    // Assert
    assertFalse(result.isSuccess());
    assertEquals("deploy", result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());

    // Verify all three jobs executed
    verify(dockerExecutor, times(3)).executeJob(any(Job.class));
    assertEquals(JobStatus.COMPLETED, result.getJobResults().get(0).getStatus());
    assertEquals(JobStatus.COMPLETED, result.getJobResults().get(1).getStatus());
    assertEquals(JobStatus.FAILED, result.getJobResults().get(2).getStatus());
  }

  @Test
  void testExecuteSequential_singleJobSuccess() {
    job1 = mock(Job.class);
    when(job1.getName()).thenReturn("build");
    // Arrange
    StageExecution stage = mock(StageExecution.class);
    when(stage.getJobs()).thenReturn(Collections.singletonList(job1));
    when(executionPlan.getStages()).thenReturn(Collections.singletonList(stage));

    JobResult result1 = createCompletedResult("build");
    when(dockerExecutor.executeJob(job1)).thenReturn(result1);

    // Act
    ExecutionResult result = executionService.executeSequential(executionPlan);

    // Assert
    assertTrue(result.isSuccess());
    assertNull(result.getFailedJobName());
    assertEquals(1, result.getJobResults().size());
    verify(dockerExecutor, times(1)).executeJob(job1);
  }

  @Test
  void testExecuteSequential_singleJobFailure() {
    job1 = mock(Job.class);
    when(job1.getName()).thenReturn("build");
    // Arrange
    StageExecution stage = mock(StageExecution.class);
    when(stage.getJobs()).thenReturn(Collections.singletonList(job1));
    when(executionPlan.getStages()).thenReturn(Collections.singletonList(stage));

    JobResult failedResult = createFailedResult("build");
    when(dockerExecutor.executeJob(job1)).thenReturn(failedResult);

    // Act
    ExecutionResult result = executionService.executeSequential(executionPlan);

    // Assert
    assertFalse(result.isSuccess());
    assertEquals("build", result.getFailedJobName());
    assertEquals(1, result.getJobResults().size());
    assertEquals(JobStatus.FAILED, result.getJobResults().get(0).getStatus());
  }

  @Test
  void testExecuteSequential_multipleStages() {
    job1 = mock(Job.class);
    job2 = mock(Job.class);
    job3 = mock(Job.class);

    when(job1.getName()).thenReturn("build");
    when(job2.getName()).thenReturn("test");
    when(job3.getName()).thenReturn("deploy");
    // Arrange
    Job job4 = mock(Job.class);
    when(job4.getName()).thenReturn("integration-test");

    StageExecution stage1 = mock(StageExecution.class);
    StageExecution stage2 = mock(StageExecution.class);

    when(stage1.getJobs()).thenReturn(Arrays.asList(job1, job2));
    when(stage2.getJobs()).thenReturn(Arrays.asList(job3, job4));
    when(executionPlan.getStages()).thenReturn(Arrays.asList(stage1, stage2));

    when(dockerExecutor.executeJob(any(Job.class)))
        .thenReturn(createCompletedResult("job"));

    // Act
    ExecutionResult result = executionService.executeSequential(executionPlan);

    // Assert
    assertTrue(result.isSuccess());
    assertEquals(4, result.getJobResults().size());
    verify(dockerExecutor, times(4)).executeJob(any(Job.class));
  }

  @Test
  void testExecuteSequential_verifyJobExecutionOrder() {
    job1 = mock(Job.class);
    job2 = mock(Job.class);
    job3 = mock(Job.class);

    when(job1.getName()).thenReturn("build");
    when(job2.getName()).thenReturn("test");
    when(job3.getName()).thenReturn("deploy");
    // Arrange
    StageExecution stage = mock(StageExecution.class);
    when(stage.getJobs()).thenReturn(Arrays.asList(job1, job2, job3));
    when(executionPlan.getStages()).thenReturn(Collections.singletonList(stage));

    when(dockerExecutor.executeJob(any(Job.class)))
        .thenReturn(createCompletedResult("job"));

    // Act
    executionService.executeSequential(executionPlan);

    // Assert - verify jobs executed in order
    var inOrder = inOrder(dockerExecutor);
    inOrder.verify(dockerExecutor).executeJob(job1);
    inOrder.verify(dockerExecutor).executeJob(job2);
    inOrder.verify(dockerExecutor).executeJob(job3);
  }

  @Test
  void testSkipRemainingJobs_correctOutputMessage() {
    job1 = mock(Job.class);
    job2 = mock(Job.class);
    job3 = mock(Job.class);

    when(job1.getName()).thenReturn("build");
    when(job2.getName()).thenReturn("test");
    when(job3.getName()).thenReturn("deploy");
    // Arrange
    StageExecution stage = mock(StageExecution.class);
    when(stage.getJobs()).thenReturn(Arrays.asList(job1, job2, job3));
    when(executionPlan.getStages()).thenReturn(Collections.singletonList(stage));

    JobResult result1 = createCompletedResult("build");
    JobResult result2 = createFailedResult("test");

    when(dockerExecutor.executeJob(job1)).thenReturn(result1);
    when(dockerExecutor.executeJob(job2)).thenReturn(result2);

    // Act
    ExecutionResult result = executionService.executeSequential(executionPlan);

    // Assert
    JobResult skippedJob = result.getJobResults().get(2);
    assertEquals(JobStatus.SKIPPED, skippedJob.getStatus());
    assertEquals("Job skipped due to previous job failure", skippedJob.getOutput());
    assertEquals(0, skippedJob.getExitCode());
    assertNull(skippedJob.getExecutionTime());
  }

  // Helper methods
  private JobResult createCompletedResult(String jobName) {
    return JobResult.builder()
        .jobName(jobName)
        .status(JobStatus.COMPLETED)
        .output("Success")
        .exitCode(0)
        .executionTime(Duration.ofSeconds(10))
        .build();
  }

  private JobResult createFailedResult(String jobName) {
    return JobResult.builder()
        .jobName(jobName)
        .status(JobStatus.FAILED)
        .output("Failed")
        .exitCode(1)
        .executionTime(Duration.ofSeconds(5))
        .build();
  }
}