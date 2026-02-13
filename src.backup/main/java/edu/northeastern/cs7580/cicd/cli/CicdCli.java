package edu.northeastern.cs7580.cicd.cli;

import edu.northeastern.cs7580.cicd.cli.commands.DryrunCommand;
import edu.northeastern.cs7580.cicd.cli.commands.VerifyCommand;
import picocli.CommandLine;
import picocli.CommandLine.Command;

/**
 * Defines the root entry point for the Custom CI/CD command line interface.
 *
 * <p>This class declares the top-level {@code cicd} command and registers all
 * supported subcommands using Picocli. It serves as the central routing
 * component that delegates execution to the appropriate subcommand based on
 * user input.
 *
 * <p>The {@code CicdCli} class does not implement any business logic or
 * validation itself. Its responsibilities are limited to:
 * <ul>
 *   <li>Defining the CLI command name and global options.</li>
 *   <li>Registering available subcommands.</li>
 *   <li>Delegating argument parsing and command execution to Picocli.</li>
 * </ul>
 *
 * <p>The process exit code returned by the executed subcommand is propagated
 * directly to the operating system to allow external tools and CI systems to
 * reliably detect success or failure.
 *
 * @implNote This class is intentionally minimal and acts purely as a
 *     composition and bootstrap point for the CLI. All functional behavior
 *     is implemented in subcommand classes.
 */
@Command(
    name = "cicd",
    description = "Custom CI/CD command line tool",
    mixinStandardHelpOptions = true,
    subcommands = {
        VerifyCommand.class,
        DryrunCommand.class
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
