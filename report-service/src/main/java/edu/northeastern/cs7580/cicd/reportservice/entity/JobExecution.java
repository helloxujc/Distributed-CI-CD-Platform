package edu.northeastern.cs7580.cicd.reportservice.entity;

import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * R2DBC entity representing a single job execution record stored in the
 * {@code job_executions} database table.
 *
 * <p>Each row in this table corresponds to one job within a stage execution.
 * A job is the smallest unit of work in a pipeline — it runs a set of
 * commands inside a Docker container with a specified image.
 *
 * <p>The entity is linked to its parent stage execution via
 * {@code stageExecutionId}, which references the {@code stage_executions}
 * table.
 *
 * <p>Fields in this entity map to the project requirement's job execution
 * information table:
 * <ul>
 *   <li>{@code stageExecutionId} — foreign key to the owning stage execution</li>
 *   <li>{@code jobName} — the name of this job</li>
 *   <li>{@code status} — {@code "success"} or {@code "failed"}</li>
 *   <li>{@code startTime}, {@code endTime} — execution timestamps</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table("job_executions")
public class JobExecution {

  @Id
  private Long id;

  @Column("stage_execution_id")
  private Long stageExecutionId;

  @Column("job_name")
  private String jobName;

  private String status;

  @Column("start_time")
  private OffsetDateTime startTime;

  @Column("end_time")
  private OffsetDateTime endTime;
}
