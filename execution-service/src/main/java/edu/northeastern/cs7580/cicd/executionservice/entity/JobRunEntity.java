package edu.northeastern.cs7580.cicd.executionservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA entity representing a single job execution record in the {@code job_runs} table.
 *
 * <p>Each row corresponds to one job within a stage run. Records are created with
 * {@code status=running} before the job executes and updated with the final status
 * and {@code end_time} once execution completes (or is skipped).
 *
 * <p>The lifecycle of a {@code JobRunEntity} follows this pattern:
 * <ol>
 *   <li>INSERT with {@code status=RUNNING}, {@code start_time=now}, {@code end_time=null}</li>
 *   <li>Job executes inside a Docker container</li>
 *   <li>UPDATE with {@code status=SUCCESS|FAILED}, {@code end_time=now}</li>
 * </ol>
 *
 * <p>Jobs that are skipped due to a prior failure are also recorded with
 * {@code status=FAILED} so the Report Service always has a complete picture
 * of every job in the run.
 *
 * @see StageRunEntity
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "job_runs")
public class JobRunEntity {

  /**
   * Auto-generated surrogate primary key.
   */
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /**
   * Foreign key referencing the parent {@code stage_runs} row.
   *
   * <p>Every job run belongs to exactly one stage run. Deleting the parent
   * stage run cascades to this row (enforced at the DB level).
   */
  @Column(name = "stage_run_id", nullable = false)
  private Long stageRunId;

  /**
   * Logical name of the job as declared in the pipeline YAML configuration.
   *
   * <p>Example: {@code "build"}, {@code "test"}, {@code "deploy"}
   */
  @Column(name = "job_name", nullable = false)
  private String jobName;

  /**
   * Current execution status of this job.
   *
   * <p>Valid values mirror the {@code execution_status} PostgreSQL ENUM:
   * <ul>
   *   <li>{@code "RUNNING"} — job is currently executing</li>
   *   <li>{@code "SUCCESS"} — job completed with exit code 0</li>
   *   <li>{@code "FAILED"}  — job exited with a non-zero code, threw an exception,
   *       or was skipped due to a prior failure</li>
   * </ul>
   *
   * @see edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus
   */
  @Column(name = "status", nullable = false)
  private String status;

  /**
   * Timestamp when this job started executing.
   *
   * <p>Set at INSERT time and does not change thereafter.
   * Uses {@code TIMESTAMP WITH TIME ZONE} in PostgreSQL.
   */
  @Column(name = "start_time", nullable = false)
  private OffsetDateTime startTime;

  /**
   * Timestamp when this job finished executing, or {@code null} while still running.
   *
   * <p>Set during the UPDATE that follows job completion. The difference between
   * {@code end_time} and {@code start_time} represents the wall-clock execution
   * duration of this job.
   */
  @Column(name = "end_time")
  private OffsetDateTime endTime;

  /**
   * Timestamp when this row was first inserted into the database.
   *
   * <p>Set once at INSERT time and never modified thereafter.
   */
  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  /**
   * Timestamp of the most recent update to this row.
   *
   * <p>Updated automatically by a database trigger on every {@code UPDATE}.
   */
  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;
}