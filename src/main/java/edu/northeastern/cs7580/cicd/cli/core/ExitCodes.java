package edu.northeastern.cs7580.cicd.cli.core;

/**
 * Exit codes returned by the CLI commands.
 *
 * <p>Exit codes allow CI/CD systems and scripts to determine success or failure.
 */
public final class ExitCodes {

  /**
   * Success.
   */
  public static final int OK = 0;

  /**
   * Configuration validation error.
   */
  public static final int CONFIG_VALIDATION_ERROR = 1;

  /**
   * Runtime execution error.
   */
  public static final int RUNTIME_EXECUTION_ERROR = 2;

  /**
   * Git repository error.
   */
  public static final int GIT_REPOSITORY_ERROR = 3;

  /**
   * Docker error.
   */
  public static final int DOCKER_ERROR = 4;

  /**
   * Database error.
   */
  public static final int DATABASE_ERROR = 5;

  /**
   * Invalid CLI arguments.
   */
  public static final int INVALID_CLI_ARGUMENTS = 10;

  private ExitCodes() {
    // Prevent instantiation.
  }
}
