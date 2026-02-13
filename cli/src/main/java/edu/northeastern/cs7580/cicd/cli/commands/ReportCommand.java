package edu.northeastern.cs7580.cicd.cli.commands;

import picocli.CommandLine;

/**
 * Implements the {@code report} CLI subcommand for retrieving pipeline execution reports.
 *
 * <p>This command queries the CI/CD system for historical execution data and displays
 * reports for pipelines, stages, and individual jobs. It supports filtering by pipeline
 * name, run number, stage, and job.
 *
 * @see edu.northeastern.cs7580.cicd.cli.commands.RunCommand
 * @see edu.northeastern.cs7580.cicd.cli.commands.VerifyCommand
 */
@CommandLine.Command(
    name = "report",
    description = "Generate execution report",
    mixinStandardHelpOptions = true
)
public class ReportCommand {
}
