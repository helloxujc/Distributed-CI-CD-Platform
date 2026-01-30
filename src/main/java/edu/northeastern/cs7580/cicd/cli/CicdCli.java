package edu.northeastern.cs7580.cicd.cli;

import edu.northeastern.cs7580.cicd.cli.commands.VerifyCommand;
import picocli.CommandLine;
import picocli.CommandLine.Command;

/**
 * Root entry point for the Custom CI/CD command line interface.
 *
 * <p>This class defines the top-level {@code cicd} command and registers all
 * supported subcommands. It is responsible only for command routing and delegating execution to
 * subcommands.
 */
@Command(
    name = "cicd",
    description = "Custom CI/CD command line tool",
    mixinStandardHelpOptions = true,
    subcommands = {
        VerifyCommand.class
    }
)
public class CicdCli {

  /**
   * Creates a new CLI entry point.
   *
   * <p>This constructor is intentionally empty.
   */
  public CicdCli() {
    // Default constructor.
  }

  /**
   * Application entry point.
   *
   * <p>Delegates command-line argument parsing and execution to Picocli and
   * exits with the returned status code so that CI/CD systems can correctly determine success or
   * failure.
   *
   * @param args command-line arguments passed to the CLI
   */
  public static void main(String[] args) {
    int exitCode = new CommandLine(new CicdCli()).execute(args);
    System.exit(exitCode);
  }
}
