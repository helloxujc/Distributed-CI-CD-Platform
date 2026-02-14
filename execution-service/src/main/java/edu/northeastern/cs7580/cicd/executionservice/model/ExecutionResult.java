package edu.northeastern.cs7580.cicd.executionservice.model;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExecutionResult {
  private List<JobResult> jobResults;
  private boolean success;
  private String failedJobName;  // null if all succeeded

}
