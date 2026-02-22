package edu.northeastern.cs7580.cicd.apigateway.controller;

import edu.northeastern.cs7580.cicd.apigateway.service.ReportServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * API Gateway controller for report operations.
 *
 * <p>This controller routes report requests from the CLI to the Report Service.
 * It forwards requests as-is and returns the Report Service's response without
 * transformation, preserving status codes and error messages.
 */
@RestController
@RequestMapping("/api/v1/pipelines/report")
public class ReportController {

  private static final Logger log = LoggerFactory.getLogger(ReportController.class);

  private final ReportServiceClient reportServiceClient;

  /**
   * Creates a new report controller.
   *
   * @param reportServiceClient client for Report Service communication
   */
  public ReportController(ReportServiceClient reportServiceClient) {
    this.reportServiceClient = reportServiceClient;
  }

  /**
   * Retrieves all runs for a pipeline.
   *
   * @param pipeline the pipeline name
   * @return JSON response from the Report Service
   */
  @GetMapping("/pipelines/{pipeline}")
  public Mono<ResponseEntity<String>> getPipelineReport(
      @PathVariable String pipeline) {
    log.info("Routing report request for pipeline: {}", pipeline);
    return reportServiceClient.getPipelineReport(pipeline)
        .map(body -> ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_JSON)
            .body(body));
  }

  /**
   * Retrieves details of a specific pipeline run.
   *
   * @param pipeline the pipeline name
   * @param runNo    the run number
   * @return JSON response from the Report Service
   */
  @GetMapping("/pipelines/{pipeline}/runs/{runNo}")
  public Mono<ResponseEntity<String>> getRunReport(
      @PathVariable String pipeline,
      @PathVariable int runNo) {
    log.info("Routing report request for pipeline: {}, run: {}", pipeline, runNo);
    return reportServiceClient.getRunReport(pipeline, runNo)
        .map(body -> ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_JSON)
            .body(body));
  }

  /**
   * Retrieves details of a specific stage in a pipeline run.
   *
   * @param pipeline the pipeline name
   * @param runNo    the run number
   * @param stage    the stage name
   * @return JSON response from the Report Service
   */
  @GetMapping("/pipelines/{pipeline}/runs/{runNo}/stages/{stage}")
  public Mono<ResponseEntity<String>> getStageReport(
      @PathVariable String pipeline,
      @PathVariable int runNo,
      @PathVariable String stage) {
    log.info("Routing report request for pipeline: {}, run: {}, stage: {}",
        pipeline, runNo, stage);
    return reportServiceClient.getStageReport(pipeline, runNo, stage)
        .map(body -> ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_JSON)
            .body(body));
  }

  /**
   * Retrieves details of a specific job in a stage of a pipeline run.
   *
   * @param pipeline the pipeline name
   * @param runNo    the run number
   * @param stage    the stage name
   * @param job      the job name
   * @return JSON response from the Report Service
   */
  @GetMapping("/pipelines/{pipeline}/runs/{runNo}/stages/{stage}/jobs/{job}")
  public Mono<ResponseEntity<String>> getJobReport(
      @PathVariable String pipeline,
      @PathVariable int runNo,
      @PathVariable String stage,
      @PathVariable String job) {
    log.info("Routing report request for pipeline: {}, run: {}, stage: {}, job: {}",
        pipeline, runNo, stage, job);
    return reportServiceClient.getJobReport(pipeline, runNo, stage, job)
        .map(body -> ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_JSON)
            .body(body));
  }
}
