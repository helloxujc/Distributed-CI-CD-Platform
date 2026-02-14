package edu.northeastern.cs7580.cicd.apigateway.dtos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PipelineExecutionRequest {
  @NotBlank(message = "Pipeline name is required")
  private String pipelineName;

  @NotBlank(message = "Pipeline config is required")
  private String pipelineConfig;

  @Valid
  @NotNull(message = "Git metadata is required")
  private GitMetadata gitMetadata;
}