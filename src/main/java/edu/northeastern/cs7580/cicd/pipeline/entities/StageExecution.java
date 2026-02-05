package edu.northeastern.cs7580.cicd.pipeline.entities;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StageExecution {
  private final String stageName;
  private final List<Job> jobs;

}
