package edu.northeastern.cs7580.cicd.executionservice.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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
import edu.northeastern.cs7580.cicd.executionservice.service.WorkspaceService;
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
  private WorkspaceService workspaceService;

  @Mock
  private PipelineService pipelineService;

  private static final Path FAKE_WORKSPACE = Path.of("/tmp/test-workspace");

  private ExecutionController executionController;

  @BeforeEach
  void setUp() {
    executionController = new ExecutionController(
        executionService, workspaceService, pipelineService);
    webTestClient = WebTestClient.bindToController(executionController).build();
  }

  @Test
  void testExecutePipeline_success() throws Exception {
    PipelineExecutionRequest request = createValidRequest();
    ExecutionResult executionResult = createSuccessExecutionResult();

    ExecutionPlan mockPlan = mockExecutionPlan();
    when(workspaceService.prepareWorkspace(any())).thenReturn(FAKE_WORKSPACE);
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);
    when(executionService.executeSequential(
        any(ExecutionPlan.class), any(GitMetadata.class), anyString(), any(Path.class)))
        .thenReturn(executionResult);

    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated()
        .expectBody()
        .jsonPath("$.executionId").exists()
        .jsonPath("$.pipelineName").isEqualTo("test-pipeline")
        .jsonPath("$.runNumber").isEqualTo(1)
        .jsonPath("$.status").isEqualTo("SUCCESS")
        .jsonPath("$.message").value(msg -> {
          assert ((String) msg).contains("Pipeline completed successfully");
        });

    verify(pipelineService, times(1)).createExecutionPlan(any(Path.class));
    verify(executionService, times(1))
        .executeSequential(any(ExecutionPlan.class), any(GitMetadata.class),
            anyString(), any(Path.class));
  }

  @Test
  void testExecutePipeline_failure() throws Exception {
    PipelineExecutionRequest request = createValidRequest();
    ExecutionResult executionResult = createFailedExecutionResult();

    ExecutionPlan mockPlan = mockExecutionPlan();
    when(workspaceService.prepareWorkspace(any())).thenReturn(FAKE_WORKSPACE);
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);
    when(executionService.executeSequential(
        any(ExecutionPlan.class), any(GitMetadata.class), anyString(), any(Path.class)))
        .thenReturn(executionResult);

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
    verify(executionService, times(1))
        .executeSequential(any(ExecutionPlan.class), any(GitMetadata.class),
            anyString(), any(Path.class));
  }

  @Test
  void testExecutePipeline_missingPipelineName() {
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName(null)
        .pipelineFilePath(".pipelines/default.yaml")
        .gitMetadata(createValidGitMetadata())
        .build();

    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isBadRequest();

    verify(pipelineService, never()).createExecutionPlan(any(Path.class));
    verify(executionService, never())
        .executeSequential(any(ExecutionPlan.class), any(GitMetadata.class),
            anyString(), any(Path.class));
  }

  @Test
  void testExecutePipeline_missingGitMetadata() {
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("test-pipeline")
        .pipelineFilePath(".pipelines/default.yaml")
        .gitMetadata(null)
        .build();

    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isBadRequest();

    verify(pipelineService, never()).createExecutionPlan(any(Path.class));
    verify(executionService, never())
        .executeSequential(any(ExecutionPlan.class), any(GitMetadata.class),
            anyString(), any(Path.class));
  }

  @Test
  void testExecutePipeline_runNumberFromDb() throws Exception {
    PipelineExecutionRequest request = createValidRequest();

    ExecutionResult firstResult = createSuccessExecutionResultWithRunNumber(1);
    ExecutionResult secondResult = createSuccessExecutionResultWithRunNumber(2);

    ExecutionPlan mockPlan = mockExecutionPlan();
    when(workspaceService.prepareWorkspace(any())).thenReturn(FAKE_WORKSPACE);
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);
    when(executionService.executeSequential(
        any(ExecutionPlan.class), any(GitMetadata.class), anyString(), any(Path.class)))
        .thenReturn(firstResult)
        .thenReturn(secondResult);

    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated()
        .expectBody()
        .jsonPath("$.runNumber").isEqualTo(1);

    webTestClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated()
        .expectBody()
        .jsonPath("$.runNumber").isEqualTo(2);

    verify(pipelineService, times(2)).createExecutionPlan(any(Path.class));
    verify(executionService, times(2))
        .executeSequential(any(ExecutionPlan.class), any(GitMetadata.class),
            anyString(), any(Path.class));
  }

  @Test
  void testExecutePipeline_singleJobSuccess() throws Exception {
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

    ExecutionPlan mockPlan = mockExecutionPlan();
    when(workspaceService.prepareWorkspace(any())).thenReturn(FAKE_WORKSPACE);
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);
    when(executionService.executeSequential(
        any(ExecutionPlan.class), any(GitMetadata.class), anyString(), any(Path.class)))
        .thenReturn(result);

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
    verify(executionService, times(1))
        .executeSequential(any(ExecutionPlan.class), any(GitMetadata.class),
            anyString(), any(Path.class));
  }

  @Test
  void testExecutePipeline_multipleJobsSuccess() throws Exception {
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

    ExecutionPlan mockPlan = mockExecutionPlan();
    when(workspaceService.prepareWorkspace(any())).thenReturn(FAKE_WORKSPACE);
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);
    when(executionService.executeSequential(
        any(ExecutionPlan.class), any(GitMetadata.class), anyString(), any(Path.class)))
        .thenReturn(result);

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
    verify(executionService, times(1))
        .executeSequential(any(ExecutionPlan.class), any(GitMetadata.class),
            anyString(), any(Path.class));
  }

  @Test
  void testExecutePipeline_failureWithSkippedJobs() throws Exception {
    PipelineExecutionRequest request = createValidRequest();

    ExecutionResult result = ExecutionResult.builder()
        .jobResults(Arrays.asList(
            JobResult.builder().jobName("build").status(JobStatus.COMPLETED).exitCode(0).build(),
            JobResult.builder().jobName("test").status(JobStatus.FAILED).exitCode(1).build(),
            JobResult.builder().jobName("deploy").status(JobStatus.SKIPPED).exitCode(0).build()
        ))
        .success(false)
        .failedJobName("test")
        .build();

    ExecutionPlan mockPlan = mockExecutionPlan();
    when(workspaceService.prepareWorkspace(any())).thenReturn(FAKE_WORKSPACE);
    when(pipelineService.createExecutionPlan(any(Path.class))).thenReturn(mockPlan);
    when(executionService.executeSequential(
        any(ExecutionPlan.class), any(GitMetadata.class), anyString(), any(Path.class)))
        .thenReturn(result);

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
    verify(executionService, times(1))
        .executeSequential(any(ExecutionPlan.class), any(GitMetadata.class),
            anyString(), any(Path.class));
  }

  // ── helpers ────────────────────────────────────────────────────────────────

  private ExecutionPlan mockExecutionPlan() {
    ExecutionPlan mockPlan = org.mockito.Mockito.mock(ExecutionPlan.class);
    StageExecution mockStage = org.mockito.Mockito.mock(StageExecution.class);
    when(mockStage.getJobs()).thenReturn(Collections.emptyList());
    when(mockPlan.getStages()).thenReturn(Collections.singletonList(mockStage));
    return mockPlan;
  }

  private PipelineExecutionRequest createValidRequest() {
    return PipelineExecutionRequest.builder()
        .pipelineName("test-pipeline")
        .pipelineFilePath(".pipelines/test-pipeline.yaml")
        .gitMetadata(createValidGitMetadata())
        .build();
  }

  private GitMetadata createValidGitMetadata() {
    return GitMetadata.builder()
        .repositoryUrl("https://github.com/user/repo.git")
        .branch("main")
        .commitHash("abc123def456")
        .build();
  }

  private ExecutionResult createSuccessExecutionResult() {
    return createSuccessExecutionResultWithRunNumber(1);
  }

  private ExecutionResult createSuccessExecutionResultWithRunNumber(int runNumber) {
    return ExecutionResult.builder()
        .jobResults(Arrays.asList(
            createJobResult("build"),
            createJobResult("test"),
            createJobResult("deploy")
        ))
        .success(true)
        .failedJobName(null)
        .runNumber(runNumber)
        .build();
  }

  private ExecutionResult createFailedExecutionResult() {
    return ExecutionResult.builder()
        .jobResults(Arrays.asList(
            JobResult.builder()
                .jobName("build").status(JobStatus.COMPLETED)
                .output("Success").exitCode(0).executionTime(Duration.ofSeconds(10)).build(),
            JobResult.builder()
                .jobName("test").status(JobStatus.FAILED)
                .output("Failed").exitCode(1).executionTime(Duration.ofSeconds(5)).build(),
            JobResult.builder()
                .jobName("deploy").status(JobStatus.SKIPPED)
                .output("Job skipped due to previous job failure")
                .exitCode(0).executionTime(null).build()
        ))
        .success(false)
        .failedJobName("test")
        .runNumber(1)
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
