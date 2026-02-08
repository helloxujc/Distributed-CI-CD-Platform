package edu.northeastern.cs7580.cicd.cli.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.builder.ExecutionPlanBuilder;
import edu.northeastern.cs7580.cicd.pipeline.dryrun.DryrunFormatter;
import edu.northeastern.cs7580.cicd.pipeline.entities.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.entities.StageExecution;
import edu.northeastern.cs7580.cicd.pipeline.services.PipelineValidationService;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
    ExecutionPlanBuilder planBuilder = new FakePlanBuilder();
    DryrunFormatter formatter = (pipeline, plan) -> "";

    DryrunCommand cmd = new DryrunCommand(service, planBuilder, formatter);

    int code = new CommandLine(cmd).execute(".pipelines/missing.yaml");

    assertEquals(1, code);
    assertTrue(errBuffer.toString(StandardCharsets.UTF_8).contains("ERROR"));
  }

  @Test
  void executeReturnsZeroAndPrintsFormattedOutputWhenValidationSucceeds() {
    PipelineValidationService service = new FakeValidationService(false);
    ExecutionPlanBuilder planBuilder = new FakePlanBuilder();
    DryrunFormatter formatter = (pipeline, plan) -> "build:\n";

    DryrunCommand cmd = new DryrunCommand(service, planBuilder, formatter);

    int code = new CommandLine(cmd).execute(".pipelines/min.yaml");

    assertEquals(0, code);
    assertEquals(
        "OK: dryrun validation succeeded\nbuild:\n",
        outBuffer.toString(StandardCharsets.UTF_8)
    );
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

  /**
   * Fake implementation of {@link ExecutionPlanBuilder} used for unit testing.
   *
   * <p>This test double bypasses real dependency resolution and always returns
   * a deterministic execution plan containing a single stage with a single job.
   * It allows {@link DryrunCommand} tests to focus on CLI behavior and output
   * formatting without relying on the full execution planning logic.
   */
  private static final class FakePlanBuilder extends ExecutionPlanBuilder {

    /**
     * Builds a fixed execution plan for testing purposes.
     *
     * <p>The returned plan always contains one stage named {@code build} with one
     * job named {@code compile}, including a minimal job configuration. The
     * {@code pipeline} argument is ignored.
     *
     * @param pipeline validated pipeline model (unused)
     * @return deterministic execution plan for tests
     */
    @Override
    public ExecutionPlan build(Pipeline pipeline) {
      Job job = Job.builder()
          .name("compile")
          .image("gradle:8.12-jdk21")
          .script(List.of("./gradlew classes"))
          .build();

      StageExecution stage = StageExecution.builder()
          .stageName("build")
          .jobs(List.of(job))
          .build();

      return ExecutionPlan.builder()
          .stages(List.of(stage))
          .build();
    }
  }
}



