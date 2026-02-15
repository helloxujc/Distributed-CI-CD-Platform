package edu.northeastern.cs7580.cicd.executionservice.service;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
import edu.northeastern.cs7580.cicd.executionservice.executor.DockerExecutor;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobStatus;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
 * ExecutionService service = new ExecutionService(dockerExecutor, workspaceService);
 * ExecutionPlan plan = pipelineService.createExecutionPlan(configFile);
 * ExecutionResult result = service.executeSequential(plan, gitMetadata);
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

  private final DockerExecutor dockerExecutor;
  private final WorkspaceService workspaceService;

  /**
   * Creates an execution service with required dependencies.
   *
   * @param dockerExecutor job executor backed by Docker containers
   * @param workspaceService service that prepares and cleans up workspaces
   */
  public ExecutionService(DockerExecutor dockerExecutor, WorkspaceService workspaceService) {
    this.dockerExecutor = dockerExecutor;
    this.workspaceService = workspaceService;
  }

  /**
   * Executes the provided execution plan sequentially using a workspace prepared from git metadata.
   *
   * @param plan the execution plan
   * @param gitMetadata repository metadata for preparing the workspace
   * @return the execution result
   */
  public ExecutionResult executeSequential(ExecutionPlan plan, GitMetadata gitMetadata) {
    Path workspacePath = workspaceService.prepareWorkspace(gitMetadata);
    try {
      return executeSequentialWithWorkspace(plan, workspacePath);
    } finally {
      workspaceService.cleanupWorkspace(workspacePath);
    }
  }

  /**
   * Executes the plan sequentially using a shared workspace directory.
   *
   * @param plan the execution plan
   * @param workspacePath the workspace directory
   * @return the execution result
   */
  private ExecutionResult executeSequentialWithWorkspace(ExecutionPlan plan, Path workspacePath) {
    List<JobResult> jobResults = new ArrayList<>();
    Map<String, JobStatus> jobStatusMap = new HashMap<>();

    List<Job> orderedJobs =
        plan.getStages().stream()
            .flatMap(stage -> stage.getJobs().stream())
            .toList();

    for (Job job : orderedJobs) {
      boolean canRun = true;
      List<String> needs = job.getNeeds();
      if (needs != null) {
        for (String dependency : needs) {
          if (jobStatusMap.getOrDefault(dependency, JobStatus.SKIPPED) != JobStatus.COMPLETED) {
            canRun = false;
            break;
          }
        }
      }

      if (!canRun) {
        JobResult skipped =
            JobResult.builder()
                .jobName(job.getName())
                .status(JobStatus.SKIPPED)
                .output("Job skipped due to previous job failure")
                .exitCode(0)
                .executionTime(null)
                .build();
        jobResults.add(skipped);
        jobStatusMap.put(job.getName(), JobStatus.SKIPPED);
        continue;
      }

      JobResult result = dockerExecutor.executeJob(job, workspacePath);
      jobResults.add(result);
      jobStatusMap.put(job.getName(), result.getStatus());

      if (result.getStatus() == JobStatus.FAILED) {
        markRemainingAsSkipped(orderedJobs, jobStatusMap, jobResults);
        break;
      }
    }

    boolean success = jobResults.stream().allMatch(r -> r.getStatus() == JobStatus.COMPLETED);
    String failedJobName =
        jobResults.stream()
            .filter(r -> r.getStatus() == JobStatus.FAILED)
            .map(JobResult::getJobName)
            .findFirst()
            .orElse(null);

    return ExecutionResult.builder()
        .jobResults(jobResults)
        .success(success)
        .failedJobName(failedJobName)
        .build();
  }

  /**
   * Marks all remaining unexecuted jobs as skipped after a failure.
   *
   * @param orderedJobs all jobs in execution order
   * @param jobStatusMap status map for jobs already processed
   * @param jobResults list to append skipped job results to
   */
  private void markRemainingAsSkipped(
      List<Job> orderedJobs, Map<String, JobStatus> jobStatusMap, List<JobResult> jobResults) {
    for (Job remaining : orderedJobs) {
      if (jobStatusMap.containsKey(remaining.getName())) {
        continue;
      }
      JobResult skipped =
          JobResult.builder()
              .jobName(remaining.getName())
              .status(JobStatus.SKIPPED)
              .output("Job skipped due to previous job failure")
              .exitCode(0)
              .executionTime(null)
              .build();
      jobResults.add(skipped);
      jobStatusMap.put(remaining.getName(), JobStatus.SKIPPED);
    }
  }
}

