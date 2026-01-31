package edu.northeastern.cs7580.cicd.cli.commands;

import edu.northeastern.cs7580.cicd.cli.core.DefaultPathResolver;
import edu.northeastern.cs7580.cicd.cli.core.ExitCodes;
import edu.northeastern.cs7580.cicd.cli.core.PathPolicy;
import edu.northeastern.cs7580.cicd.cli.core.RepoRootDetector;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;

/**
 * Verifies the validity of a CI/CD pipeline configuration file.
 *
 * <p>This command parses the repo-relative input path (or uses the default path when omitted).
 * Validation logic is added in later tasks.
 */
@Command(
    name = "verify",
    description = "Validate a pipeline YAML configuration",
    mixinStandardHelpOptions = true
)
public class VerifyCommand implements Callable<Integer> {

  @Parameters(
      index = "0",
      arity = "0..1",
      description = "Repo-relative path to YAML file"
  )
  private String relativePath;

  private final DefaultPathResolver defaultPathResolver;
  private final RepoRootDetector repoRootDetector;
  private final PathPolicy pathPolicy;

  /**
   * Creates a new verify command with default dependencies.
   */
  public VerifyCommand() {
    this(new DefaultPathResolver(), new RepoRootDetector(), new PathPolicy());
  }

  /**
   * Creates a new verify command with injected dependencies.
   *
   * @param defaultPathResolver resolver used when no input path is provided
   * @param repoRootDetector detector used to ensure execution from the Git repository root
   * @param pathPolicy policy used to enforce path validation rules
   */
  public VerifyCommand(
      DefaultPathResolver defaultPathResolver,
      RepoRootDetector repoRootDetector,
      PathPolicy pathPolicy) {
    this.defaultPathResolver = defaultPathResolver;
    this.repoRootDetector = repoRootDetector;
    this.pathPolicy = pathPolicy;
  }

  /**
   * Executes the verify subcommand.
   *
   * <p>This implementation enforces that the CLI is executed from the root of a Git repository
   * (the current working directory must contain a {@code .git/} directory).
   *
   * @return the process exit code
   */
  @Override
  public Integer call() {
    Path cwd = Paths.get("").toAbsolutePath().normalize();
    if (!repoRootDetector.isRepoRoot(cwd)) {
      System.err.println(
          "Error: cicd must be run from the root of a Git repository (missing .git/)");
      return ExitCodes.GIT_REPOSITORY_ERROR;
    }

    String pathToVerify = defaultPathResolver.resolve(relativePath);

    Path input;
    Path resolved;
    try {
      input = pathPolicy.parseAndRejectAbsolute(pathToVerify);
      resolved = pathPolicy.resolveUnderRepoRoot(cwd, input);
      pathPolicy.enforceUnderPipelines(cwd, resolved);
      pathPolicy.enforceExistingRegularFile(resolved);
    } catch (IllegalArgumentException ex) {
      System.err.println("Error: " + ex.getMessage());
      return ExitCodes.INVALID_CLI_ARGUMENTS;
    }

    System.out.println("OK (placeholder): " + resolved);
    return ExitCodes.OK;
  }
}
