package edu.northeastern.cs7580.cicd.pipeline.builder;

import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.entities.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipeline.entities.StageExecution;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class ExecutionPlanBuilder {

  public ExecutionPlan build(Pipeline pipeline) {
    List<StageExecution> stageExecutions = new ArrayList<>();
    List<String> stages = pipeline.getStagesOrDefault();

    for (String stageName: stages) {
      List<Job> jobsInStage = pipeline.getJobs().values().stream()
          .filter(job ->stageName.equals(job.getStage()))
          .collect(Collectors.toList());

      List<Job> orderedJobs = orderJobsByDependencies(jobsInStage);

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


  private List<Job> orderJobsByDependencies(List<Job> jobs) {
    List<Job> orderedJobs = new ArrayList<>();
    Set<String> completed = new HashSet<>();
    Set<String> remaining = jobs.stream()
        .map(Job::getName)
        .collect(Collectors.toSet());

    while (!remaining.isEmpty()) {
      // Find jobs whose dependencies are all completed (or have no dependencies)
      List<Job> readyJobs = jobs.stream()
          .filter(job -> remaining.contains(job.getName()))
          .filter(job -> {
            List<String> needs = job.getNeeds();
            return needs == null || needs.isEmpty() || completed.containsAll(needs);
          })
          .collect(Collectors.toList());

      // Should always find at least one ready job (guaranteed by validation)
      assert !readyJobs.isEmpty() : "No ready jobs found - circular dependency not caught!";

      // Add ready jobs to ordered list
      for (Job job : readyJobs) {
        orderedJobs.add(job);
        completed.add(job.getName());
        remaining.remove(job.getName());
      }
    }
    return orderedJobs;
  }
}
