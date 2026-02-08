package edu.northeastern.cs7580.cicd.cli.commands;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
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
 * <p>This command validates the specified pipeline configuration file using the
 * same semantic and structural validation rules as the {@code verify} command,
 * but does not execute the pipeline. Instead, it serves as a safe preview
 * mechanism that allows users to confirm correctness before running a pipeline.
 *
 * <p>The {@code DryrunCommand} performs the following steps:
 * <ul>
 *   <li>Accepts a repo-relative path to a pipeline configuration file.</li>
 *   <li>Delegates YAML parsing and semantic validation to
 *       {@link PipelineValidationService}.</li>
 *   <li>Reports any validation errors to standard error with a non-zero
 *       exit code.</li>
 *   <li>On successful validation, prints a placeholder success message
 *       indicating that execution plan generation is not yet implemented.</li>
 * </ul>
 *
 * <p>This command does not execute any jobs or stages and produces no side
 * effects beyond validation and output to standard output or error.
 *
 * <p>Unless otherwise noted, passing {@code null} dependencies to the
 * constructor will result in a {@link NullPointerException}.
 *
 * @implNote This command is stateless aside from its parsed CLI parameters and
 *     returns an explicit exit code via {@link java.util.concurrent.Callable}
 *     rather than terminating the JVM directly. Dependency injection is
 *     supported to facilitate isolated unit testing of validation behavior.
 * @see PipelineValidationService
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

  /**
   * Creates a new {@code DryrunCommand} for Picocli reflection.
   */
  public DryrunCommand() {
    this(new PipelineValidationService(
        new YamlValidator(),
        new StageValidator(),
        new JobValidator(),
        new NeedValidator()
    ));
  }

  /**
   * Creates a new {@code DryrunCommand}.
   *
   * @param validationService shared pipeline validation service
   */
  public DryrunCommand(PipelineValidationService validationService) {
    this.validationService = validationService;
  }

  @Override
  public Integer call() {
    try {
      validationService.validateAndParse(Path.of(filePath));
    } catch (ValidationException e) {
      System.err.println(e.getMessage());
      return 1;
    }

    System.out.println("OK: dryrun validation succeeded (execution plan not implemented yet)");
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

