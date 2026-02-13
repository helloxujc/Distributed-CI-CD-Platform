package edu.northeastern.cs7580.cicd.cli.commands;

import picocli.CommandLine;

/**
 * Implements the {@code run} CLI subcommand for executing CI/CD pipelines.
 *
 * <p>This command executes a pipeline either locally or remotely depending on
 * the system configuration. It supports executing pipelines by name or by
 * specifying a configuration file path.
 *
 * <p>The command accepts options to specify the Git branch and commit to use
 * for the pipeline execution. If not specified, the default branch and latest
 * commit are used.
 *
 * @see edu.northeastern.cs7580.cicd.cli.commands.VerifyCommand
 * @see edu.northeastern.cs7580.cicd.cli.commands.DryrunCommand
 */
@CommandLine.Command(
    name = "run",
    description = "Executing a pipeline",
    mixinStandardHelpOptions = true
)
public class RunCommand {
}
