package edu.northeastern.cs7580.cicd.cli.commands;

import edu.northeastern.cs7580.cicd.cli.clients.ApiGatewayClient;
import edu.northeastern.cs7580.cicd.cli.clients.PipelineExecutionClient;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunRequestDto;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunResponseDto;
import edu.northeastern.cs7580.cicd.cli.cores.DefaultGitStateValidator;
import edu.northeastern.cs7580.cicd.cli.cores.ExitCodes;
import edu.northeastern.cs7580.cicd.cli.cores.GitStateException;
import edu.northeastern.cs7580.cicd.cli.cores.GitStateValidator;
import edu.northeastern.cs7580.cicd.cli.cores.OptionValidator;
import edu.northeastern.cs7580.cicd.cli.cores.RepoRootDetector;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.Callable;
import picocli.CommandLine;

/**
 * Implements the {@code run} CLI subcommand for executing CI/CD pipelines.
 *
 * <p>This command is responsible for validating the invocation context and
 * input options before delegating execution to the controller via HTTP. It
 * ensures that the CLI is executed from within a Git repository and that the
 * requested branch/commit matches the current repository state to avoid
 * confusion about which code version is being executed.
 *
 * <p>The {@code RunCommand} enforces the following rules:
 * <ul>
 *   <li>Exactly one of {@code --name} or {@code --file} must be provided.</li>
 *   <li>The CLI must be executed from within a Git repository
 *       (a {@code .git/} directory must be found by traversing upward).</li>
 *   <li>If {@code --branch} is specified, it must match the current branch
 *       (detached HEAD is rejected when a branch is required).</li>
 *   <li>If {@code --commit} is specified and not {@code latest}, it must match
 *       the current {@code HEAD} commit (full SHA or prefix).</li>
 * </ul>
 *
 * <p>Remote execution is delegated to {@link PipelineExecutionClient}.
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
  private final RepoRootDetector repoRootDetector;
  private final GitStateValidator gitStateValidator;

  /** Creates a run command using the default {@link ApiGatewayClient}. */
  public RunCommand() {
    this(new ApiGatewayClient(), new RepoRootDetector(), new DefaultGitStateValidator());
  }

  /**
   * Creates a run command with an injected execution client.
   *
   * @param executionClient gateway client to use
   */
  public RunCommand(PipelineExecutionClient executionClient) {
    this(executionClient, new RepoRootDetector(), new DefaultGitStateValidator());
  }

  /**
   * Creates a run command with injected dependencies.
   *
   * @param executionClient gateway client to use
   * @param repoRootDetector repository root detector
   * @param gitStateValidator git state validator
   */
  public RunCommand(
      PipelineExecutionClient executionClient,
      RepoRootDetector repoRootDetector,
      GitStateValidator gitStateValidator) {
    this.executionClient = Objects.requireNonNull(executionClient, "executionClient");
    this.repoRootDetector = Objects.requireNonNull(repoRootDetector, "repoRootDetector");
    this.gitStateValidator = Objects.requireNonNull(gitStateValidator, "gitStateValidator");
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

    try {
      Path currentDir = Path.of("").toAbsolutePath();
      Path repoRoot = repoRootDetector.findRepoRoot(currentDir);
      if (repoRoot == null) {
        System.err.println("Not inside a Git repository.");
        return ExitCodes.GIT_REPOSITORY_ERROR;
      }
      gitStateValidator.validate(repoRoot, branch, commit);
    } catch (GitStateException e) {
      System.err.println(e.getMessage());
      return ExitCodes.GIT_REPOSITORY_ERROR;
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
