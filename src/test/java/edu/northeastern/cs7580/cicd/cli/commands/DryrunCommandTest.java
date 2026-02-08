package edu.northeastern.cs7580.cicd.cli.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.dryrun.DryrunFormatter;
import edu.northeastern.cs7580.cicd.pipeline.dryrun.ExecutionOrderBuilder;
import edu.northeastern.cs7580.cicd.pipeline.dryrun.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.services.PipelineValidationService;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

/**
 * Unit tests for {@link DryrunCommand} using Picocli argument injection.
 */
class DryrunCommandTest {

  private PrintStream originalOut;
  private PrintStream originalErr;
  private ByteArrayOutputStream outBuffer;
  private ByteArrayOutputStream errBuffer;

  @BeforeEach
  void setUpStreams() {
    originalOut = System.out;
    originalErr = System.err;
    outBuffer = new ByteArrayOutputStream();
    errBuffer = new ByteArrayOutputStream();
    System.setOut(new PrintStream(outBuffer, true, StandardCharsets.UTF_8));
    System.setErr(new PrintStream(errBuffer, true, StandardCharsets.UTF_8));
  }

  @AfterEach
  void restoreStreams() {
    System.setOut(originalOut);
    System.setErr(originalErr);
  }

  @Test
  void executeReturnsOneAndPrintsErrorWhenValidationFails() {
    PipelineValidationService service = new FakeValidationService(true);
    ExecutionOrderBuilder orderBuilder = pipeline -> new ExecutionPlan(List.of(), Map.of());
    DryrunFormatter formatter = (pipeline, plan) -> "";

    DryrunCommand cmd = new DryrunCommand(service, orderBuilder, formatter);

    int code = new CommandLine(cmd).execute(".pipelines/missing.yaml");

    assertEquals(1, code);
    assertTrue(errBuffer.toString(StandardCharsets.UTF_8).contains("ERROR"));
  }

  @Test
  void executeReturnsZeroAndPrintsFormattedOutputWhenValidationSucceeds() {
    PipelineValidationService service = new FakeValidationService(false);
    ExecutionOrderBuilder orderBuilder = pipeline -> new ExecutionPlan(List.of("build"), Map.of());
    DryrunFormatter formatter = (pipeline, plan) -> "build:\n";

    DryrunCommand cmd = new DryrunCommand(service, orderBuilder, formatter);

    int code = new CommandLine(cmd).execute(".pipelines/min.yaml");

    assertEquals(0, code);
    assertEquals("build:\n", outBuffer.toString(StandardCharsets.UTF_8));
  }

  /**
   * Fake validation service that can be configured to throw.
   */
  private static final class FakeValidationService extends PipelineValidationService {

    private final boolean shouldThrow;

    /**
     * Creates a fake service.
     *
     * @param shouldThrow whether validation should throw
     */
    private FakeValidationService(boolean shouldThrow) {
      super(null, null, null, null);
      this.shouldThrow = shouldThrow;
    }

    @Override
    public Pipeline validateAndParse(Path filePath) {
      if (shouldThrow) {
        throw new ValidationException(filePath + ":0:0: ERROR, fake");
      }
      return Pipeline.builder().jobs(Map.of()).stages(List.of("build")).build();
    }
  }
}




