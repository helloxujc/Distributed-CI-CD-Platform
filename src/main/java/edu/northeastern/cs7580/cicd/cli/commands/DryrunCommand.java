package edu.northeastern.cs7580.cicd.cli.commands;

import edu.northeastern.cs7580.cicd.cli.formatter.DryrunFormatter;
import edu.northeastern.cs7580.cicd.cli.formatter.DefaultDryrunFormatter;
import edu.northeastern.cs7580.cicd.pipeline.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipeline.api.PipelineServiceFactory;
import edu.northeastern.cs7580.cicd.pipeline.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.internal.services.PipelineValidationService;
import edu.northeastern.cs7580.cicd.pipeline.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipeline.model.Pipeline;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import lombok.Getter;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;

/**
 * Implements the {@code dryrun} CLI subcommand for validating CI/CD pipeline
 * configuration files and previewing their execution order.
 *
 * <p>This command is responsible for validating the specified pipeline
 * configuration file and, if validation succeeds, generating a dry-run
 * execution plan without executing any jobs or stages.
 *
 * <p>The {@code DryrunCommand} performs the following high-level steps:
 * <ul>
 *   <li>Validates and parses the pipeline configuration file.</li>
 *   <li>Builds an execution plan that resolves stage ordering and job
 *       dependencies.</li>
 *   <li>Formats the execution plan as a human-readable, YAML-style preview.</li>
 * </ul>
 *
 * <p>Pipeline semantic validation and execution plan construction are delegated
 * to {@link PipelineService} from the pipeline validation library, while
 * presentation of the execution plan is handled by {@link DryrunFormatter}.
 *
 * <p>Validation errors are reported directly to standard error, and the command
 * returns a non-zero exit code to indicate failure.
 *
 * <p>Unless otherwise noted, passing {@code null} dependencies to the
 * constructor will result in a {@link NullPointerException}.
 *
 * @implNote This command is stateless aside from its parsed CLI parameters and
 *     is safe to reuse across invocations. The {@link PipelineService} instance
 *     is created fresh for each command instance via {@link PipelineServiceFactory}.
 * @see PipelineService
 * @see PipelineServiceFactory
 * @see DryrunFormatter
 */
@Command(
    name = "dryrun",
    description = "Validate a pipeline file and print the execution order as YAML",
    mixinStandardHelpOptions = true
)
public class DryrunCommand implements Callable<Integer> {

  @Getter
  @Parameters(index = "0", description = "Path to a pipeline YAML file, relative to the repo root")
  private String filePath;

  private final PipelineService pipelineService;
  private final DryrunFormatter formatter;

  /**
   * Creates a new {@code DryrunCommand} for Picocli reflection.
   *
   * <p>This no-argument constructor is required by Picocli for automatic
   * command instantiation. It initializes the command with default
   * dependencies: a new {@link PipelineService} instance created via
   * {@link PipelineServiceFactory} and a {@link DefaultDryrunFormatter}
   * for output formatting.
   */
  public DryrunCommand() {
    this(
        PipelineServiceFactory.create(),
        new DefaultDryrunFormatter()
    );
  }

  /**
   * Creates a new {@code DryrunCommand} with injected dependencies.
   *
   * <p>This constructor supports dependency injection for testing purposes,
   * allowing mock implementations of the pipeline service and formatter to
   * be provided.
   *
   * @param pipelineService the pipeline service for validation and plan generation
   * @param formatter the formatter for execution plan output
   */
  public DryrunCommand(
      PipelineService pipelineService,
      DryrunFormatter formatter) {
    this.pipelineService = pipelineService;
    this.formatter = formatter;
  }

  public DryrunCommand(
      DryrunFormatter formatter) {
    this.pipelineService = PipelineServiceFactory.create();
    this.formatter = formatter;
  }

  /**
   * Executes the {@code dryrun} command.
   *
   * <p>This method validates and parses the pipeline configuration file specified
   * by the CLI argument, builds an execution plan from the validated pipeline,
   * and prints a YAML-style preview of the execution plan to standard output.
   *
   * <p>The execution plan shows the order in which stages and jobs would execute,
   * including dependency relationships between jobs. No actual job execution occurs.
   *
   * <p>If pipeline validation fails, the validation error message is printed to
   * standard error and a non-zero exit code is returned.
   *
   * @return {@code 0} if validation and formatting succeed; {@code 1} if validation fails
   */
  @Override
  public Integer call() {
    try {
      Pipeline pipeline = pipelineService.validatePipeline(Path.of(filePath));
      ExecutionPlan plan = pipelineService.createExecutionPlan(Path.of(filePath));
      System.out.println("OK: dryrun validation succeeded");
      System.out.print(formatter.format(pipeline, plan));
      return 0;
    } catch (ValidationException e) {
      System.err.println(e.getMessage());
      return 1;
    }
  }

}
