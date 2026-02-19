package edu.northeastern.cs7580.cicd.apigateway.controllers;

import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineExecutionRequest;
import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineExecutionResponse;
import edu.northeastern.cs7580.cicd.apigateway.services.ExecutionServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PipelineControllerTest {

  @Mock
  private ExecutionServiceClient executionServiceClient;

  @InjectMocks
  private PipelineController pipelineController;

  private PipelineExecutionRequest request;
  private PipelineExecutionResponse response;

  @BeforeEach
  void setUp() {
    request = PipelineExecutionRequest.builder()
        .pipelineName("test-pipeline")
        .build();

    response = PipelineExecutionResponse.builder()
        .pipelineName("test-pipeline")
        .executionId("exec-123")
        .status("QUEUED")
        .build();
  }

  @Test
  void executePipeline_success_returns201() {
    when(executionServiceClient.executePipeline(any())).thenReturn(Mono.just(response));

    Mono<ResponseEntity<PipelineExecutionResponse>> result =
        pipelineController.executePipeline(request);

    StepVerifier.create(result)
        .expectNextMatches(entity ->
            entity.getStatusCode() == HttpStatus.CREATED
                && "exec-123".equals(entity.getBody().getExecutionId())
                && "QUEUED".equals(entity.getBody().getStatus()))
        .verifyComplete();
  }

  @Test
  void executePipeline_clientError_returns500() {
    when(executionServiceClient.executePipeline(any()))
        .thenReturn(Mono.error(new RuntimeException("Service unavailable")));

    Mono<ResponseEntity<PipelineExecutionResponse>> result =
        pipelineController.executePipeline(request);

    StepVerifier.create(result)
        .expectNextMatches(entity ->
            entity.getStatusCode() == HttpStatus.INTERNAL_SERVER_ERROR
                && "FAILED".equals(entity.getBody().getStatus()))
        .verifyComplete();
  }

  @Test
  void health_returns200WithMessage() {
    StepVerifier.create(pipelineController.health())
        .expectNextMatches(entity ->
            entity.getStatusCode() == HttpStatus.OK
                && "API Gateway is healthy".equals(entity.getBody()))
        .verifyComplete();
  }
}