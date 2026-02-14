package edu.northeastern.cs7580.cicd.executionservice.model;

import java.time.Duration;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class JobResult {
  private String jobName;
  private JobStatus status;
  private String output;
  private int exitCode;
  private Duration executionTime;

}
