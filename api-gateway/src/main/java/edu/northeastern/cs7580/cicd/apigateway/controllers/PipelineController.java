package edu.northeastern.cs7580.cicd.apigateway.controllers;

import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineExecutionRequest;
import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineExecutionResponse;
import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineReportRequest;
import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineReportResponse;
import edu.northeastern.cs7580.cicd.apigateway.services.ExecutionServiceClient;
import edu.northeastern.cs7580.cicd.apigateway.services.ReportServiceClient;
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
import reactor.core.publisher.Mono;


@RestController
@RequestMapping("/api/v1/pipelines")
public class PipelineController {

  private static final Logger log = LoggerFactory.getLogger(PipelineController.class);

  private final ExecutionServiceClient executionServiceClient;
  private final ReportServiceClient reportServiceClient;

  public PipelineController(
      ExecutionServiceClient executionServiceClient,
      ReportServiceClient reportServiceClient) {
    this.executionServiceClient = executionServiceClient;
    this.reportServiceClient = reportServiceClient;
  }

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
        .onErrorResume(e -> {
          log.error("Failed to execute pipeline: {}", e.getMessage(), e);
          return Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
              .body(PipelineExecutionResponse.builder()
                  .status("FAILED")
                  .message("Failed to execute pipeline: " + e.getMessage())
                  .build()));
        });
  }


  @GetMapping("/reports")
  public Mono<ResponseEntity<PipelineReportResponse>> getReport(
      @RequestParam("pipeline") String pipelineName,
      @RequestParam(value = "run", required = false) Integer runNumber,
      @RequestParam(value = "stage", required = false) String stageName,
      @RequestParam(value = "job", required = false) String jobName) {

    log.info("Received report request for pipeline: {}", pipelineName);

    PipelineReportRequest request = PipelineReportRequest.builder()
        .pipelineName(pipelineName)
        .runNumber(runNumber)
        .stageName(stageName)
        .jobName(jobName)
        .build();

    return reportServiceClient.getReport(request)
        .map(ResponseEntity::ok)
        .onErrorResume(e -> {
          log.error("Failed to retrieve report: {}", e.getMessage(), e);
          return Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
              .body(PipelineReportResponse.builder()
                  .message("Failed to retrieve report: " + e.getMessage())
                  .build()));
        });
  }

  /**
   * Health check endpoint.
   */
  @GetMapping("/health")
  public Mono<ResponseEntity<String>> health() {
    return Mono.just(ResponseEntity.ok("API Gateway is healthy"));
  }
}