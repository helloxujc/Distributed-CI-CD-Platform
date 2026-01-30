package edu.northeastern.cs7580.cicd.cli.commands;

import edu.northeastern.cs7580.cicd.cli.core.DefaultPathResolver;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;

/**
 * Verifies the validity of a CI/CD pipeline configuration file.
 *
 * <p>This command parses the repo-relative input path (or uses the default path when
 * omitted). Validation logic is added in later tasks.
 */
@Command(
    name = "verify",
    description = "Validate a pipeline YAML configuration",
    mixinStandardHelpOptions = true
)
public class VerifyCommand implements Runnable {

  @Parameters(
      index = "0",
      arity = "0..1",
      description = "Repo-relative path to YAML file"
  )
  private String relativePath;

  private final DefaultPathResolver defaultPathResolver;

  /**
   * Creates a new verify command with default dependencies.
   */
  public VerifyCommand() {
    this(new DefaultPathResolver());
  }

  /**
   * Creates a new verify command with injected dependencies.
   *
   * @param defaultPathResolver resolver used when no input path is provided
   */
  public VerifyCommand(DefaultPathResolver defaultPathResolver) {
    this.defaultPathResolver = defaultPathResolver;
  }

  /**
   * Runs the verify subcommand.
   *
   * <p>This implementation resolves the input path and prints a placeholder result.
   * Later tasks add repository root checks, path policy enforcement, YAML parsing, and structured
   * error reporting.
   */
  @Override
  public void run() {
    String pathToVerify = defaultPathResolver.resolve(relativePath);
    System.out.println("OK (placeholder): " + pathToVerify);
  }
}
