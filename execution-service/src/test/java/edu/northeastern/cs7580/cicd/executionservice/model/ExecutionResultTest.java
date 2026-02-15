package edu.northeastern.cs7580.cicd.executionservice.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExecutionResultTest {

  @Test
  void testBuilder_successfulExecution() {
    // Arrange
    JobResult job1 = createCompletedJob("build");
    JobResult job2 = createCompletedJob("test");
    JobResult job3 = createCompletedJob("deploy");

    // Act
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Arrays.asList(job1, job2, job3))
        .success(true)
        .failedJobName(null)
        .build();

    // Assert
    assertTrue(result.isSuccess());
    assertNull(result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());
    assertTrue(result.getJobResults().stream()
        .allMatch(j -> j.getStatus() == JobStatus.COMPLETED));
  }

  @Test
  void testBuilder_failedExecution() {
    // Arrange
    JobResult job1 = createCompletedJob("build");
    JobResult job2 = createFailedJob("test");
    JobResult job3 = createSkippedJob("deploy");

    // Act
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Arrays.asList(job1, job2, job3))
        .success(false)
        .failedJobName("test")
        .build();

    // Assert
    assertFalse(result.isSuccess());
    assertEquals("test", result.getFailedJobName());
    assertEquals(3, result.getJobResults().size());
    assertEquals(JobStatus.COMPLETED, result.getJobResults().get(0).getStatus());
    assertEquals(JobStatus.FAILED, result.getJobResults().get(1).getStatus());
    assertEquals(JobStatus.SKIPPED, result.getJobResults().get(2).getStatus());
  }

  @Test
  void testBuilder_singleJobSuccess() {
    // Arrange
    JobResult job = createCompletedJob("build");

    // Act
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Collections.singletonList(job))
        .success(true)
        .failedJobName(null)
        .build();

    // Assert
    assertTrue(result.isSuccess());
    assertNull(result.getFailedJobName());
    assertEquals(1, result.getJobResults().size());
  }

  @Test
  void testBuilder_singleJobFailure() {
    // Arrange
    JobResult job = createFailedJob("build");

    // Act
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Collections.singletonList(job))
        .success(false)
        .failedJobName("build")
        .build();

    // Assert
    assertFalse(result.isSuccess());
    assertEquals("build", result.getFailedJobName());
    assertEquals(1, result.getJobResults().size());
  }

  @Test
  void testNoArgsConstructor() {
    // Act
    ExecutionResult result = new ExecutionResult();

    // Assert
    assertNull(result.getJobResults());
    assertFalse(result.isSuccess());
    assertNull(result.getFailedJobName());
  }

  @Test
  void testAllArgsConstructor() {
    // Arrange
    List<JobResult> jobs = Arrays.asList(
        createCompletedJob("build"),
        createCompletedJob("test")
    );

    // Act
    ExecutionResult result = new ExecutionResult(jobs, true, null);

    // Assert
    assertEquals(jobs, result.getJobResults());
    assertTrue(result.isSuccess());
    assertNull(result.getFailedJobName());
  }

  @Test
  void testSetters() {
    // Arrange
    ExecutionResult result = new ExecutionResult();
    List<JobResult> jobs = Arrays.asList(createCompletedJob("test"));

    // Act
    result.setJobResults(jobs);
    result.setSuccess(true);
    result.setFailedJobName(null);

    // Assert
    assertEquals(jobs, result.getJobResults());
    assertTrue(result.isSuccess());
    assertNull(result.getFailedJobName());
  }

  @Test
  void testEquals_sameValues() {
    // Arrange
    List<JobResult> jobs = Arrays.asList(createCompletedJob("test"));

    ExecutionResult result1 = ExecutionResult.builder()
        .jobResults(jobs)
        .success(true)
        .failedJobName(null)
        .build();

    ExecutionResult result2 = ExecutionResult.builder()
        .jobResults(jobs)
        .success(true)
        .failedJobName(null)
        .build();

    // Assert
    assertEquals(result1, result2);
    assertEquals(result1.hashCode(), result2.hashCode());
  }

  @Test
  void testEquals_differentSuccess() {
    // Arrange
    List<JobResult> jobs = Arrays.asList(createCompletedJob("test"));

    ExecutionResult result1 = ExecutionResult.builder()
        .jobResults(jobs)
        .success(true)
        .build();

    ExecutionResult result2 = ExecutionResult.builder()
        .jobResults(jobs)
        .success(false)
        .build();

    // Assert
    assertNotEquals(result1, result2);
  }

  @Test
  void testToString() {
    // Arrange
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Arrays.asList(createCompletedJob("build")))
        .success(true)
        .failedJobName(null)
        .build();

    // Act
    String toString = result.toString();

    // Assert
    assertTrue(toString.contains("success=true"));
  }

  @Test
  void testBuilder_emptyJobList() {
    // Act
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Collections.emptyList())
        .success(true)
        .failedJobName(null)
        .build();

    // Assert
    assertNotNull(result.getJobResults());
    assertTrue(result.getJobResults().isEmpty());
  }

  @Test
  void testBuilder_multipleSkippedJobs() {
    // Arrange
    JobResult job1 = createCompletedJob("build");
    JobResult job2 = createFailedJob("test");
    JobResult job3 = createSkippedJob("lint");
    JobResult job4 = createSkippedJob("deploy");

    // Act
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Arrays.asList(job1, job2, job3, job4))
        .success(false)
        .failedJobName("test")
        .build();

    // Assert
    assertFalse(result.isSuccess());
    assertEquals("test", result.getFailedJobName());
    assertEquals(4, result.getJobResults().size());

    // Verify order and statuses
    assertEquals(JobStatus.COMPLETED, result.getJobResults().get(0).getStatus());
    assertEquals(JobStatus.FAILED, result.getJobResults().get(1).getStatus());
    assertEquals(JobStatus.SKIPPED, result.getJobResults().get(2).getStatus());
    assertEquals(JobStatus.SKIPPED, result.getJobResults().get(3).getStatus());
  }

  // Helper methods
  private JobResult createCompletedJob(String name) {
    return JobResult.builder()
        .jobName(name)
        .status(JobStatus.COMPLETED)
        .output("Success")
        .exitCode(0)
        .executionTime(Duration.ofSeconds(10))
        .build();
  }

  private JobResult createFailedJob(String name) {
    return JobResult.builder()
        .jobName(name)
        .status(JobStatus.FAILED)
        .output("Failed")
        .exitCode(1)
        .executionTime(Duration.ofSeconds(5))
        .build();
  }

  private JobResult createSkippedJob(String name) {
    return JobResult.builder()
        .jobName(name)
        .status(JobStatus.SKIPPED)
        .output("Job skipped due to previous job failure")
        .exitCode(0)
        .executionTime(null)
        .build();
  }
}