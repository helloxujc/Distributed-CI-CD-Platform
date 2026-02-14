package edu.northeastern.cs7580.cicd.apigateway.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response after initiating pipeline execution.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PipelineExecutionResponse {

  private String executionId;
  private String pipelineName;
  private Integer runNumber;
  private String status;
  private String message;
}
