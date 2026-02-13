package edu.northeastern.cs7580.cicd.cli.commands;

import picocli.CommandLine;

@CommandLine.Command(
    name = "run",
    description = "Executing a pipeline",
    mixinStandardHelpOptions = true
)
public class RunCommand {
}
