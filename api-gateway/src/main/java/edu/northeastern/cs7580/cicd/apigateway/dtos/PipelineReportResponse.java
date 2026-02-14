package edu.northeastern.cs7580.cicd.apigateway.dtos;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PipelineReportResponse {
  private String pipelineName;
  private Integer runNumber;
  private String status;
  private String startTime;
  private String endTime;
  private Object stages;  // Can be List<Stage> or detailed structure
  private String message;
}
