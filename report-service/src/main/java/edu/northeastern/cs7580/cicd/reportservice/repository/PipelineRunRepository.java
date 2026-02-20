package edu.northeastern.cs7580.cicd.reportservice.repository;

import edu.northeastern.cs7580.cicd.reportservice.entity.PipelineRun;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Reactive repository for querying {@link PipelineRun} records from the
 * {@code pipeline_runs} database table.
 *
 * <p>This repository extends {@link ReactiveCrudRepository} to provide
 * non-blocking database access via R2DBC. It defines custom query methods
 * that Spring Data derives automatically from the method name conventions.
 *
 * <p>Supported queries:
 * <ul>
 *   <li>Find all runs for a given pipeline name (ordered by run number).</li>
 *   <li>Find a specific run by pipeline name and run number.</li>
 * </ul>
 */
@Repository
public interface PipelineRunRepository
    extends ReactiveCrudRepository<PipelineRun, Long> {

  /**
   * Finds all pipeline runs matching the given pipeline name.
   *
   * @param pipelineName the pipeline name to search for
   * @return a {@link Flux} of matching pipeline runs
   */
  Flux<PipelineRun> findByPipelineName(String pipelineName);

  /**
   * Finds a single pipeline run by its pipeline name and run number.
   *
   * @param pipelineName the pipeline name
   * @param runNumber    the sequential run number
   * @return a {@link Mono} containing the matching run, or empty if not found
   */
  Mono<PipelineRun> findByPipelineNameAndRunNumber(
      String pipelineName, int runNumber);
}
