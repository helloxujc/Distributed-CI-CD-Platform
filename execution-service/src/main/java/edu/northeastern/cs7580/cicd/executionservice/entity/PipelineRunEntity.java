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
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.type.PostgreSQLEnumJdbcType;
import org.hibernate.generator.EventType;

/**
 * JPA entity representing a single pipeline execution record in the {@code pipeline_runs} table.
 *
 * <p>Each row corresponds to one execution of a pipeline. Records are created with
 * {@code status=RUNNING} before execution begins and updated with the final status
 * and {@code end_time} once the pipeline completes.
 *
 * <p>The lifecycle of a {@code PipelineRunEntity} follows this pattern:
 * <ol>
 *   <li>INSERT with {@code status=RUNNING}, {@code start_time=now}, {@code end_time=null}</li>
 *   <li>Stages and jobs execute sequentially</li>
 *   <li>UPDATE with {@code status=SUCCESS|FAILED}, {@code end_time=now}</li>
 * </ol>
 *
 * <p>Unlike {@link StageRunEntity} and {@link JobRunEntity}, pipeline runs are not
 * pre-created as {@code PENDING} — they are inserted directly as {@code RUNNING}
 * because the pipeline has already started by the time the row is written.
 *
 * <p>{@code run_no} is automatically assigned by a PostgreSQL trigger on INSERT,
 * incrementing per {@code pipeline_id}. JPA is configured with
 * {@code insertable=false} on this column so the trigger can take ownership.
 * The {@code @Generated} annotation causes Hibernate to issue a SELECT after INSERT
 * so the returned entity already has {@code runNo} populated — no extra query needed.
 *
 * @see PipelineEntity
 * @see StageRunEntity
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "pipeline_runs")
public class PipelineRunEntity {

  /**
   * Auto-generated surrogate primary key.
   *
   * <p>Used as the foreign key in {@code stage_runs} to link stage records
   * back to their parent pipeline run.
   */
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /**
   * Foreign key referencing the parent {@code pipelines} row.
   *
   * <p>Identifies which pipeline definition this run belongs to.
   * Deleting the parent pipeline cascades to this row (enforced at the DB level).
   */
  @Column(name = "pipeline_id", nullable = false)
  private Long pipelineId;

  /**
   * Monotonically increasing run counter scoped to the parent pipeline.
   *
   * <p>This value is automatically assigned by a PostgreSQL trigger on INSERT
   * ({@code trg_pipeline_runs_set_run_no}). JPA does not write this column
   * ({@code insertable=false}); it is populated by the DB and read back via
   * {@code @Generated(event = EventType.INSERT)} — no extra query needed.
   *
   * <p>Example: the third execution of a given pipeline will have {@code run_no=3},
   * regardless of how many other pipelines exist in the table.
   */
  @Generated(event = EventType.INSERT)
  @Column(name = "run_no", nullable = false, insertable = false)
  private Integer runNo;

  /**
   * Current execution status of this pipeline run.
   *
   * <p>Valid values mirror the {@code execution_status} PostgreSQL ENUM:
   * <ul>
   *   <li>{@link ExecutionStatus#RUNNING} — pipeline is currently executing</li>
   *   <li>{@link ExecutionStatus#SUCCESS} — all jobs completed successfully</li>
   *   <li>{@link ExecutionStatus#FAILED}  — one or more jobs failed or were skipped</li>
   * </ul>
   *
   * <p>Pipeline runs are never in {@link ExecutionStatus#PENDING} state — they are
   * inserted directly as {@code RUNNING}.
   */
  @Enumerated(EnumType.STRING)
  @JdbcType(PostgreSQLEnumJdbcType.class)
  @Column(name = "status", nullable = false, columnDefinition = "execution_status")
  private ExecutionStatus status;

  /**
   * Git branch that triggered this pipeline run.
   *
   * <p>Example: {@code "main"}, {@code "feature/new-ui"}
   */
  @Column(name = "git_branch", nullable = false)
  private String gitBranch;

  /**
   * Full 40-character Git commit SHA that was checked out for this run.
   *
   * <p>Example: {@code "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2"}
   */
  @Column(name = "git_hash", length = 40, nullable = false)
  private String gitHash;

  /**
   * Timestamp when this pipeline run started.
   *
   * <p>Set at INSERT time and does not change thereafter.
   * Uses {@code TIMESTAMP WITH TIME ZONE} in PostgreSQL.
   */
  @Column(name = "start_time", nullable = false)
  private OffsetDateTime startTime;

  /**
   * Timestamp when this pipeline run finished, or {@code null} while still running.
   *
   * <p>Set during the UPDATE that follows pipeline completion. The difference
   * between {@code end_time} and {@code start_time} represents the total
   * wall-clock duration of the pipeline run.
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