package edu.northeastern.cs7580.cicd.cli.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import edu.northeastern.cs7580.cicd.cli.clients.PipelineExecutionClient;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunRequestDto;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunResponseDto;
import edu.northeastern.cs7580.cicd.cli.cores.ExitCodes;
import edu.northeastern.cs7580.cicd.cli.cores.GitStateValidator;
import edu.northeastern.cs7580.cicd.cli.cores.RepoRootDetector;
import java.lang.reflect.Field;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

class RunCommandHttpTest {

  @Test
  void run_success_returnsOk() throws Exception {
    FakeExecutionClient fakeClient = new FakeExecutionClient();
    fakeClient.nextResponse = createResponse(7L, "RUNNING", "ok");

    RunCommand cmd = createCommand(fakeClient);
    CommandLine line = new CommandLine(cmd);

    int exitCode = line.execute("--name", "default");
    assertEquals(ExitCodes.OK, exitCode);

    RunRequestDto sent = fakeClient.lastRequest;
    assertNotNull(sent);
    assertEquals("default", getField(sent, "name", String.class));
    assertEquals("main", getField(sent, "gitBranch", String.class));
    assertEquals("latest", getField(sent, "gitCommit", String.class));
  }

  @Test
  void run_httpFailure_returnsRuntimeExecutionError() {
    FakeExecutionClient fakeClient = new FakeExecutionClient();
    fakeClient.throwOnExecute = new RuntimeException("boom");

    RunCommand cmd = createCommand(fakeClient);
    CommandLine line = new CommandLine(cmd);

    int exitCode = line.execute("--name", "default");
    assertEquals(ExitCodes.RUNTIME_EXECUTION_ERROR, exitCode);
  }

  @Test
  void run_missingNameAndFile_returnsInvalidCliArguments() {
    FakeExecutionClient fakeClient = new FakeExecutionClient();
    RunCommand cmd = createCommand(fakeClient);
    CommandLine line = new CommandLine(cmd);

    int exitCode = line.execute();
    assertEquals(ExitCodes.INVALID_CLI_ARGUMENTS, exitCode);
  }

  @Test
  void run_withFile_sendsFilePathToRequest() throws Exception {
    FakeExecutionClient fakeClient = new FakeExecutionClient();
    fakeClient.nextResponse = createResponse(10L, "RUNNING", "ok");

    RunCommand cmd = createCommand(fakeClient);
    CommandLine line = new CommandLine(cmd);

    int exitCode = line.execute("--file", ".pipelines/release.yaml");
    assertEquals(ExitCodes.OK, exitCode);

    RunRequestDto sent = fakeClient.lastRequest;
    assertNotNull(sent);

    assertEquals(".pipelines/release.yaml", getField(sent, "file", String.class));
    assertEquals("main", getField(sent, "gitBranch", String.class));
    assertEquals("latest", getField(sent, "gitCommit", String.class));
  }

  /**
   * Creates a {@link RunCommand} with Git validation bypassed.
   *
   * @param client execution client to inject
   * @return configured run command
   */
  private static RunCommand createCommand(PipelineExecutionClient client) {
    RepoRootDetector fixedRepoRootDetector = new FixedRepoRootDetector(Path.of("."));
    GitStateValidator noOpValidator = new NoOpGitStateValidator();
    return new RunCommand(client, fixedRepoRootDetector, noOpValidator);
  }

  private static RunResponseDto createResponse(long runId, String status, String message)
      throws Exception {
    RunResponseDto resp = new RunResponseDto();
    setField(resp, "runId", runId);
    setField(resp, "status", status);
    setField(resp, "message", message);
    return resp;
  }

  private static final class FakeExecutionClient implements PipelineExecutionClient {
    private RunRequestDto lastRequest;
    private RunResponseDto nextResponse;
    private RuntimeException throwOnExecute;

    @Override
    public RunResponseDto executePipeline(RunRequestDto request) {
      this.lastRequest = request;
      if (throwOnExecute != null) {
        throw throwOnExecute;
      }
      return nextResponse;
    }
  }

  /**
   * Implements a repository root detector that always returns a fixed path.
   */
  private static final class FixedRepoRootDetector extends RepoRootDetector {

    private final Path repoRoot;

    /**
     * Creates a detector that always returns the given repository root.
     *
     * @param repoRoot repository root
     */
    private FixedRepoRootDetector(Path repoRoot) {
      this.repoRoot = repoRoot;
    }

    @Override
    public Path findRepoRoot(Path start) {
      return repoRoot;
    }
  }

  /**
   * Implements a Git state validator that always passes.
   */
  private static final class NoOpGitStateValidator implements GitStateValidator {

    @Override
    public void validate(Path repoRoot, String requestedBranch, String requestedCommit) {
      // No-op for HTTP path tests.
    }
  }

  private static <T> T getField(Object target, String fieldName, Class<T> type) throws Exception {
    Field f = target.getClass().getDeclaredField(fieldName);
    f.setAccessible(true);
    return type.cast(f.get(target));
  }

  private static void setField(Object target, String fieldName, Object value) throws Exception {
    Field f = target.getClass().getDeclaredField(fieldName);
    f.setAccessible(true);
    f.set(target, value);
  }
}
