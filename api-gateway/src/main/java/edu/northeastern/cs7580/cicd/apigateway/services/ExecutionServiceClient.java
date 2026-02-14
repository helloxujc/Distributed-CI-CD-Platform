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

@Service
public class ExecutionServiceClient {

  private static final Logger log = LoggerFactory.getLogger(ExecutionServiceClient.class);
  private final WebClient webClient;

  public ExecutionServiceClient(
      @Value("${services.execution.url:http://localhost:8081}") String executionServiceUrl) {

    this.webClient = WebClient.builder()
        .baseUrl(executionServiceUrl)
        .build();

    log.info("Execution Service client initialized with URL: {}", executionServiceUrl);
  }

  public Mono<PipelineExecutionResponse> executePipeline(PipelineExecutionRequest request) {
    log.debug("Forwarding execution request: {}", request.getPipelineName());

    return webClient.post()
        .uri("/api/v1/executions")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(request)
        .retrieve()
        .bodyToMono(PipelineExecutionResponse.class)
        .timeout(Duration.ofSeconds(30));
  }
}