package edu.northeastern.cs7580.cicd.cli.commands;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.builder.ExecutionPlanBuilder;
import edu.northeastern.cs7580.cicd.pipeline.dryrun.DefaultDryrunFormatter;
import edu.northeastern.cs7580.cicd.pipeline.dryrun.DryrunFormatter;
import edu.northeastern.cs7580.cicd.pipeline.entities.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.services.PipelineValidationService;
import edu.northeastern.cs7580.cicd.pipeline.validators.JobValidator;
import edu.northeastern.cs7580.cicd.pipeline.validators.NeedValidator;
import edu.northeastern.cs7580.cicd.pipeline.validators.StageValidator;
import edu.northeastern.cs7580.cicd.pipeline.validators.YamlValidator;
import java.nio.file.Path;
import java.util.concurrent.Callable;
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
 * <p>Pipeline semantic validation is delegated to
 * {@link PipelineValidationService}, while execution plan construction is
 * handled by {@link ExecutionPlanBuilder}. Presentation of the execution plan
 * is delegated to {@link DryrunFormatter}.
 *
 * <p>Validation errors are reported directly to standard error, and the command
 * returns a non-zero exit code to indicate failure.
 *
 * <p>Unless otherwise noted, passing {@code null} dependencies to the
 * constructor will result in a {@link NullPointerException}.
 *
 * @implNote This command is stateless aside from its parsed CLI parameters and
 *     is safe to reuse across invocations. Dependency injection is supported
 *     primarily to enable isolated unit testing of validation, planning, and
 *     formatting behavior.
 */
@Command(
    name = "dryrun",
    description = "Validate a pipeline file and print the execution order as YAML",
    mixinStandardHelpOptions = true
)
public class DryrunCommand implements Callable<Integer> {

  @Parameters(index = "0", description = "Path to a pipeline YAML file, relative to the repo root")
  private String filePath;

  private final PipelineValidationService validationService;
  private final ExecutionPlanBuilder planBuilder;
  private final DryrunFormatter formatter;

  /**
   * Creates a new {@code DryrunCommand} for Picocli reflection.
   */
  public DryrunCommand() {
    this(
        new PipelineValidationService(
            new YamlValidator(),
            new StageValidator(),
            new JobValidator(),
            new NeedValidator()
        ),
        new ExecutionPlanBuilder(),
        new DefaultDryrunFormatter()
    );
  }

  /**
   * Creates a new {@code DryrunCommand}.
   *
   * @param validationService pipeline validation service
   * @param planBuilder execution plan builder
   * @param formatter dryrun output formatter
   */
  public DryrunCommand(
      PipelineValidationService validationService,
      ExecutionPlanBuilder planBuilder,
      DryrunFormatter formatter) {
    this.validationService = validationService;
    this.planBuilder = planBuilder;
    this.formatter = formatter;
  }

  /**
   * Executes the {@code dryrun} command.
   *
   * <p>This method validates and parses the pipeline configuration file specified
   * by the CLI argument, builds an execution plan from the validated pipeline,
   * and prints a YAML-style preview of the execution plan to standard output.
   *
   * <p>If pipeline validation fails, the validation error message is printed to
   * standard error and a non-zero exit code is returned.
   *
   * @return {@code 0} if validation and formatting succeed; {@code 1} if validation fails
   */
  @Override
  public Integer call() {
    try {
      Pipeline pipeline = validationService.validateAndParse(Path.of(filePath));
      ExecutionPlan plan = planBuilder.build(pipeline);
      System.out.println("OK: dryrun validation succeeded");
      System.out.print(formatter.format(pipeline, plan));
      return 0;
    } catch (ValidationException e) {
      System.err.println(e.getMessage());
      return 1;
    }
  }

  /**
   * Returns the file path argument.
   *
   * @return file path provided by the user
   */
  public String getFilePath() {
    return filePath;
  }
}
