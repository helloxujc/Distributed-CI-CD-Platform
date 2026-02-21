package edu.northeastern.cs7580.cicd.executionservice.repository;

import edu.northeastern.cs7580.cicd.executionservice.entity.PipelineRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link PipelineRunEntity}.
 *
 * <p>Provides standard CRUD operations for the {@code pipeline_runs} table.
 * Spring automatically generates the implementation at startup — no manual
 * SQL or {@code EntityManager} code is required.
 *
 * <p>Inherited operations include:
 * <ul>
 *   <li>{@code save(entity)} — INSERT a new run row or UPDATE an existing one</li>
 *   <li>{@code findById(id)} — look up a run by its surrogate key</li>
 *   <li>{@code deleteById(id)} — delete a run row</li>
 * </ul>
 *
 * <p>The {@code run_no} column is assigned automatically by a PostgreSQL trigger
 * ({@code trg_pipeline_runs_set_run_no}) scoped per {@code pipeline_id}.
 * JPA sets {@code insertable=false} and {@code updatable=false} on that column
 * so the trigger takes ownership. The {@code @Generated(event = EventType.INSERT)}
 * annotation causes Hibernate to issue a SELECT after INSERT, so the entity
 * returned from {@code save()} already has the trigger-assigned value populated —
 * no extra query is needed.
 *
 * @see PipelineRunEntity
 */
public interface PipelineRunRepository extends JpaRepository<PipelineRunEntity, Long> {
}