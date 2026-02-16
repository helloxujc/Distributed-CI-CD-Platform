package edu.northeastern.cs7580.cicd.apigateway.services;

import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineExecutionRequest;
import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineExecutionResponse;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * Client for communicating with the Execution Service.
 *
 * <p>This client uses WebClient for non-blocking HTTP communication with the
 * backend Execution Service API. It forwards pipeline execution requests from
 * the API Gateway to the Execution Service, which handles the actual Docker
 * container orchestration and job execution.
 *
 * <p>The client is configured with the Execution Service base URL, which can
 * be set via the {@code services.execution.url} property or the
 * {@code EXECUTION_SERVICE_URL} environment variable. This allows the same
 * code to work in local development, Docker Compose, and Kubernetes environments.
 *
 * <p>All operations are reactive and return {@code Mono} types to support
 * non-blocking I/O and efficient resource utilization in cloud deployments.
 */
@Service
public class ExecutionServiceClient {

  private static final Logger log = LoggerFactory.getLogger(ExecutionServiceClient.class);
  private final WebClient webClient;

  /**
   * Creates a new Execution Service client.
   *
   * @param executionServiceUrl base URL of the Execution Service, defaults to
   *                            http://localhost:8081 for local development
   */
  public ExecutionServiceClient(
      @Value("${services.execution.url:http://localhost:8081}") String executionServiceUrl) {

    this.webClient = WebClient.builder()
        .baseUrl(executionServiceUrl)
        .build();

    log.info("Execution Service client initialized with URL: {}", executionServiceUrl);
  }

  /**
   * Forwards a pipeline execution request to the Execution Service.
   *
   * <p>Sends a POST request to the Execution Service's {@code /api/v1/execution/execute}
   * endpoint with the pipeline configuration and Git metadata. The Execution Service
   * validates the pipeline, queues it for execution, and returns an execution ID
   * that can be used to track progress.
   *
   * @param request pipeline execution request containing configuration and Git metadata
   * @return execution response with execution ID and status, completes within 30 seconds
   * @throws org.springframework.web.reactive.function.client.WebClientResponseException
   *      if the Execution Service returns an error response
   * @throws java.util.concurrent.TimeoutException
   *      if the request exceeds 30 seconds
   */
  public Mono<PipelineExecutionResponse> executePipeline(PipelineExecutionRequest request) {
    log.debug("Forwarding execution request: {}", request.getPipelineName());

    return webClient.post()
        .uri("/api/v1/execution/execute")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .retrieve()
        .bodyToMono(PipelineExecutionResponse.class)
        .timeout(Duration.ofSeconds(30));
  }
}