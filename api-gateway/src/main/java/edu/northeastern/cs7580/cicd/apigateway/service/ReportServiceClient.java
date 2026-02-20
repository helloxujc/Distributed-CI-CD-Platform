package edu.northeastern.cs7580.cicd.apigateway.services;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * Client for communicating with the Report Service.
 *
 * <p>This client uses WebClient for non-blocking HTTP communication with the
 * backend Report Service API. It forwards report query requests from the API
 * Gateway to the Report Service, which handles querying pipeline execution
 * history from the database.
 *
 * <p>The client is configured with the Report Service base URL, which can be
 * set via the {@code services.report.url} property or the
 * {@code REPORT_SERVICE_URL} environment variable.
 */
@Service
public class ReportServiceClient {

  private static final Logger log = LoggerFactory.getLogger(ReportServiceClient.class);
  private final WebClient webClient;

  /**
   * Creates a new Report Service client.
   *
   * @param reportServiceUrl base URL of the Report Service, defaults to
   *                         http://localhost:8082 for local development
   */
  public ReportServiceClient(
      @Value("${services.report.url:http://localhost:8082}") String reportServiceUrl) {

    this.webClient = WebClient.builder()
        .baseUrl(reportServiceUrl)
        .build();

    log.info("Report Service client initialized with URL: {}", reportServiceUrl);
  }

  /**
   * Retrieves the report for all runs of a pipeline.
   *
   * @param pipeline the pipeline name
   * @return raw JSON response from the Report Service
   */
  public Mono<String> getPipelineReport(String pipeline) {
    log.debug("Fetching report for pipeline: {}", pipeline);

    return webClient.get()
        .uri("/api/v1/report/pipelines/{pipeline}", pipeline)
        .accept(MediaType.APPLICATION_JSON)
        .retrieve()
        .bodyToMono(String.class)
        .timeout(Duration.ofSeconds(30));
  }

  /**
   * Retrieves the report for a specific run of a pipeline.
   *
   * @param pipeline the pipeline name
   * @param runNo    the run number
   * @return raw JSON response from the Report Service
   */
  public Mono<String> getRunReport(String pipeline, int runNo) {
    log.debug("Fetching report for pipeline: {}, run: {}", pipeline, runNo);

    return webClient.get()
        .uri("/api/v1/report/pipelines/{pipeline}/runs/{runNo}", pipeline, runNo)
        .accept(MediaType.APPLICATION_JSON)
        .retrieve()
        .bodyToMono(String.class)
        .timeout(Duration.ofSeconds(30));
  }

  /**
   * Retrieves the report for a specific stage of a pipeline run.
   *
   * @param pipeline the pipeline name
   * @param runNo    the run number
   * @param stage    the stage name
   * @return raw JSON response from the Report Service
   */
  public Mono<String> getStageReport(String pipeline, int runNo, String stage) {
    log.debug("Fetching report for pipeline: {}, run: {}, stage: {}",
        pipeline, runNo, stage);

    return webClient.get()
        .uri("/api/v1/report/pipelines/{pipeline}/runs/{runNo}/stages/{stage}",
            pipeline, runNo, stage)
        .accept(MediaType.APPLICATION_JSON)
        .retrieve()
        .bodyToMono(String.class)
        .timeout(Duration.ofSeconds(30));
  }

  /**
   * Retrieves the report for a specific job of a stage in a pipeline run.
   *
   * @param pipeline the pipeline name
   * @param runNo    the run number
   * @param stage    the stage name
   * @param job      the job name
   * @return raw JSON response from the Report Service
   */
  public Mono<String> getJobReport(String pipeline, int runNo, String stage, String job) {
    log.debug("Fetching report for pipeline: {}, run: {}, stage: {}, job: {}",
        pipeline, runNo, stage, job);

    return webClient.get()
        .uri("/api/v1/report/pipelines/{pipeline}/runs/{runNo}/stages/{stage}/jobs/{job}",
            pipeline, runNo, stage, job)
        .accept(MediaType.APPLICATION_JSON)
        .retrieve()
        .bodyToMono(String.class)
        .timeout(Duration.ofSeconds(30));
  }
}
