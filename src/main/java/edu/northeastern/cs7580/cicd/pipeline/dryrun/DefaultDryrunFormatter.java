package edu.northeastern.cs7580.cicd.pipeline.dryrun;

import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import java.util.List;
import java.util.Objects;

/**
 * Default implementation of {@link DryrunFormatter} for rendering a pipeline
 * execution plan in a human-readable YAML-like format.
 *
 * <p>This formatter is responsible for producing the output of the {@code dryrun}
 * CLI subcommand. Given a validated {@link Pipeline} definition and its computed
 * {@link ExecutionPlan}, it renders the ordered stages and jobs along with their
 * execution details, including container images and script commands.
 *
 * <p>The generated output is intended for inspection only and is <strong>not</strong>
 * a valid CI/CD pipeline configuration, although it remains valid YAML. The format
 * reflects the execution order by stage and respects job ordering as determined by
 * dependency resolution.
 *
 * <p>This class performs no validation or execution logic. All semantic validation
 * and execution-plan construction are expected to be completed prior to invocation.
 *
 * @implNote This formatter is stateless and thread-safe. It relies solely on the
 *     provided {@link Pipeline} and {@link ExecutionPlan} inputs and may be reused
 *     across multiple dry-run invocations.
 * @see DryrunFormatter
 * @see ExecutionPlan
 * @see Pipeline
 */
public class DefaultDryrunFormatter implements DryrunFormatter {

  private static final String INDENT_JOB = "    ";
  private static final String INDENT_PROP = "        ";
  private static final String INDENT_LIST = "            ";

  /**
   * Formats a validated pipeline and its execution plan into a YAML-like
   * dry-run output.
   *
   * <p>The returned string shows the execution order of stages and jobs as
   * determined by the {@link ExecutionPlan}, including job images and script
   * commands for inspection purposes only.
   *
   * @param pipeline the validated pipeline definition
   * @param plan the execution plan derived from the pipeline
   * @return a formatted, human-readable dry-run representation
   * @throws NullPointerException if {@code pipeline} or {@code plan} is {@code null}
   */
  @Override
  public String format(Pipeline pipeline, ExecutionPlan plan) {
    Objects.requireNonNull(pipeline, "pipeline");
    Objects.requireNonNull(plan, "plan");

    StringBuilder sb = new StringBuilder();

    for (String stage : plan.getStageOrder()) {
      sb.append(stage).append(":\n");

      for (String jobName : plan.getJobsByStage().getOrDefault(stage, List.of())) {
        sb.append(INDENT_JOB).append(jobName).append(":\n");

        var jobs = pipeline.getJobs() == null ? java.util.Map.<String,
            edu.northeastern.cs7580.cicd.pipeline.entities.Job>of()
            : pipeline.getJobs();
        var job = jobs.get(jobName);
        if (job == null) {
          continue;
        }

        if (job.getImage() != null) {
          sb.append(INDENT_PROP).append("image: ")
              .append(job.getImage()).append("\n");
        }

        List<String> script = job.getScriptCommands();
        if (!script.isEmpty()) {
          sb.append(INDENT_PROP).append("script:\n");
          for (String line : script) {
            sb.append(INDENT_LIST).append("- ")
                .append(line).append("\n");
          }
        }
      }
    }

    return sb.toString();
  }
}