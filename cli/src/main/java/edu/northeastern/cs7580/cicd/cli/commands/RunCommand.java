package edu.northeastern.cs7580.cicd.cli.commands;

import edu.northeastern.cs7580.cicd.cli.clients.ApiGatewayClient;
import edu.northeastern.cs7580.cicd.cli.clients.PipelineExecutionClient;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunRequestDto;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunResponseDto;
import edu.northeastern.cs7580.cicd.cli.cores.ExitCodes;
import edu.northeastern.cs7580.cicd.cli.cores.OptionValidator;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import picocli.CommandLine;

/**
 * Implements the {@code run} CLI subcommand for executing CI/CD pipelines.
 *
 * <p>This command executes a pipeline identified either by its name or by
 * specifying a configuration file path. Exactly one of {@code --name} or
 * {@code --file} must be provided.
 *
 * <p>Optional Git options allow specifying the branch and commit to use for
 * execution. If not provided, the default branch {@code main} and the latest
 * commit are assumed.
 *
 * <p>This class currently defines only the CLI interface layer. Validation,
 * Git state checks, and HTTP delegation will be added incrementally.
 */
@CommandLine.Command(
    name = "run",
    description = "Execute a CI/CD pipeline by name or configuration file.",
    mixinStandardHelpOptions = true,
    optionListHeading = "%nOptions:%n",
    footer = {
        "",
        "Usage examples:",
        "  cicd run --name default",
        "  cicd run --file .pipelines/release.yaml",
        "  cicd run --name default --branch my-feature",
        "  cicd run --name default --branch my-feature --commit 61b1b60",
        ""
    }
)
public final class RunCommand implements Callable<Integer> {

  /** Pipeline name defined under .pipelines. */
  @CommandLine.Option(
      names = "--name",
      description = "Pipeline name defined in a YAML file under .pipelines. "
          + "Exactly one of --name or --file must be provided."
  )
  private String name;

  /** Relative path to a pipeline configuration file. */
  @CommandLine.Option(
      names = "--file",
      description = "Path to a pipeline YAML file under .pipelines (relative to repo root). "
          + "Exactly one of --name or --file must be provided."
  )
  private Path file;

  /** Git branch to execute from. */
  @CommandLine.Option(
      names = "--branch",
      defaultValue = "main",
      description = "Git branch to use for the pipeline run (default: ${DEFAULT-VALUE})."
  )
  private String branch;

  /** Git commit hash or the keyword 'latest'. */
  @CommandLine.Option(
      names = "--commit",
      defaultValue = "latest",
      description = "Git commit to use on the selected branch (default: ${DEFAULT-VALUE}). "
          + "Use 'latest' to select the branch HEAD."
  )
  private String commit;

  private final PipelineExecutionClient executionClient;

  /** Creates a run command using the default {@link ApiGatewayClient}. */
  public RunCommand() {
    this(new ApiGatewayClient());
  }

  /**
   * Creates a run command with an injected API gateway client.
   *
   * @param executionClient gateway client to use
   */
  public RunCommand(PipelineExecutionClient executionClient) {
    if (executionClient == null) {
      throw new IllegalArgumentException("executionClient must not be null");
    }
    this.executionClient = executionClient;
  }

  /**
   * Executes the run command.
   *
   * @return process exit code
   */
  @Override
  public Integer call() {
    try {
      OptionValidator.validateRunOptions(name, file, new CommandLine(this));
    } catch (CommandLine.ParameterException e) {
      System.err.println(e.getMessage());
      return ExitCodes.INVALID_CLI_ARGUMENTS;
    }

    String filePath = file == null ? null : file.toString();
    RunRequestDto request = new RunRequestDto(name, filePath, branch, commit);

    try {
      RunResponseDto response = executionClient.executePipeline(request);

      System.out.println("Pipeline started. Run ID: " + response.getRunId());
      System.out.println("Status: " + response.getStatus());

      if (response.getMessage() != null && !response.getMessage().isBlank()) {
        System.out.println(response.getMessage());
      }

      return ExitCodes.OK;

    } catch (Exception e) {
      System.err.println(e.getMessage());
      return ExitCodes.RUNTIME_EXECUTION_ERROR;
    }
  }
}

