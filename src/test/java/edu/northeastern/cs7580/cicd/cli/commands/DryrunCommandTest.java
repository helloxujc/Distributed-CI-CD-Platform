package edu.northeastern.cs7580.cicd.cli.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import edu.northeastern.cs7580.cicd.cli.formatter.DryrunFormatter;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipelinelib.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Pipeline;
import edu.northeastern.cs7580.cicd.pipelinelib.model.PipelineMetadata;
import edu.northeastern.cs7580.cicd.pipelinelib.model.StageExecution;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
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
    // Mock PipelineService to throw validation exception
    PipelineService service = mock(PipelineService.class);
    when(service.validatePipeline(any(Path.class)))
        .thenThrow(new ValidationException(".pipelines/missing.yaml:0:0: ERROR, fake"));

    DryrunFormatter formatter = (pipeline, plan) -> "";

    DryrunCommand cmd = new DryrunCommand(service, formatter);

    int code = new CommandLine(cmd).execute(".pipelines/missing.yaml");

    assertEquals(1, code);
    assertTrue(errBuffer.toString(StandardCharsets.UTF_8).contains("ERROR"));
  }

  @Test
  void executeReturnsZeroAndPrintsFormattedOutputWhenValidationSucceeds() {
    // Create fake pipeline and execution plan
    Pipeline pipeline = Pipeline.builder()
        .pipeline(PipelineMetadata.builder().name("test").description("").build())
        .stages(List.of("build"))
        .jobs(new HashMap<>())
        .build();

    Job job = Job.builder()
        .name("compile")
        .stage("build")
        .image("gradle:8.12-jdk21")
        .script(List.of("./gradlew classes"))
        .build();

    StageExecution stage = StageExecution.builder()
        .stageName("build")
        .jobs(List.of(job))
        .build();

    ExecutionPlan plan = ExecutionPlan.builder()
        .stages(List.of(stage))
        .jobDependencies(Map.of("compile", List.of()))
        .build();

    // Mock PipelineService to return fake data
    PipelineService service = mock(PipelineService.class);
    when(service.validatePipeline(any(Path.class))).thenReturn(pipeline);
    when(service.createExecutionPlan(any(Path.class))).thenReturn(plan);

    DryrunFormatter formatter = (p, pl) -> "build:\n";

    DryrunCommand cmd = new DryrunCommand(service, formatter);

    int code = new CommandLine(cmd).execute(".pipelines/min.yaml");

    assertEquals(0, code);
    assertEquals(
        "OK: dryrun validation succeeded\nbuild:\n",
        outBuffer.toString(StandardCharsets.UTF_8)
    );
  }
}