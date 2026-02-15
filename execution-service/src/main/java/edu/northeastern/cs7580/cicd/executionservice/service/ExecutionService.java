package edu.northeastern.cs7580.cicd.executionservice.service;

import edu.northeastern.cs7580.cicd.executionservice.executor.DockerExecutor;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobStatus;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Service responsible for orchestrating sequential pipeline execution.
 *
 * <p>This service executes jobs one at a time in topological order as determined
 * by the ExecutionPlan. If any job fails, execution stops immediately and all
 * remaining jobs are marked as SKIPPED.
 */
@Service
public class ExecutionService {

  private static final Logger logger = LoggerFactory.getLogger(ExecutionService.class);
  private final DockerExecutor dockerExecutor;

  /**
   * Constructs an ExecutionService with the specified Docker executor.
   *
   * @param dockerExecutor the executor for running jobs in Docker containers
   */
  @Autowired
  public ExecutionService(DockerExecutor dockerExecutor) {
    this.dockerExecutor = dockerExecutor;
  }

  /**
   * Executes jobs sequentially according to the execution plan.
   *
   * <p>Jobs are executed in topological order (dependencies first). If any job
   * fails (non-zero exit code), execution stops immediately and all remaining
   * jobs are marked as SKIPPED.
   *
   * @param plan the execution plan containing jobs in topological order
   * @return the execution result containing all job results and overall status
   */
  public ExecutionResult executeSequential(ExecutionPlan plan) {
    List<JobResult> jobResults = new ArrayList<>();

    // Flatten all jobs from all stages into a single list in topological order
    List<Job> jobs= plan.getStages().stream()
        .flatMap(stage -> stage.getJobs().stream())
        .collect(Collectors.toList());

    // Execute one by one
    for (int i = 0; i < jobs.size(); i++) {
      Job job = jobs.get(i);
      logger.info("Executing job: {}", job.getName());

      JobResult result = dockerExecutor.executeJob(job);
      jobResults.add(result);
      logger.info("Job {} finished with status: {}", job.getName(), result.getStatus());

      // Check if job failed, skip all remaining jobs
      if (result.getStatus() == JobStatus.FAILED) {
        logger.error("Job {} failed, skipping {} remaining jobs",
            job.getName(), jobs.size() - i - 1);

        List<Job> remainingJobs = jobs.subList(i + 1, jobs.size());
        skipRemainingJobs(remainingJobs, jobResults);

        return ExecutionResult.builder()
            .jobResults(jobResults)
            .success(false)
            .failedJobName(job.getName())
            .build();
      }
    }

    logger.info("All jobs completed successfully");
    return ExecutionResult.builder()
        .jobResults(jobResults)
        .success(true)
        .failedJobName(null)
        .build();
  }

  /**
   * Marks all remaining jobs as SKIPPED and adds them to the result list.
   *
   * @param remaining the list of jobs to skip
   * @param jobResults the list to add skipped job results to
   */
  private void skipRemainingJobs(List<Job> remaining, List<JobResult> jobResults) {
    logger.debug("Marking {} job(s) as SKIPPED", remaining.size());
    for (Job job : remaining) {
      JobResult skippedResult = JobResult.builder()
          .jobName(job.getName())
          .status(JobStatus.SKIPPED)
          .output("Job skipped due to previous job failure")
          .exitCode(0)
          .executionTime(null)
          .build();

      jobResults.add(skippedResult);
      logger.debug("Job '{}' marked as SKIPPED", job.getName());
    }
  }
}
