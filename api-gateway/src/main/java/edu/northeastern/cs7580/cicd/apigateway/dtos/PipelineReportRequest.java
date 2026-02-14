package edu.northeastern.cs7580.cicd.apigateway.dtos;

import lombok.Builder;
import lombok.Data;

/**
 * Request for pipeline execution report.
 */
@Data
@Builder
public class PipelineReportRequest {
  private String pipelineName;
  private Integer runNumber;
  private String stageName;
  private String jobName;
}
