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
 * R2DBC entity representing a single pipeline execution record stored in the
 * {@code pipeline_runs} database table.
 *
 * <p>Each row in this table corresponds to one invocation of a CI/CD pipeline.
 * The entity captures the pipeline identity, sequential run number, overall
 * execution status, Git repository metadata, and start/end timestamps.
 *
 * <p>The combination of {@code pipelineName} and {@code runNumber} is unique,
 * enforced by a database constraint. This allows the Report Service to look up
 * a specific run by its pipeline name and run number.
 *
 * <p>Fields in this entity map to the project requirement's pipeline execution
 * information table:
 * <ul>
 *   <li>{@code pipelineName} — the pipeline's name from the YAML configuration</li>
 *   <li>{@code runNumber} — incrementing counter for executions of this pipeline</li>
 *   <li>{@code status} — {@code "success"} or {@code "failed"}</li>
 *   <li>{@code gitRepo}, {@code gitBranch}, {@code gitHash} — Git metadata</li>
 *   <li>{@code startTime}, {@code endTime} — execution timestamps</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table("pipeline_runs")
public class PipelineRun {

  @Id
  private Long id;

  @Column("pipeline_name")
  private String pipelineName;

  @Column("run_number")
  private Integer runNumber;

  private String status;

  @Column("git_repo")
  private String gitRepo;

  @Column("git_branch")
  private String gitBranch;

  @Column("git_hash")
  private String gitHash;

  @Column("start_time")
  private OffsetDateTime startTime;

  @Column("end_time")
  private OffsetDateTime endTime;
}
