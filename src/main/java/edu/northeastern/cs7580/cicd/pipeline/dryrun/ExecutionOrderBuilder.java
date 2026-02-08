package edu.northeastern.cs7580.cicd.pipeline.dryrun;

import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;

/**
 * Builds an {@link ExecutionPlan} from a validated {@link Pipeline}.
 *
 * <p>This component derives the execution ordering of stages and jobs based on
 * the pipeline configuration and its resolved dependencies. It assumes that
 * all structural and semantic validation has already been performed and does
 * not revalidate the pipeline definition.
 *
 * <p>The resulting {@link ExecutionPlan} contains only ordering information and
 * no execution logic or runtime metadata.
 *
 * @implNote This builder is stateless and deterministic. Given the same
 *     validated {@link Pipeline}, it will always produce the same
 *     {@link ExecutionPlan}.
 */
public interface ExecutionOrderBuilder {

  /**
   * Builds an execution plan from the given pipeline.
   *
   * @param pipeline validated pipeline configuration model
   * @return execution plan containing stage order and per-stage job order
   * @throws NullPointerException if {@code pipeline} is {@code null}
   */
  ExecutionPlan build(Pipeline pipeline);
}
