package edu.northeastern.cs7580.cicd.cli.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.northeastern.cs7580.cicd.cli.core.DefaultPathResolver;
import edu.northeastern.cs7580.cicd.cli.core.ExitCodes;
import edu.northeastern.cs7580.cicd.cli.core.PathPolicy;
import edu.northeastern.cs7580.cicd.cli.core.RepoRootDetector;
import edu.northeastern.cs7580.cicd.pipeline.services.PipelineValidationService;
import edu.northeastern.cs7580.cicd.pipeline.validators.JobValidator;
import edu.northeastern.cs7580.cicd.pipeline.validators.NeedValidator;
import edu.northeastern.cs7580.cicd.pipeline.validators.StageValidator;
import edu.northeastern.cs7580.cicd.pipeline.validators.YamlValidator;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VerifyCommandTest {

  private final PrintStream originalOut = System.out;
  private final PrintStream originalErr = System.err;

  @AfterEach
  void restoreStreams() {
    System.setOut(originalOut);
    System.setErr(originalErr);
  }

  @Test
  void verifyFailsWhenNotRunFromRepoRoot() {
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));

    VerifyCommand cmd =
        new VerifyCommand(
            new DefaultPathResolver(),
            new FakeRepoRootDetector(false),
            new NoOpPathPolicy(),
            newValidationService());

    int exitCode = cmd.call();

    assertEquals(ExitCodes.GIT_REPOSITORY_ERROR, exitCode);
    String stderr = err.toString(StandardCharsets.UTF_8);
    assertTrue(stderr.contains("must be run from the root of a Git repository"), stderr);
    assertTrue(stderr.contains(".git"), stderr);
  }

  @Test
  void verifyUsesDefaultPathAndSucceeds(@TempDir Path tempDir) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
    System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));

    Path yamlFile = tempDir.resolve("pipeline.yaml");
    Files.writeString(yamlFile, validYaml(), StandardCharsets.UTF_8);

    CapturingPathPolicy policy = new CapturingPathPolicy(yamlFile);
    VerifyCommand cmd =
        new VerifyCommand(
            new DefaultPathResolver(),
            new FakeRepoRootDetector(true),
            policy,
            newValidationService());

    int exitCode = cmd.call();

    assertEquals(ExitCodes.OK, exitCode);
    assertEquals(".pipelines/pipeline.yaml", policy.getLastUserInput());

    String stdout = out.toString(StandardCharsets.UTF_8);
    assertTrue(stdout.contains("OK: "), stdout);
    assertTrue(stdout.contains(yamlFile.toAbsolutePath().normalize().toString()), stdout);
  }

  @Test
  void verifyReturnsInvalidArgsWhenPolicyThrows() {
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));

    VerifyCommand cmd =
        new VerifyCommand(
            new DefaultPathResolver(),
            new FakeRepoRootDetector(true),
            new ThrowingPathPolicy("configuration file not found: X"),
            newValidationService());

    int exitCode = cmd.call();

    assertEquals(ExitCodes.INVALID_CLI_ARGUMENTS, exitCode);
    String stderr = err.toString(StandardCharsets.UTF_8);
    assertTrue(stderr.contains("Error: configuration file not found: X"), stderr);
  }

  @Test
  void verifyRejectsAbsolutePathsViaPolicy() {
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));

    VerifyCommand cmd =
        new VerifyCommand(
            new DefaultPathResolver(),
            new FakeRepoRootDetector(true),
            new RejectAbsolutePathPolicy(),
            newValidationService());

    cmd.setRelativePathForTest("/tmp/abs.yaml");
    int exitCode = cmd.call();

    assertEquals(ExitCodes.INVALID_CLI_ARGUMENTS, exitCode);
    String stderr = err.toString(StandardCharsets.UTF_8);
    assertTrue(stderr.contains("absolute paths are not allowed: /tmp/abs.yaml"), stderr);
  }

  @Test
  void verifyReturnsConfigValidationErrorWhenYamlInvalid(@TempDir Path tempDir) throws Exception {
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));

    Path yamlFile = tempDir.resolve("bad.yaml");
    Files.writeString(yamlFile, "pipeline:\n  name: bad\nstages: []\n", StandardCharsets.UTF_8);

    VerifyCommand cmd =
        new VerifyCommand(
            new DefaultPathResolver(),
            new FakeRepoRootDetector(true),
            new CapturingPathPolicy(yamlFile),
            newValidationService());

    cmd.setRelativePathForTest(".pipelines/bad.yaml");
    int exitCode = cmd.call();

    assertEquals(ExitCodes.CONFIG_VALIDATION_ERROR, exitCode);
    String stderr = err.toString(StandardCharsets.UTF_8);
    assertTrue(stderr.contains(yamlFile.toAbsolutePath().normalize().toString()), stderr);
    assertTrue(stderr.contains(": ERROR,"), stderr);
  }

  /**
   * Creates a validation service with the project's validators.
   *
   * @return a {@link PipelineValidationService} instance
   */
  private static PipelineValidationService newValidationService() {
    return new PipelineValidationService(
        new YamlValidator(),
        new StageValidator(),
        new JobValidator(),
        new NeedValidator());
  }

  /**
   * Returns a minimal YAML file that matches the project's current schema and passes validation.
   *
   * @return YAML content
   */
  private static String validYaml() {
    return ""
        + "pipeline:\n"
        + "  name: good-pipeline\n"
        + "stages:\n"
        + "  - build\n"
        + "\n"
        + "J1:\n"
        + "  - stage: build\n"
        + "  - image: alpine:latest\n"
        + "  - script: echo \"hi\"\n";
  }

  /**
   * Fake repo root detector that returns a fixed value.
   */
  private static final class FakeRepoRootDetector extends RepoRootDetector {
    private final boolean isRoot;

    private FakeRepoRootDetector(boolean isRoot) {
      this.isRoot = isRoot;
    }

    @Override
    public boolean isRepoRoot(Path cwd) {
      return isRoot;
    }
  }

  @Test
  void shouldCallValidateDirectoryWhenInputIsDirectory(@TempDir Path tempDir) {
    // Arrange
    DefaultPathResolver resolver = mock(DefaultPathResolver.class);
    RepoRootDetector repoRootDetector = mock(RepoRootDetector.class);
    PathPolicy pathPolicy = mock(PathPolicy.class);
    PipelineValidationService validationService = mock(PipelineValidationService.class);

    when(repoRootDetector.isRepoRoot(any())).thenReturn(true);
    when(resolver.resolve(any())).thenReturn("test-dir");
    when(pathPolicy.parseAndRejectAbsolute(any())).thenReturn(Path.of("test-dir"));
    when(pathPolicy.resolveUnderRepoRoot(any(), any())).thenReturn(tempDir);
    doNothing().when(pathPolicy).enforceUnderPipelines(any(), any());

    VerifyCommand command =
        new VerifyCommand(resolver, repoRootDetector, pathPolicy, validationService);

    command.setRelativePathForTest("test-dir");

    // Act
    command.call();

    // Assert
    verify(validationService, times(1)).validateDirectory(tempDir);
    verify(validationService, never()).validateAndParse(any());
  }

  /**
   * Path policy that performs no validation and resolves under the given repo root.
   */
  private static class NoOpPathPolicy extends PathPolicy {
    @Override
    public Path parseAndRejectAbsolute(String userInput) {
      return Path.of(userInput);
    }

    @Override
    public Path resolveUnderRepoRoot(Path repoRoot, Path userPath) {
      return repoRoot.resolve(userPath).toAbsolutePath().normalize();
    }

    @Override
    public void enforceUnderPipelines(Path repoRoot, Path resolvedPath) {
      // No-op.
    }

    @Override
    public void enforceExistingRegularFile(Path resolvedPath) {
      // No-op.
    }
  }

  /**
   * Path policy that captures the effective user input and resolves to a fixed path.
   */
  private static final class CapturingPathPolicy extends PathPolicy {
    private final Path resolvedPath;
    private String lastUserInput;

    private CapturingPathPolicy(Path resolvedPath) {
      this.resolvedPath = resolvedPath;
    }

    @Override
    public Path parseAndRejectAbsolute(String userInput) {
      this.lastUserInput = userInput;
      return Path.of(userInput);
    }

    @Override
    public Path resolveUnderRepoRoot(Path repoRoot, Path userPath) {
      return resolvedPath.toAbsolutePath().normalize();
    }

    @Override
    public void enforceUnderPipelines(Path repoRoot, Path resolvedPath) {
      // No-op.
    }

    @Override
    public void enforceExistingRegularFile(Path resolvedPath) {
      // No-op (tests control existence as needed).
    }

    private String getLastUserInput() {
      return lastUserInput;
    }
  }

  /**
   * Path policy that always throws an {@link IllegalArgumentException} with a fixed message.
   */
  private static final class ThrowingPathPolicy extends PathPolicy {
    private final String message;

    private ThrowingPathPolicy(String message) {
      this.message = message;
    }

    @Override
    public Path parseAndRejectAbsolute(String userInput) {
      throw new IllegalArgumentException(message);
    }
  }

  /**
   * Path policy that rejects absolute paths and otherwise behaves as a no-op.
   */
  private static class RejectAbsolutePathPolicy extends NoOpPathPolicy {
    @Override
    public Path parseAndRejectAbsolute(String userInput) {
      if (Path.of(userInput).isAbsolute()) {
        throw new IllegalArgumentException("absolute paths are not allowed: " + userInput);
      }
      return super.parseAndRejectAbsolute(userInput);
    }
  }
}


