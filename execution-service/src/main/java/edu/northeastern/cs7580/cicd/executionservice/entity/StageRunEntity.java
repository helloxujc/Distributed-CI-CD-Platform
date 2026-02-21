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
 * JPA entity representing a single stage execution record in the {@code stage_runs} table.
 *
 * <p>Each row corresponds to one stage within a pipeline run. Records are created as
 * {@code PENDING} before execution begins, transitioned to {@code RUNNING} when the
 * stage starts, and updated with the final status and {@code end_time} once all jobs
 * in the stage have completed.
 *
 * <p>The lifecycle of a {@code StageRunEntity} follows this pattern:
 * <ol>
 *   <li>INSERT with {@code status=PENDING}, {@code start_time=now}, {@code end_time=null}
 *       — row is pre-created so the UI can render the full plan immediately</li>
 *   <li>UPDATE to {@code status=RUNNING} when the stage begins executing</li>
 *   <li>Each job in the stage executes sequentially</li>
 *   <li>UPDATE with {@code status=SUCCESS|FAILED}, {@code end_time=now}</li>
 * </ol>
 *
 * <p>A stage is marked {@code FAILED} if any of its jobs failed or were skipped due to
 * a prior failure. Stages that are entirely skipped (because an earlier stage already
 * failed) transition directly from {@code PENDING} to {@code FAILED}, bypassing the
 * {@code RUNNING} state.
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
   *   <li>{@link ExecutionStatus#PENDING}  — row created, execution has not started yet</li>
   *   <li>{@link ExecutionStatus#RUNNING}  — stage is currently executing</li>
   *   <li>{@link ExecutionStatus#SUCCESS}  — all jobs in the stage completed successfully</li>
   *   <li>{@link ExecutionStatus#FAILED}   — one or more jobs failed, were skipped, or
   *       the entire stage was skipped due to a prior stage failure</li>
   * </ul>
   */
  @Enumerated(EnumType.STRING)
  @JdbcType(PostgreSQLEnumJdbcType.class)
  @Column(name = "status", nullable = false, columnDefinition = "execution_status")
  private ExecutionStatus status;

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