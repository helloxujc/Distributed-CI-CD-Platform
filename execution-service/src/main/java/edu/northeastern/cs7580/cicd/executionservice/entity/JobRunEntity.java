package edu.northeastern.cs7580.cicd.executionservice.entity;

import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.type.PostgreSQLEnumJdbcType;

/**
 * JPA entity representing a single job execution record in the {@code job_runs} table.
 *
 * <p>Each row corresponds to one job within a stage run. Records are created as
 * {@code PENDING} before execution begins, transitioned to {@code RUNNING} when the
 * job starts, and updated with the final status and {@code end_time} once execution
 * completes.
 *
 * <p>The lifecycle of a {@code JobRunEntity} follows this pattern:
 * <ol>
 *   <li>INSERT with {@code status=PENDING}, {@code start_time=now}, {@code end_time=null}
 *       — row is pre-created so the UI can render the full plan immediately</li>
 *   <li>UPDATE to {@code status=RUNNING} when the job begins executing</li>
 *   <li>Job executes inside a Docker container</li>
 *   <li>UPDATE with {@code status=SUCCESS|FAILED}, {@code end_time=now}</li>
 * </ol>
 *
 * <p>Jobs that are skipped due to a prior failure transition directly from
 * {@code PENDING} to {@code FAILED}, bypassing the {@code RUNNING} state, so the
 * Report Service always has a complete picture of every job in the run.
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
   *   <li>{@link ExecutionStatus#PENDING}  — row created, execution has not started yet</li>
   *   <li>{@link ExecutionStatus#RUNNING}  — job is currently executing</li>
   *   <li>{@link ExecutionStatus#SUCCESS}  — job completed with exit code 0</li>
   *   <li>{@link ExecutionStatus#FAILED}   — job exited with a non-zero code, threw an
   *       exception, or was skipped due to a prior failure</li>
   * </ul>
   */
  @Enumerated(EnumType.STRING)
  @JdbcType(PostgreSQLEnumJdbcType.class)
  @Column(name = "status", nullable = false, columnDefinition = "execution_status")
  private ExecutionStatus status;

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