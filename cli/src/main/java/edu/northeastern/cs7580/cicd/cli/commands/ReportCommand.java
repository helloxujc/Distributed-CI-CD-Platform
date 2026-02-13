package edu.northeastern.cs7580.cicd.cli.commands;

import picocli.CommandLine;

@CommandLine.Command(
    name = "report",
    description = "Generate execution report",
    mixinStandardHelpOptions = true
)
public class ReportCommand {
}
