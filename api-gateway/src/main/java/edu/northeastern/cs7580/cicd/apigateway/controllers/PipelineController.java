package edu.northeastern.cs7580.cicd.apigateway.controllers;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineExecutionRequest;
import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineExecutionResponse;
import edu.northeastern.cs7580.cicd.apigateway.services.ExecutionServiceClient;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

/**
 * API Gateway controller for pipeline operations.
 *
 * <p>This controller acts as the entry point for all CLI requests and routes
 * them to appropriate backend services. It provides endpoints for pipeline
 * execution and report retrieval, delegating the actual work to the Execution
 * Service and Report Service respectively.
 *
 * <p>All endpoints are reactive and return {@code Mono} types for non-blocking
 * I/O operations when communicating with backend microservices.
 */
@RestController
@RequestMapping("/api/v1/pipelines")
public class PipelineController {

  private static final Logger log = LoggerFactory.getLogger(PipelineController.class);

  private final ExecutionServiceClient executionServiceClient;

  /**
   * Creates a new pipeline controller.
   *
   * @param executionServiceClient client for Execution Service communication
   */
  public PipelineController(
      ExecutionServiceClient executionServiceClient) {
    this.executionServiceClient = executionServiceClient;
  }

  /**
   * Executes a pipeline by forwarding the request to the Execution Service.
   *
   * <p>This endpoint validates the incoming request and forwards it to the
   * backend Execution Service. The pipeline is queued for execution and an
   * execution ID is returned immediately for tracking purposes.
   *
   * @param request pipeline execution request containing configuration and Git metadata
   * @return response with execution ID and status, HTTP 201 on success, HTTP 500 on error
   */
  @PostMapping("/execute")
  public Mono<ResponseEntity<PipelineExecutionResponse>> executePipeline(
      @Valid @RequestBody PipelineExecutionRequest request) {

    log.info("Received pipeline execution request for: {}", request.getPipelineName());

    return executionServiceClient.executePipeline(request)
        .map(response -> {
          log.info("Pipeline execution initiated: {} (ID: {})",
              response.getPipelineName(), response.getExecutionId());
          return ResponseEntity.status(HttpStatus.CREATED).body(response);
        })
        .onErrorResume(WebClientResponseException.class, e -> {
          log.error("Execution Service returned error: {}", e.getStatusCode());
          try {
            PipelineExecutionResponse errorBody = new ObjectMapper()
                .readValue(e.getResponseBodyAsString(), PipelineExecutionResponse.class);
            return Mono.just(ResponseEntity.status(e.getStatusCode()).body(errorBody));
          } catch (JsonProcessingException ex) {
            return Mono.just(ResponseEntity.status(e.getStatusCode())
                .body(PipelineExecutionResponse.builder()
                    .status("FAILED")
                    .message(e.getResponseBodyAsString())
                    .build()));
          }
        })
        .onErrorResume(e -> {
          log.error("Failed to execute pipeline: {}", e.getMessage(), e);
          return Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
              .body(PipelineExecutionResponse.builder()
                  .status("FAILED")
                  .message("Failed to execute pipeline: " + e.getMessage())
                  .build()));
        });
  }

  /**
   * Health check endpoint for the API Gateway.
   *
   * @return simple health status message, HTTP 200
   */
  @GetMapping("/health")
  public Mono<ResponseEntity<String>> health() {
    return Mono.just(ResponseEntity.ok("API Gateway is healthy"));
  }
}