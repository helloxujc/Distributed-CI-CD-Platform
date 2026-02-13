package edu.northeastern.cs7580.cicd.cli.commands;

import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineServiceFactory;
import edu.northeastern.cs7580.cicd.pipelinelib.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import edu.northeastern.cs7580.cicd.pipelinelib.model.StageExecution;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;

/**
 * Implements the {@code dryrun} CLI subcommand for validating CI/CD pipeline
 * configuration files and previewing their execution order.
 *
 * <p>This command validates the specified pipeline configuration file and
 * generates a dry-run execution plan without executing any jobs or stages.
 * The output shows the execution order in YAML format.
 *
 * <p>Pipeline validation and execution plan generation are delegated to
 * {@link PipelineService} from the pipeline library.
 */
@Command(
    name = "dryrun",
    description = "Validate a pipeline file and print the execution order as YAML",
    mixinStandardHelpOptions = true
)
public class DryrunCommand implements Callable<Integer> {

  @Parameters(index = "0", description = "Path to a pipeline YAML file, relative to the repo root")
  private String filePath;

  private final PipelineService pipelineService;

  /**
   * Creates a new {@code DryrunCommand} with default pipeline service.
   */
  public DryrunCommand() {
    this(PipelineServiceFactory.create());  // ← 使用 library 的 factory
  }

  /**
   * Creates a new {@code DryrunCommand} with custom pipeline service.
   *
   * @param pipelineService pipeline service from library
   */
  public DryrunCommand(PipelineService pipelineService) {
    this.pipelineService = pipelineService;
  }

  /**
   * Executes the {@code dryrun} command.
   *
   * <p>This method validates and parses the pipeline configuration file,
   * creates an execution plan, and prints a YAML-style preview of the
   * execution plan to standard output.
   *
   * @return {@code 0} if validation and formatting succeed; {@code 1} if validation fails
   */
  @Override
  public Integer call() {
    try {
      // Validate and create execution plan using pipeline library
      ExecutionPlan plan = pipelineService.createExecutionPlan(Path.of(filePath));

      System.out.println("OK: dryrun validation succeeded");

      // Format and print the execution plan
      String formattedPlan = formatExecutionPlan(plan);
      System.out.print(formattedPlan);

      return 0;

    } catch (ValidationException e) {
      System.err.println(e.getMessage());
      return 1;
    }
  }

  /**
   * Formats the execution plan as YAML.
   *
   * <p>This formats the plan in a simple YAML-style format showing
   * stages and their jobs in execution order.
   *
   * @param plan the execution plan to format
   * @return YAML-formatted string
   */
  private String formatExecutionPlan(ExecutionPlan plan) {
    StringBuilder output = new StringBuilder();

    for (StageExecution stage : plan.getStages()) {
      // Stage name
      output.append(stage.getStageName()).append(":\n");

      // Jobs in this stage
      for (Job job : stage.getJobs()) {
        output.append("    ").append(job.getName()).append(":\n");

        // Image
        if (job.getImage() != null && !job.getImage().isBlank()) {
          output.append("        image: ").append(job.getImage()).append("\n");
        }

        // Script
        List<String> scriptCommands = job.getScriptCommands();
        if (!scriptCommands.isEmpty()) {
          output.append("        script:\n");
          for (String command : scriptCommands) {
            output.append("            - ").append(command).append("\n");
          }
        }

        // Needs
        List<String> needs = job.getNeeds();
        if (needs != null && !needs.isEmpty()) {
          output.append("        needs:\n");
          for (String need : needs) {
            output.append("            - ").append(need).append("\n");
          }
        }
      }
    }

    return output.toString();
  }

  /**
   * Returns the file path argument.
   *
   * @return file path provided by the user
   */
  public String getFilePath() {
    return filePath;
  }
}