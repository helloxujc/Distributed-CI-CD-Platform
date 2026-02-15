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
import org.apache.logging.log4j.internal.annotation.SuppressFBWarnings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Service responsible for orchestrating sequential pipeline execution.
 *
 * <p>This service is the core orchestration component of the Execution Service.
 * It receives validated execution plans from the controller, extracts jobs in
 * topological order, and executes them sequentially one at a time. The service
 * implements fail-fast behavior: if any job fails, execution stops immediately
 * and all remaining jobs are marked as SKIPPED.
 *
 * <p><b>Execution Flow:</b>
 * <ol>
 *   <li>Receive an {@link ExecutionPlan} containing stages and jobs</li>
 *   <li>Flatten all jobs from all stages into a single list (preserving topological order)</li>
 *   <li>Execute each job sequentially using {@link DockerExecutor}</li>
 *   <li>Track the status of each job (COMPLETED or FAILED)</li>
 *   <li>On failure, mark all remaining jobs as SKIPPED and return failure result</li>
 *   <li>On success, return result with all completed jobs</li>
 * </ol>
 *
 * <p><b>Job Ordering:</b>
 * Jobs are executed in topological order as determined by the {@link ExecutionPlan}.
 * The execution plan contains stages in sequence, with jobs within each stage already
 * sorted to respect dependencies (jobs that depend on other jobs run after their
 * dependencies). Flattening all jobs from all stages preserves this ordering because:
 * <ul>
 *   <li>Stages execute sequentially (Stage 1 before Stage 2)</li>
 *   <li>Jobs within each stage are already dependency-ordered</li>
 *   <li>Jobs can only depend on other jobs in the same stage</li>
 * </ul>
 *
 * <p><b>Failure Handling:</b>
 * When a job fails (returns {@link JobStatus#FAILED}):
 * <ul>
 *   <li>Execution stops immediately - no further jobs are executed</li>
 *   <li>All remaining jobs in the queue are marked as {@link JobStatus#SKIPPED}</li>
 *   <li>The {@link ExecutionResult} captures which job failed and includes all job results</li>
 *   <li>The failed job's exit code and output are preserved for debugging</li>
 * </ul>
 *
 * <p><b>Thread Safety:</b>
 * This service is thread-safe and stateless. Each execution creates its own local
 * state (job results list) and does not share mutable state between invocations.
 * Multiple concurrent pipeline executions are supported.
 *
 * <p><b>Future Enhancements:</b>
 * In future sprints, this service will be extended to support:
 * <ul>
 *   <li>Parallel job execution (jobs without dependencies run concurrently)</li>
 *   <li>Asynchronous execution (return immediately and track status separately)</li>
 *   <li>Persistent execution tracking (store results in database)</li>
 *   <li>Retry logic for transient failures</li>
 * </ul>
 *
 * <p><b>Example Usage:</b>
 * <blockquote><pre>
 * ExecutionService service = new ExecutionService(dockerExecutor);
 * ExecutionPlan plan = pipelineService.createExecutionPlan(configFile);
 * ExecutionResult result = service.executeSequential(plan);
 *
 * if (result.isSuccess()) {
 *     System.out.println("Pipeline succeeded!");
 * } else {
 *     System.err.println("Pipeline failed at: " + result.getFailedJobName());
 * }
 * </pre></blockquote>
 *
 * @see ExecutionPlan
 * @see ExecutionResult
 * @see DockerExecutor
 * @see JobStatus
 */
@Service
public class ExecutionService {

  private static final Logger logger = LoggerFactory.getLogger(ExecutionService.class);
  @SuppressFBWarnings(value = "EI_EXPOSE_REP2",
      justification = "DockerExecutor is a Spring-managed bean with controlled lifecycle")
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
    List<Job> jobs = plan.getStages().stream()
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
