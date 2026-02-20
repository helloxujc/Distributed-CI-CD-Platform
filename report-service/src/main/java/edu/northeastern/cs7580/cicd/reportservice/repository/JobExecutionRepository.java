package edu.northeastern.cs7580.cicd.reportservice.repository;

import edu.northeastern.cs7580.cicd.reportservice.entity.JobExecution;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Reactive repository for querying {@link JobExecution} records from the
 * {@code job_executions} database table.
 *
 * <p>This repository extends {@link ReactiveCrudRepository} to provide
 * non-blocking database access via R2DBC. It defines custom query methods
 * for looking up jobs belonging to a specific stage execution.
 *
 * <p>Supported queries:
 * <ul>
 *   <li>Find all job executions for a given stage execution ID.</li>
 *   <li>Find a specific job execution by stage execution ID and job name.</li>
 * </ul>
 */
@Repository
public interface JobExecutionRepository
    extends ReactiveCrudRepository<JobExecution, Long> {

  /**
   * Finds all job executions belonging to a stage execution.
   *
   * @param stageExecutionId the ID of the parent stage execution
   * @return a {@link Flux} of matching job executions
   */
  Flux<JobExecution> findByStageExecutionId(Long stageExecutionId);

  /**
   * Finds a single job execution by stage execution ID and job name.
   *
   * @param stageExecutionId the ID of the parent stage execution
   * @param jobName          the job name to search for
   * @return a {@link Mono} containing the matching job, or empty if not found
   */
  Mono<JobExecution> findByStageExecutionIdAndJobName(
      Long stageExecutionId, String jobName);
}
