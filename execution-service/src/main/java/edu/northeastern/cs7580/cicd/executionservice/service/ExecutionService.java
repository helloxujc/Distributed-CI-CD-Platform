package edu.northeastern.cs7580.cicd.executionservice.service;

import edu.northeastern.cs7580.cicd.executionservice.executor.DockerExecutor;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ExecutionService {
  private final DockerExecutor dockerExecutor;

  @Autowired
  public ExecutionService(DockerExecutor dockerExecutor) {
    this.dockerExecutor = dockerExecutor;
  }

  /**
   * Executes jobs sequentially according to ExecutionPlan.
   * Stops on first failure and marks remaining as SKIPPED.
   */
  public ExecutionResult executeSequential(ExecutionPlan plan) {
    // Get topologically sorted job list
    // Execute one by one
    // Stop on first failure
    // Mark remaining as SKIPPED
  }

  private void skipRemainingJobs(List<Job> remaining) {
    // Mark as SKIPPED
  }
}
