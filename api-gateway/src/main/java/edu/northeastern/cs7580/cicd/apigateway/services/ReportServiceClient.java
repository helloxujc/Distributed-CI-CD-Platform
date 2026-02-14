package edu.northeastern.cs7580.cicd.apigateway.services;

import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineReportRequest;
import edu.northeastern.cs7580.cicd.apigateway.dtos.PipelineReportResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.time.Duration;

@Service
public class ReportServiceClient {

  private static final Logger log = LoggerFactory.getLogger(ReportServiceClient.class);
  private final WebClient webClient;

  public ReportServiceClient(
      @Value("${services.report.url:http://localhost:8082}") String reportServiceUrl) {

    this.webClient = WebClient.builder()
        .baseUrl(reportServiceUrl)
        .build();

    log.info("Report Service client initialized with URL: {}", reportServiceUrl);
  }

  public Mono<PipelineReportResponse> getReport(PipelineReportRequest request) {
    String uri = buildReportUri(request);

    return webClient.get()
        .uri(uri)
        .retrieve()
        .bodyToMono(PipelineReportResponse.class)
        .timeout(Duration.ofSeconds(30));
  }

  private String buildReportUri(PipelineReportRequest request) {
    UriComponentsBuilder builder = UriComponentsBuilder
        .fromPath("/api/v1/reports")
        .queryParam("pipeline", request.getPipelineName());

    if (request.getRunNumber() != null) {
      builder.queryParam("run", request.getRunNumber());
    }
    if (request.getStageName() != null) {
      builder.queryParam("stage", request.getStageName());
    }
    if (request.getJobName() != null) {
      builder.queryParam("job", request.getJobName());
    }

    return builder.toUriString();
  }
}
