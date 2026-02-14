package edu.northeastern.cs7580.cicd.executionservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RunRequestDto {
  private String name;
  private String file;
  private String gitBranch;
  private String gitCommit;
}