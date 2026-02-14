package edu.northeastern.cs7580.cicd.executionservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RunResponseDto {
  private long runId;
  private String status;
  private String message;
}
