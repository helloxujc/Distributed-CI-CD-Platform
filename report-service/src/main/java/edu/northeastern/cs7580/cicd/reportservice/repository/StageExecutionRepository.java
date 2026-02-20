package edu.northeastern.cs7580.cicd.reportservice.repository;

import edu.northeastern.cs7580.cicd.reportservice.entity.StageExecution;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Reactive repository for querying {@link StageExecution} records from the
 * {@code stage_executions} database table.
 *
 * <p>This repository extends {@link ReactiveCrudRepository} to provide
 * non-blocking database access via R2DBC. It defines custom query methods
 * for looking up stages belonging to a specific pipeline run.
 *
 * <p>Supported queries:
 * <ul>
 *   <li>Find all stage executions for a given pipeline run ID.</li>
 *   <li>Find a specific stage execution by pipeline run ID and stage name.</li>
 * </ul>
 */
@Repository
public interface StageExecutionRepository
    extends ReactiveCrudRepository<StageExecution, Long> {

  /**
   * Finds all stage executions belonging to a pipeline run.
   *
   * @param pipelineRunId the ID of the parent pipeline run
   * @return a {@link Flux} of matching stage executions
   */
  Flux<StageExecution> findByPipelineRunId(Long pipelineRunId);

  /**
   * Finds a single stage execution by pipeline run ID and stage name.
   *
   * @param pipelineRunId the ID of the parent pipeline run
   * @param stageName     the stage name to search for
   * @return a {@link Mono} containing the matching stage, or empty if not found
   */
  Mono<StageExecution> findByPipelineRunIdAndStageName(
      Long pipelineRunId, String stageName);
}
