package edu.northeastern.cs7580.cicd.executionservice.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
import edu.northeastern.cs7580.cicd.executionservice.dto.PipelineExecutionRequest;
import edu.northeastern.cs7580.cicd.executionservice.dto.PipelineExecutionResponse;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus;
import edu.northeastern.cs7580.cicd.executionservice.model.JobResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobStatus;
import edu.northeastern.cs7580.cicd.executionservice.service.ExecutionService;
import edu.northeastern.cs7580.cicd.executionservice.service.WorkspaceService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipelinelib.exception.ValidationException;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.StageExecution;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
class ExecutionControllerTest {

  @Mock private ExecutionService executionService;
  @Mock private WorkspaceService workspaceService;
  @Mock private PipelineService pipelineService;
  @Mock private ExecutionPlan mockPlan;
  @Mock private StageExecution mockStage;

  private WebTestClient client;
  private Path fakeWorkspace;

  private static final String PIPELINE_NAME = "test-pipeline";
  private static final String PIPELINE_FILE = ".pipelines/default.yaml";
  private static final GitMetadata GIT = GitMetadata.builder()
      .repositoryUrl("https://github.com/org/repo.git")
      .branch("main")
      .commitHash("abc123")
      .build();

  @BeforeEach
  void setUp() {
    fakeWorkspace = Path.of("/tmp/fake-workspace");
    ExecutionController controller =
        new ExecutionController(executionService, workspaceService, pipelineService);
    client = WebTestClient.bindToController(controller).build();
  }

  @Test
  void executePipeline_allJobsPass_returns201WithSuccessStatus() {
    JobResult job = JobResult.builder()
        .jobName("build").status(JobStatus.COMPLETED).output("ok").exitCode(0).build();
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(List.of(job)).success(true).failedJobName(null).runNumber(1).build();

    when(workspaceService.prepareWorkspace(any())).thenReturn(fakeWorkspace);
    when(pipelineService.createExecutionPlan(any())).thenReturn(mockPlan);
    when(mockPlan.getStages()).thenReturn(List.of(mockStage));
    when(mockStage.getJobs()).thenReturn(List.of());
    when(executionService.executeSequential(any(), any(), anyString(), any()))
        .thenReturn(Mono.just(result));

    client.post().uri("/api/v1/execution/execute")
        .bodyValue(request())
        .exchange()
        .expectStatus().isCreated()
        .expectBody(PipelineExecutionResponse.class)
        .value(resp -> {
          assert resp.getStatus() == ExecutionStatus.SUCCESS;
          assert resp.getRunNumber() == 1;
          assert resp.getPipelineName().equals(PIPELINE_NAME);
          assert resp.getMessage().contains("1 jobs passed");
        });

    verify(workspaceService).cleanupWorkspace(fakeWorkspace);
  }

  @Test
  void executePipeline_jobFails_returns201WithFailedStatus() {
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(List.of())
        .success(false)
        .failedJobName("test")
        .runNumber(2)
        .build();

    when(workspaceService.prepareWorkspace(any())).thenReturn(fakeWorkspace);
    when(pipelineService.createExecutionPlan(any())).thenReturn(mockPlan);
    when(mockPlan.getStages()).thenReturn(List.of(mockStage));
    when(mockStage.getJobs()).thenReturn(List.of());
    when(executionService.executeSequential(any(), any(), anyString(), any()))
        .thenReturn(Mono.just(result));

    client.post().uri("/api/v1/execution/execute")
        .bodyValue(request())
        .exchange()
        .expectStatus().isCreated()
        .expectBody(PipelineExecutionResponse.class)
        .value(resp -> {
          assert resp.getStatus() == ExecutionStatus.FAILED;
          assert resp.getRunNumber() == 2;
          assert resp.getMessage().contains("test");
        });

    verify(workspaceService).cleanupWorkspace(fakeWorkspace);
  }

  @Test
  void executePipeline_yamlInvalid_returns400() {
    when(workspaceService.prepareWorkspace(any())).thenReturn(fakeWorkspace);
    when(pipelineService.createExecutionPlan(any()))
        .thenThrow(new ValidationException("Circular dependency detected"));

    client.post().uri("/api/v1/execution/execute")
        .bodyValue(request())
        .exchange()
        .expectStatus().isBadRequest()
        .expectBody(PipelineExecutionResponse.class)
        .value(resp -> {
          assert resp.getStatus() == ExecutionStatus.VALIDATION_FAILED;
          assert resp.getRunNumber() == 0;
          assert resp.getMessage().contains("Circular dependency detected");
        });

    verify(executionService, never()).executeSequential(any(), any(), any(), any());
    verify(workspaceService).cleanupWorkspace(fakeWorkspace);
  }

