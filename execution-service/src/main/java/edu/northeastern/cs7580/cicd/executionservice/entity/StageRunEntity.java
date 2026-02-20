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
 * JPA entity representing a single stage execution record in the {@code stage_runs} table.
 *
 * <p>Each row corresponds to one stage within a pipeline run. Records are created with
 * {@code status=RUNNING} before the stage begins and updated with the final status
 * and {@code end_time} once all jobs in the stage have completed.
 *
 * <p>The lifecycle of a {@code StageRunEntity} follows this pattern:
 * <ol>
 *   <li>INSERT with {@code status=RUNNING}, {@code start_time=now}, {@code end_time=null}</li>
 *   <li>Each job in the stage executes sequentially</li>
 *   <li>UPDATE with {@code status=SUCCESS|FAILED}, {@code end_time=now}</li>
 * </ol>
 *
 * <p>A stage is marked {@code FAILED} if any of its jobs failed or were skipped
 * due to a prior failure.
 *
 * @see PipelineRunEntity
 * @see JobRunEntity
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "stage_runs")
public class StageRunEntity {

  /**
   * Auto-generated surrogate primary key.
   *
   * <p>Used as the foreign key in {@code job_runs} to link job records
   * back to their parent stage run.
   */
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /**
   * Foreign key referencing the parent {@code pipeline_runs} row.
   *
   * <p>Every stage run belongs to exactly one pipeline run. Deleting the parent
   * pipeline run cascades to this row (enforced at the DB level).
   */
  @Column(name = "pipeline_run_id", nullable = false)
  private Long pipelineRunId;

  /**
   * Logical name of the stage as declared in the pipeline YAML configuration.
   *
   * <p>Example: {@code "build"}, {@code "test"}, {@code "deploy"}
   */
  @Column(name = "stage_name", nullable = false)
  private String stageName;

  /**
   * Current execution status of this stage.
   *
   * <p>Valid values mirror the {@code execution_status} PostgreSQL ENUM:
   * <ul>
   *   <li>{@code "RUNNING"} — stage is currently executing</li>
   *   <li>{@code "SUCCESS"} — all jobs in the stage completed successfully</li>
   *   <li>{@code "FAILED"}  — one or more jobs failed or were skipped</li>
   * </ul>
   *
   * @see edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus
   */
  @Column(name = "status", nullable = false)
  private String status;

  /**
   * Timestamp when this stage started executing.
   *
   * <p>Set at INSERT time and does not change thereafter.
   * Uses {@code TIMESTAMP WITH TIME ZONE} in PostgreSQL.
   */
  @Column(name = "start_time", nullable = false)
  private OffsetDateTime startTime;

  /**
   * Timestamp when this stage finished executing, or {@code null} while still running.
   *
   * <p>Set during the UPDATE that follows stage completion.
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