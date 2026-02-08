package edu.northeastern.cs7580.cicd.cli.commands;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.dryrun.DefaultDryrunFormatter;
import edu.northeastern.cs7580.cicd.pipeline.dryrun.DryrunFormatter;
import edu.northeastern.cs7580.cicd.pipeline.dryrun.ExecutionOrderBuilder;
import edu.northeastern.cs7580.cicd.pipeline.dryrun.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.services.PipelineValidationService;
import edu.northeastern.cs7580.cicd.pipeline.validators.JobValidator;
import edu.northeastern.cs7580.cicd.pipeline.validators.NeedValidator;
import edu.northeastern.cs7580.cicd.pipeline.validators.StageValidator;
import edu.northeastern.cs7580.cicd.pipeline.validators.YamlValidator;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;

/**
 * Implements the {@code dryrun} CLI subcommand for validating CI/CD pipeline
 * configuration files and previewing their execution order.
 *
 * <p>This command validates the specified pipeline configuration file and,
 * if valid, prints a YAML-style preview of the pipeline execution order.
 * No jobs or stages are executed.
 *
 * <p>Execution order generation and formatting are delegated to
 * {@link ExecutionOrderBuilder} and {@link DryrunFormatter}.
 *
 * @implNote This command is stateless aside from parsed CLI parameters and
 *     returns an explicit exit code via {@link Callable}.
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
  private final ExecutionOrderBuilder orderBuilder;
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
        pipeline -> new ExecutionPlan(
            pipeline.getStages(),
            Map.of()
        ),
        new DefaultDryrunFormatter()
    );
  }

  /**
   * Creates a new {@code DryrunCommand}.
   *
   * @param validationService pipeline validation service
   * @param orderBuilder execution order builder
   * @param formatter dryrun output formatter
   */
  public DryrunCommand(
      PipelineValidationService validationService,
      ExecutionOrderBuilder orderBuilder,
      DryrunFormatter formatter) {
    this.validationService = validationService;
    this.orderBuilder = orderBuilder;
    this.formatter = formatter;
  }

  @Override
  public Integer call() {
    Pipeline pipeline;
    try {
      pipeline = validationService.validateAndParse(Path.of(filePath));
    } catch (ValidationException e) {
      System.err.println(e.getMessage());
      return 1;
    }

    ExecutionPlan plan = orderBuilder.build(pipeline);
    System.out.print(formatter.format(pipeline, plan));
    return 0;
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
