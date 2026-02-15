package edu.northeastern.cs7580.cicd.executionservice.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
import edu.northeastern.cs7580.cicd.executionservice.dto.PipelineExecutionRequest;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobStatus;
import edu.northeastern.cs7580.cicd.executionservice.service.ExecutionService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.StageExecution;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

@ExtendWith(MockitoExtension.class)
class ExecutionControllerTest {

  private WebTestClient webTestClient;

  @Mock
  private ExecutionService executionService;

  @Mock
  private PipelineService pipelineService;

  private ExecutionController executionController;

  @BeforeEach
  void setUp() throws Exception {
    // Use test constructor
    executionController = new ExecutionController(executionService, pipelineService);

    webTestClient = WebTestClient
        .bindToController(executionController)
        .build();
  }

  @Test
  void testExecutePipeline_success() throws Exception {
    // Arrange
    PipelineExecutionRequest request = createValidRequest();
    ExecutionResult executionResult = createSuccessExecutionResult();

    // Mock the pipeline service
    ExecutionPlan mockPlan = mock(ExecutionPlan.class);
    StageExecution mockStage = mock(StageExecution.class);
    when(mockStage.getJobs()).thenReturn(Collections.emptyList());
    when(mockPlan.getStages()).thenReturn(Collections.singletonList(mockStage));
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);

    when(executionService.executeSequential(any(ExecutionPlan.class)))
        .thenReturn(executionResult);

    // Act & Assert
    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated()
        .expectBody()
        .jsonPath("$.executionId").exists()
        .jsonPath("$.pipelineName").isEqualTo("test-pipeline")
        .jsonPath("$.runNumber").isNumber()
        .jsonPath("$.status").isEqualTo("SUCCESS")
        .jsonPath("$.message").value(msg -> {
          assert ((String) msg).contains("Pipeline completed successfully");
        });