  @Test
  void executePipeline_workspaceFails_returns500() {
    when(workspaceService.prepareWorkspace(any()))
        .thenThrow(new RuntimeException("Git clone failed"));

    client.post().uri("/api/v1/execution/execute")
        .bodyValue(request())
        .exchange()
        .expectStatus().isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR)
        .expectBody(PipelineExecutionResponse.class)
        .value(resp -> {
          assert resp.getStatus() == ExecutionStatus.FAILED;
          assert resp.getRunNumber() == 0;
          assert resp.getMessage().contains("Git clone failed");
        });

    verify(executionService, never()).executeSequential(any(), any(), any(), any());
  }

  @Test
  void executePipeline_executionServiceThrows_returns500() {
    when(workspaceService.prepareWorkspace(any())).thenReturn(fakeWorkspace);
    when(pipelineService.createExecutionPlan(any())).thenReturn(mockPlan);
    when(mockPlan.getStages()).thenReturn(List.of(mockStage));
    when(mockStage.getJobs()).thenReturn(List.of());
    when(executionService.executeSequential(any(), any(), anyString(), any()))
        .thenReturn(Mono.error(new RuntimeException("Docker daemon unreachable")));

    client.post().uri("/api/v1/execution/execute")
        .bodyValue(request())
        .exchange()
        .expectStatus().isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR)
        .expectBody(PipelineExecutionResponse.class)
        .value(resp -> {
          assert resp.getStatus() == ExecutionStatus.FAILED;
          assert resp.getMessage().contains("Docker daemon unreachable");
        });

    verify(workspaceService).cleanupWorkspace(fakeWorkspace);
  }

  @Test
  void executePipeline_missingPipelineName_returns400() {
    PipelineExecutionRequest bad = PipelineExecutionRequest.builder()
        .pipelineName("")
        .pipelineFilePath(PIPELINE_FILE)
        .gitMetadata(GIT)
        .build();

    client.post().uri("/api/v1/execution/execute")
        .bodyValue(bad)
        .exchange()
        .expectStatus().isBadRequest();

    verify(workspaceService, never()).prepareWorkspace(any());
  }

  @Test
  void executePipeline_missingGitMetadata_returns400() {
    PipelineExecutionRequest bad = PipelineExecutionRequest.builder()
        .pipelineName(PIPELINE_NAME)
        .pipelineFilePath(PIPELINE_FILE)
        .gitMetadata(null)
        .build();

    client.post().uri("/api/v1/execution/execute")
        .bodyValue(bad)
        .exchange()
        .expectStatus().isBadRequest();

    verify(workspaceService, never()).prepareWorkspace(any());
  }

  @Test
  void executePipeline_missingRepositoryUrl_returns400() {
    GitMetadata badGit = GitMetadata.builder()
        .repositoryUrl("")
        .branch("main")
        .commitHash("abc123")
        .build();

    client.post().uri("/api/v1/execution/execute")
        .bodyValue(PipelineExecutionRequest.builder()
            .pipelineName(PIPELINE_NAME)
            .pipelineFilePath(PIPELINE_FILE)
            .gitMetadata(badGit)
            .build())
        .exchange()
        .expectStatus().isBadRequest();
  }

  @Test
  void executePipeline_yamlResolvedRelativeToWorkspace() {
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(List.of()).success(true).failedJobName(null).runNumber(1).build();

    when(workspaceService.prepareWorkspace(any())).thenReturn(fakeWorkspace);
    when(pipelineService.createExecutionPlan(fakeWorkspace.resolve(PIPELINE_FILE)))
        .thenReturn(mockPlan);
    when(mockPlan.getStages()).thenReturn(List.of(mockStage));
    when(mockStage.getJobs()).thenReturn(List.of());
    when(executionService.executeSequential(any(), any(), anyString(), any()))
        .thenReturn(Mono.just(result));

    client.post().uri("/api/v1/execution/execute")
        .bodyValue(request())
        .exchange()
        .expectStatus().isCreated();

    verify(pipelineService).createExecutionPlan(fakeWorkspace.resolve(PIPELINE_FILE));
  }

  @Test
  void executePipeline_passesCorrectPipelineNameToService() {
    ExecutionResult result = ExecutionResult.builder()
        .jobResults(List.of()).success(true).failedJobName(null).runNumber(1).build();

    when(workspaceService.prepareWorkspace(any())).thenReturn(fakeWorkspace);
    when(pipelineService.createExecutionPlan(any())).thenReturn(mockPlan);
    when(mockPlan.getStages()).thenReturn(List.of(mockStage));
    when(mockStage.getJobs()).thenReturn(List.of());
    when(executionService.executeSequential(any(), any(), eq(PIPELINE_NAME), any()))
        .thenReturn(Mono.just(result));

    client.post().uri("/api/v1/execution/execute")
        .bodyValue(request())
        .exchange()
        .expectStatus().isCreated();

    verify(executionService).executeSequential(any(), any(), eq(PIPELINE_NAME), any());
  }

  private PipelineExecutionRequest request() {
    return PipelineExecutionRequest.builder()
        .pipelineName(PIPELINE_NAME)
        .pipelineFilePath(PIPELINE_FILE)
        .gitMetadata(GIT)
        .build();
  }
}