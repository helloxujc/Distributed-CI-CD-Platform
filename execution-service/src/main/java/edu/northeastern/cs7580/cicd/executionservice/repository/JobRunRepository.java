package edu.northeastern.cs7580.cicd.executionservice.repository;

import edu.northeastern.cs7580.cicd.executionservice.entity.JobRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link JobRunEntity}.
 *
 * <p>Provides standard CRUD operations for the {@code job_runs} table.
 * Spring automatically generates the implementation at startup — no
 * manual SQL or {@code EntityManager} code is required.
 *
 * <p>Inherited operations include:
 * <ul>
 *   <li>{@code save(entity)} — INSERT or UPDATE a job run row</li>
 *   <li>{@code findById(id)} — look up a job run by its surrogate key</li>
 *   <li>{@code deleteById(id)} — delete a job run row</li>
 * </ul>
 *
 * @see JobRunEntity
 */
public interface JobRunRepository extends JpaRepository<JobRunEntity, Long> {
}