    verify(pipelineService, times(1)).createExecutionPlan(any(Path.class));
    verify(executionService, times(1)).executeSequential(any(ExecutionPlan.class));
  }

  @Test
  void testExecutePipeline_failure() throws Exception {
    // Arrange
    PipelineExecutionRequest request = createValidRequest();
    ExecutionResult executionResult = createFailedExecutionResult();

    // Mock the pipeline service
    ExecutionPlan mockPlan = mock(ExecutionPlan.class);
    StageExecution mockStage = mock(StageExecution.class);
    when(mockStage.getJobs()).thenReturn(Collections.emptyList());
    when(mockPlan.getStages()).thenReturn(Collections.singletonList(mockStage));
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);

    when(executionService.executeSequential(any(ExecutionPlan.class)))
        .thenReturn(executionResult);

    // Act & Assert
    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated()
        .expectBody()
        .jsonPath("$.status").isEqualTo("FAILED")
        .jsonPath("$.message").value(msg -> {
          assert ((String) msg).contains("Pipeline failed at job 'test'");
        });

    verify(pipelineService, times(1)).createExecutionPlan(any(Path.class));
    verify(executionService, times(1)).executeSequential(any(ExecutionPlan.class));
  }

  @Test
  void testExecutePipeline_missingPipelineName() {
    // Arrange
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName(null)
        .pipelineConfig("pipeline:\n  name: test")
        .gitMetadata(createValidGitMetadata())
        .build();

    // Act & Assert
    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isBadRequest();

    verify(pipelineService, never()).createExecutionPlan(any(Path.class));
    verify(executionService, never()).executeSequential(any(ExecutionPlan.class));
  }

  @Test
  void testExecutePipeline_missingGitMetadata() {
    // Arrange
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("test-pipeline")
        .pipelineConfig("pipeline:\n  name: test")
        .gitMetadata(null)
        .build();

    // Act & Assert
    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isBadRequest();

    verify(pipelineService, never()).createExecutionPlan(any(Path.class));
    verify(executionService, never()).executeSequential(any(ExecutionPlan.class));
  }

  @Test
  void testExecutePipeline_incrementsRunNumber() throws Exception {
    // Arrange
    PipelineExecutionRequest request = createValidRequest();
    ExecutionResult successResult = createSuccessExecutionResult();

    // Mock the pipeline service
    ExecutionPlan mockPlan = mock(ExecutionPlan.class);
    StageExecution mockStage = mock(StageExecution.class);
    when(mockStage.getJobs()).thenReturn(Collections.emptyList());
    when(mockPlan.getStages()).thenReturn(Collections.singletonList(mockStage));
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);

    when(executionService.executeSequential(any(ExecutionPlan.class)))
        .thenReturn(successResult);

    // Act & Assert - First request
    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated()
        .expectBody()
        .jsonPath("$.runNumber").isEqualTo(1);

    // Second request
    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated()
        .expectBody()
        .jsonPath("$.runNumber").isEqualTo(2);

    verify(pipelineService, times(2)).createExecutionPlan(any(Path.class));
    verify(executionService, times(2)).executeSequential(any(ExecutionPlan.class));
  }

  @Test
  void testExecutePipeline_singleJobSuccess() throws Exception {
    // Arrange
    PipelineExecutionRequest request = createValidRequest();

    JobResult job = JobResult.builder()
        .jobName("build")
        .status(JobStatus.COMPLETED)
        .output("Success")
        .exitCode(0)
        .executionTime(Duration.ofSeconds(10))
        .build();

    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Arrays.asList(job))
        .success(true)
        .failedJobName(null)
        .build();

    // Mock the pipeline service
    ExecutionPlan mockPlan = mock(ExecutionPlan.class);
    StageExecution mockStage = mock(StageExecution.class);
    when(mockStage.getJobs()).thenReturn(Collections.emptyList());
    when(mockPlan.getStages()).thenReturn(Collections.singletonList(mockStage));
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);

    when(executionService.executeSequential(any(ExecutionPlan.class)))
        .thenReturn(result);

    // Act & Assert
    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated()
        .expectBody()
        .jsonPath("$.status").isEqualTo("SUCCESS")
        .jsonPath("$.message").value(msg -> {
          assert ((String) msg).contains("All 1 jobs passed");
        });

    verify(pipelineService, times(1)).createExecutionPlan(any(Path.class));
    verify(executionService, times(1)).executeSequential(any(ExecutionPlan.class));
  }

  @Test
  void testExecutePipeline_multipleJobsSuccess() throws Exception {
    // Arrange
    PipelineExecutionRequest request = createValidRequest();

    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Arrays.asList(
            createJobResult("build"),
            createJobResult("test"),
            createJobResult("lint"),
            createJobResult("deploy"),
            createJobResult("notify")
        ))
        .success(true)
        .failedJobName(null)
        .build();

    // Mock the pipeline service
    ExecutionPlan mockPlan = mock(ExecutionPlan.class);
    StageExecution mockStage = mock(StageExecution.class);
    when(mockStage.getJobs()).thenReturn(Collections.emptyList());
    when(mockPlan.getStages()).thenReturn(Collections.singletonList(mockStage));
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);

    when(executionService.executeSequential(any(ExecutionPlan.class)))
        .thenReturn(result);

    // Act & Assert
    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated()
        .expectBody()
        .jsonPath("$.status").isEqualTo("SUCCESS")
        .jsonPath("$.message").value(msg -> {
          assert ((String) msg).contains("All 5 jobs passed");
        });

    verify(pipelineService, times(1)).createExecutionPlan(any(Path.class));
    verify(executionService, times(1)).executeSequential(any(ExecutionPlan.class));
  }

  @Test
  void testExecutePipeline_failureWithSkippedJobs() throws Exception {
    // Arrange
    PipelineExecutionRequest request = createValidRequest();

    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Arrays.asList(
            JobResult.builder()
                .jobName("build")
                .status(JobStatus.COMPLETED)
                .exitCode(0)
                .build(),
            JobResult.builder()
                .jobName("test")
                .status(JobStatus.FAILED)
                .exitCode(1)
                .build(),
            JobResult.builder()
                .jobName("deploy")
                .status(JobStatus.SKIPPED)
                .exitCode(0)
                .build()
        ))
        .success(false)
        .failedJobName("test")
        .build();

    // Mock the pipeline service
    ExecutionPlan mockPlan = mock(ExecutionPlan.class);
    StageExecution mockStage = mock(StageExecution.class);
    when(mockStage.getJobs()).thenReturn(Collections.emptyList());
    when(mockPlan.getStages()).thenReturn(Collections.singletonList(mockStage));
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);

    when(executionService.executeSequential(any(ExecutionPlan.class)))
        .thenReturn(result);

    // Act & Assert
    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated()
        .expectBody()
        .jsonPath("$.status").isEqualTo("FAILED")
        .jsonPath("$.message").isEqualTo("Pipeline failed at job 'test'");

    verify(pipelineService, times(1)).createExecutionPlan(any(Path.class));
    verify(executionService, times(1)).executeSequential(any(ExecutionPlan.class));
  }

  // Helper methods
  private PipelineExecutionRequest createValidRequest() {
    return PipelineExecutionRequest.builder()
        .pipelineName("test-pipeline")
        .pipelineConfig(createValidYamlConfig())
        .gitMetadata(createValidGitMetadata())
        .build();
  }

  private String createValidYamlConfig() {
    return """
        pipeline:
          name: test-pipeline
          stage:
            - name: build
              jobs:
                - name: compile
                  image: maven:3.8
                  steps:
                    - mvn clean install
        """;
  }

  private GitMetadata createValidGitMetadata() {
    return GitMetadata.builder()
        .repositoryUrl("https://github.com/user/repo.git")
        .branch("main")
        .commitHash("abc123def456")
        .build();
  }

  private ExecutionResult createSuccessExecutionResult() {
    return ExecutionResult.builder()
        .jobResults(Arrays.asList(
            createJobResult("build"),
            createJobResult("test"),
            createJobResult("deploy")
        ))
        .success(true)
        .failedJobName(null)
        .build();
  }

  private ExecutionResult createFailedExecutionResult() {
    JobResult job1 = JobResult.builder()
        .jobName("build")
        .status(JobStatus.COMPLETED)
        .output("Success")
        .exitCode(0)
        .executionTime(Duration.ofSeconds(10))
        .build();

    JobResult job2 = JobResult.builder()
        .jobName("test")
        .status(JobStatus.FAILED)
        .output("Failed")
        .exitCode(1)
        .executionTime(Duration.ofSeconds(5))
        .build();

    JobResult job3 = JobResult.builder()
        .jobName("deploy")
        .status(JobStatus.SKIPPED)
        .output("Job skipped due to previous job failure")
        .exitCode(0)
        .executionTime(null)
        .build();

    return ExecutionResult.builder()
        .jobResults(Arrays.asList(job1, job2, job3))
        .success(false)
        .failedJobName("test")
        .build();
  }

  private JobResult createJobResult(String name) {
    return JobResult.builder()
        .jobName(name)
        .status(JobStatus.COMPLETED)
        .output("Output for " + name)
        .exitCode(0)
        .executionTime(Duration.ofSeconds(10))
        .build();
  }
}