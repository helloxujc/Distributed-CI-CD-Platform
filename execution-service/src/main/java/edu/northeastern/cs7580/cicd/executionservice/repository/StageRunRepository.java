package edu.northeastern.cs7580.cicd.executionservice.repository;

import edu.northeastern.cs7580.cicd.executionservice.entity.StageRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link StageRunEntity}.
 *
 * <p>Provides standard CRUD operations for the {@code stage_runs} table.
 * Spring automatically generates the implementation at startup — no manual
 * SQL or {@code EntityManager} code is required.
 *
 * <p>Inherited operations include:
 * <ul>
 *   <li>{@code save(entity)} — INSERT a new stage run row or UPDATE an existing one</li>
 *   <li>{@code findById(id)} — look up a stage run by its surrogate key</li>
 *   <li>{@code deleteById(id)} — delete a stage run row</li>
 * </ul>
 *
 * @see StageRunEntity
 */
public interface StageRunRepository extends JpaRepository<StageRunEntity, Long> {
}