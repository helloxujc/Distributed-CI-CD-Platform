package edu.northeastern.cs7580.cicd.pipeline.dryrun;

import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;

/**
 * Defines the contract for formatting a dry-run execution plan for a CI/CD
 * pipeline.
 *
 * <p>This formatter is responsible for converting a validated pipeline model
 * and its derived {@link ExecutionPlan} into a human-readable, YAML-style
 * representation suitable for the {@code dryrun} CLI subcommand.
 *
 * <p>The {@code DryrunFormatter} is expected to enforce the following behavior:
 * <ul>
 *   <li>Render stages in the exact order defined by the execution plan.</li>
 *   <li>Render jobs within each stage in their resolved execution order.</li>
 *   <li>Include relevant job metadata (such as image and script commands)
 *       obtained from the validated pipeline model.</li>
 * </ul>
 *
 * <p>The formatted output is intended for inspection only. While the output
 * must be valid YAML, it does not represent a valid CI/CD pipeline
 * configuration file and must not be reused as input.
 *
 * <p>This interface does not perform validation or execution. Pipeline
 * validation and execution-plan construction are delegated to upstream
 * components.
 *
 * @implNote Implementations must be stateless and side-effect free. Given the
 *     same {@link Pipeline} and {@link ExecutionPlan}, an implementation must
 *     always produce the same output. This design enables safe reuse and
 *     isolated unit testing.
 */
public interface DryrunFormatter {

  /**
   * Formats the given execution plan into a YAML-style output.
   *
   * @param pipeline validated pipeline model used to look up job details
   * @param plan execution plan containing stage/job order
   * @return formatted YAML-style string
   * @throws NullPointerException if any argument is {@code null}
   */
  String format(Pipeline pipeline, ExecutionPlan plan);
}
