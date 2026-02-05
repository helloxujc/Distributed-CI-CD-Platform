package edu.northeastern.cs7580.cicd.pipeline.builder;

import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.entities.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipeline.entities.StageExecution;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class ExecutionPlanBuilder {

  public ExecutionPlan build(Pipeline pipeline) {
    List<StageExecution> stageExecutions = new ArrayList<>();
    List<String> stages = pipeline.getStagesOrDefault();

    for (String stageName: stages) {
      List<Job> jobsInStage = pipeline.getJobs().values().stream()
          .filter(job ->stageName.equals(job.getStage()))
          .collect(Collectors.toList());

      if (!jobsInStage.isEmpty()) {
        stageExecutions.add(StageExecution.builder()
            .stageName(stageName)
            .jobs(jobsInStage)
            .build());
      }
    }

    return ExecutionPlan.builder()
        .stages(stageExecutions)
        .build();
  }

}
