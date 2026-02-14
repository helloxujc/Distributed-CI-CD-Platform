package edu.northeastern.cs7580.cicd.cli.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.northeastern.cs7580.cicd.cli.clients.PipelineExecutionClient;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunRequestDto;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunResponseDto;
import edu.northeastern.cs7580.cicd.cli.cores.ExitCodes;
import java.lang.reflect.Field;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import picocli.CommandLine;

class RunCommandTest {

  @Test
  void defaultConstructor_shouldCreateInstance() {
    RunCommand command = new RunCommand();
    assertNotNull(command);
  }

  @Test
  void constructor_shouldThrow_whenExecutionClientIsNull() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new RunCommand(null));
  }

  @Test
  void parse_runByName_appliesDefaults() throws Exception {
    RunCommand cmd = new RunCommand(new NoOpExecutionClient());
    CommandLine line = new CommandLine(cmd);

    line.parseArgs("--name", "default");

    assertEquals("default", getField(cmd, "name", String.class));
    assertEquals("main", getField(cmd, "branch", String.class));
    assertEquals("latest", getField(cmd, "commit", String.class));
  }

  @Test
  void parse_runByFile_parsesPath() throws Exception {
    RunCommand cmd = new RunCommand(new NoOpExecutionClient());
    CommandLine line = new CommandLine(cmd);

    line.parseArgs("--file", ".pipelines/a.yaml");

    Path parsed = getField(cmd, "file", Path.class);
    assertNotNull(parsed);
    assertTrue(parsed.toString().endsWith(".pipelines/a.yaml"));
    assertEquals("main", getField(cmd, "branch", String.class));
    assertEquals("latest", getField(cmd, "commit", String.class));
  }

  private static <T> T getField(Object target, String fieldName, Class<T> type) throws Exception {
    Field f = target.getClass().getDeclaredField(fieldName);
    f.setAccessible(true);
    return type.cast(f.get(target));
  }

  /**
   * No-op client to avoid real HTTP calls in parsing tests.
   */
  private static final class NoOpExecutionClient implements PipelineExecutionClient {

    @Override
    public edu.northeastern.cs7580.cicd.cli.clients.dtos.RunResponseDto executePipeline(
        edu.northeastern.cs7580.cicd.cli.clients.dtos.RunRequestDto request) {
      throw new UnsupportedOperationException("Not used by parsing tests");
    }
  }
}
