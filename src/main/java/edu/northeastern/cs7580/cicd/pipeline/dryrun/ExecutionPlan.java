package edu.northeastern.cs7580.cicd.pipeline.dryrun;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Represents a derived execution plan for a validated CI/CD pipeline.
 *
 * <p>This model is responsible for capturing the resolved execution order of
 * stages and jobs after pipeline validation has completed. It provides a
 * structural view of how the pipeline will be executed, independent of any
 * runtime execution or environment concerns.
 *
 * <p>The {@code ExecutionPlan} captures the following information:
 * <ul>
 *   <li>The total ordering of stages as they must be executed.</li>
 *   <li>The ordered list of jobs within each stage.</li>
 * </ul>
 *
 * <p>This model contains no pipeline semantics such as scripts, images, or
 * execution logic. It exists solely as an immutable, read-only representation
 * of execution ordering derived from a validated pipeline definition.
 *
 * <p>{@code ExecutionPlan} instances are typically consumed by higher-level
 * components such as dry-run formatters or execution orchestrators.
 *
 * @implNote This model is immutable after construction and is safe to share
 *     across threads. It is intended to be a pure data carrier with no side
 *     effects.
 */
public final class ExecutionPlan {

  private final List<String> stageOrder;
  private final Map<String, List<String>> jobsByStage;

  /**
   * Creates a new execution plan.
   *
   * @param stageOrder ordered list of stage names
   * @param jobsByStage mapping from stage name to ordered job names
   * @throws NullPointerException if any argument is {@code null}
   */
  public ExecutionPlan(List<String> stageOrder, Map<String, List<String>> jobsByStage) {
    this.stageOrder = Collections.unmodifiableList(Objects.requireNonNull(stageOrder));
    this.jobsByStage = Collections.unmodifiableMap(Objects.requireNonNull(jobsByStage));
  }

  /**
   * Returns the ordered list of stages.
   *
   * @return stage execution order
   */
  public List<String> getStageOrder() {
    return stageOrder;
  }

  /**
   * Returns the ordered jobs for each stage.
   *
   * @return mapping from stage name to ordered job names
   */
  public Map<String, List<String>> getJobsByStage() {
    return jobsByStage;
  }
}
