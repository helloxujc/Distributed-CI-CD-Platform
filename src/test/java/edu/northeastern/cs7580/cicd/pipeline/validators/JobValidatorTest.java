package edu.northeastern.cs7580.cicd.pipeline.validators;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.entities.PipelineMetadata;
import edu.northeastern.cs7580.cicd.pipeline.validators.JobValidator;


class JobValidatorTest {

  private JobValidator validator;

  private Path testPath;

  @BeforeEach
  void setUp() {
    validator = new JobValidator();
    testPath = Path.of("test.yaml");
  }

  @Test
  void shouldPassWithValidJobs() {
    Pipeline pipeline = createPipeline(
        List.of("build"),
        Map.of(
            "job1", createValidJob("job1", "build")
        )
    );

    assertThatCode(() -> validator.validateJobs(testPath, pipeline))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldFailWhenMissingStage() {
    Job job = Job.builder()
        .name("job1")
        .stage(null)
        .image("alpine:latest")
        .script("echo test")
        .build();

    Pipeline pipeline = createPipeline(
        List.of("build"),
        Map.of("job1", job)
    );

    assertThatThrownBy(() -> validator.validateJobs(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("missing required 'stage'");
  }

  @Test
  void shouldFailWhenMissingImage() {
    Job job = Job.builder()
        .name("job1")
        .stage("build")
        .image(null)
        .script("echo test")
        .build();

    Pipeline pipeline = createPipeline(
        List.of("build"),
        Map.of("job1", job)
    );

    assertThatThrownBy(() -> validator.validateJobs(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("missing required 'image'");
  }

  @Test
  void shouldFailWhenMissingScript() {
    Job job = Job.builder()
        .name("job1")
        .stage("build")
        .image("alpine:latest")
        .script(null)
        .build();

    Pipeline pipeline = createPipeline(
        List.of("build"),
        Map.of("job1", job)
    );

    assertThatThrownBy(() -> validator.validateJobs(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("missing required 'script'");
  }

  @Test
  void shouldFailWhenStageNotDefined() {
    Pipeline pipeline = createPipeline(
        List.of("build"),
        Map.of("job1", createValidJob("job1", "test"))
    );

    assertThatThrownBy(() -> validator.validateJobs(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("assigned to undefined stage");
  }

  @Test
  void shouldAcceptScriptAsString() {
    Job job = Job.builder()
        .name("job1")
        .stage("build")
        .image("alpine:latest")
        .script("echo test")
        .build();

    Pipeline pipeline = createPipeline(
        List.of("build"),
        Map.of("job1", job)
    );

    assertThatCode(() -> validator.validateJobs(testPath, pipeline))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldAcceptScriptAsList() {
    Job job = Job.builder()
        .name("job1")
        .stage("build")
        .image("alpine:latest")
        .script(List.of("echo test1", "echo test2"))
        .build();

    Pipeline pipeline = createPipeline(
        List.of("build"),
        Map.of("job1", job)
    );

    assertThatCode(() -> validator.validateJobs(testPath, pipeline))
        .doesNotThrowAnyException();
  }

  private Pipeline createPipeline(List<String> stages, Map<String, Job> jobs) {
    return Pipeline.builder()
        .pipeline(PipelineMetadata.builder().name("test").build())
        .stages(stages)
        .jobs(jobs)
        .build();
  }

  private Job createValidJob(String name, String stage) {
    return Job.builder()
        .name(name)
        .stage(stage)
        .image("alpine:latest")
        .script("echo test")
        .build();
  }
}
