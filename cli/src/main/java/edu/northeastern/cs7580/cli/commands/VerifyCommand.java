package edu.northeastern.cs7580.cli.commands;

import edu.northeastern.cs7580.cicd.cli.core.DefaultPathResolver;
import edu.northeastern.cs7580.cicd.cli.core.ExitCodes;
import edu.northeastern.cs7580.cicd.cli.core.PathPolicy;
import edu.northeastern.cs7580.cicd.cli.core.RepoRootDetector;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineServiceFactory;
import edu.northeastern.cs7580.cicd.pipelinelib.exceptions.ValidationException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;

/**
 * Implements the {@code verify} CLI subcommand for validating CI/CD pipeline
 * configuration files.
 *
 * <p>This command is responsible for validating the invocation context and
 * input path before any semantic pipeline validation is performed. It ensures
 * that the CLI is executed from the root of a Git repository and that the
 * provided configuration path complies with repository and project layout
 * constraints.
 *
 * <p>The {@code VerifyCommand} enforces the following rules:
 * <ul>
 *   <li>The current working directory must be the root of a Git repository
 *       (i.e., contain a {@code .git/} directory).</li>
 *   <li>The input path must be repo-relative; absolute paths are rejected.</li>
 *   <li>The resolved path must be located under the {@code .pipelines/}
 *       directory at the repository root.</li>
 *   <li>The resolved path must exist and be located under the {@code .pipelines/}
 *     directory. It may refer to either a single YAML file or a directory
 *     containing multiple pipeline configuration files.</li>
 * </ul>
 *
 * <p>Pipeline semantic validation is delegated to {@link PipelineService}
 * from the pipeline library.
 */
@Command(
    name = "verify",
    description = "Validate a pipeline YAML configuration",
    mixinStandardHelpOptions = true
)
public class VerifyCommand implements Callable<Integer> {

  private final DefaultPathResolver defaultPathResolver;
  private final RepoRootDetector repoRootDetector;
  private final PathPolicy pathPolicy;
  private final PipelineService pipelineService;

  @Parameters(
      index = "0",
      arity = "0..1",
      description = "Repo-relative path to YAML file or directory"
  )
  private String relativePath;

  /**
   * Creates a new verify command with default dependencies.
   */
  public VerifyCommand() {
    this(
        new DefaultPathResolver(),
        new RepoRootDetector(),
        new PathPolicy(),
        PipelineServiceFactory.create()  // ← 使用 library 的 factory
    );
  }

  /**
   * Creates a new verify command with injected dependencies.
   *
   * @param defaultPathResolver resolver used when no input path is provided
   * @param repoRootDetector detector used to ensure execution from the Git repository root
   * @param pathPolicy policy used to enforce path validation rules
   * @param pipelineService service from pipeline library for validation
   */
  public VerifyCommand(
      DefaultPathResolver defaultPathResolver,
      RepoRootDetector repoRootDetector,
      PathPolicy pathPolicy,
      PipelineService pipelineService) {
    this.defaultPathResolver = defaultPathResolver;
    this.repoRootDetector = repoRootDetector;
    this.pathPolicy = pathPolicy;
    this.pipelineService = pipelineService;
  }

  /**
   * Executes the verify subcommand.
   *
   * <p>This implementation enforces execution from the Git repository root,
   * validates the input path, and supports both single-file and directory
   * validation using the pipeline library.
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

      if (Files.isDirectory(resolved)) {
        // Validate directory using pipeline library
        pipelineService.validateDirectory(resolved);
      } else {
        // Validate single file using pipeline library
        pathPolicy.enforceExistingRegularFile(resolved);
        pipelineService.validatePipeline(resolved);
      }

    } catch (IllegalArgumentException ex) {
      System.err.println("Error: " + ex.getMessage());
      return ExitCodes.INVALID_CLI_ARGUMENTS;
    } catch (ValidationException ex) {
      System.err.println(ex.getMessage());
      return ExitCodes.CONFIG_VALIDATION_ERROR;
    }

    System.out.println("OK: " + resolved);
    return ExitCodes.OK;
  }

  /**
   * Sets the relative path for tests.
   *
   * @param relativePath repo-relative path argument to simulate CLI input
   */
  void setRelativePathForTest(String relativePath) {
    this.relativePath = relativePath;
  }
}