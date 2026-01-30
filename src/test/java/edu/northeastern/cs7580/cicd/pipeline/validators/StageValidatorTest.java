package edu.northeastern.cs7580.cicd.pipeline.validators;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatCode;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.entities.PipelineMetadata;
import edu.northeastern.cs7580.cicd.pipeline.validators.StageValidator;

class StageValidatorTest {

  private StageValidator validator;

  private Path testPath;

  @BeforeEach
  void setUp() {
    validator = new StageValidator();
    testPath = Path.of("test.yaml");
  }

  @Test
  void shouldPassWithValidStages() {
    Pipeline pipeline = createPipeline(
        List.of("build", "test"),
        Map.of(
            "job1", createJob("job1", "build"),
            "job2", createJob("job2", "test")
        )
    );

    assertThatCode(() -> validator.validateStages(testPath, pipeline))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldUseDefaultStagesWhenNotSpecified() {
    Pipeline pipeline = createPipeline(
        null,
        Map.of(
            "job1", createJob("job1", "build"),
            "job2", createJob("job2", "test"),
            "job3", createJob("job3", "docs")
        )
    );

    assertThatCode(() -> validator.validateStages(testPath, pipeline))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldFailWhenDuplicateStageNames() {
    Pipeline pipeline = createPipeline(
        List.of("build", "test", "build"),
        Map.of(
            "job1", createJob("job1", "build")
        )
    );

    assertThatThrownBy(() -> validator.validateStages(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Duplicate stage names");
  }

  @Test
  void shouldFailWhenStageHasNoJobs() {
    Pipeline pipeline = createPipeline(
        List.of("build", "test"),
        Map.of(
            "job1", createJob("job1", "build")
        )
    );

    assertThatThrownBy(() -> validator.validateStages(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("has no jobs defined");
  }

  private Pipeline createPipeline(List<String> stages, Map<String, Job> jobs) {
    return Pipeline.builder()
        .pipeline(PipelineMetadata.builder().name("test").build())
        .stages(stages)
        .jobs(jobs)
        .build();
  }

  private Job createJob(String name, String stage) {
    return Job.builder()
        .name(name)
        .stage(stage)
        .image("alpine:latest")
        .script("echo test")
        .build();
  }
}
