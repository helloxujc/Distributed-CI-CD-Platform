package edu.northeastern.cs7580.cicd.pipeline.validators;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.entities.PipelineMetadata;
import edu.northeastern.cs7580.cicd.pipeline.validators.NeedValidator;


class NeedValidatorTest {

  private NeedValidator validator;

  private Path testPath;

  @BeforeEach
  void setUp() {
    validator = new NeedValidator();
    testPath = Path.of("test.yaml");
  }

  @Test
  void shouldPassWhenNoNeeds() {
    Pipeline pipeline = createPipeline(
        List.of("test"),
        Map.of(
            "job1", createJob("job1", "test", null)
        )
    );

    assertThatCode(() -> validator.validateNeeds(testPath, pipeline))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldPassWhenValidNeeds() {
    Pipeline pipeline = createPipeline(
        List.of("test"),
        Map.of(
            "job1", createJob("job1", "test", null),
            "job2", createJob("job2", "test", List.of("job1"))
        )
    );

    assertThatCode(() -> validator.validateNeeds(testPath, pipeline))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldFailWhenNeededJobDoesNotExist() {
    Pipeline pipeline = createPipeline(
        List.of("test"),
        Map.of(
            "job1", createJob("job1", "test", List.of("job2"))
        )
    );

    assertThatThrownBy(() -> validator.validateNeeds(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("needs undefined job 'job2'");
  }

  @Test
  void shouldFailWhenNeededJobInDifferentStage() {
    Pipeline pipeline = createPipeline(
        List.of("build", "test"),
        Map.of(
            "job1", createJob("job1", "build", null),
            "job2", createJob("job2", "test", List.of("job1"))
        )
    );

    assertThatThrownBy(() -> validator.validateNeeds(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("from different stage");
  }

  @Test
  void shouldFailWhenEmptyNeeds() {
    Pipeline pipeline = createPipeline(
        List.of("test"),
        Map.of(
            "job1", createJob("job1", "test", List.of())
        )
    );

    assertThatThrownBy(() -> validator.validateNeeds(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("needs must be non-empty list");
  }

  @Test
  void shouldFailOnSimpleCircularDependency() {
    Pipeline pipeline = createPipeline(
        List.of("test"),
        Map.of(
            "job1", createJob("job1", "test", List.of("job2")),
            "job2", createJob("job2", "test", List.of("job1"))
        )
    );

    assertThatThrownBy(() -> validator.validateNeeds(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Circular dependency detected")
        .hasMessageContaining("job1")
        .hasMessageContaining("job2");
  }

  @Test
  void shouldFailOnComplexCircularDependency() {
    Pipeline pipeline = createPipeline(
        List.of("test"),
        Map.of(
            "job1", createJob("job1", "test", List.of("job3")),
            "job2", createJob("job2", "test", List.of("job1")),
            "job3", createJob("job3", "test", List.of("job2"))
        )
    );

    assertThatThrownBy(() -> validator.validateNeeds(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Circular dependency detected")
        .satisfies(e -> {
          String message = e.getMessage();
          assertThat(message).contains("job1");
          assertThat(message).contains("job2");
          assertThat(message).contains("job3");
        });
  }

  @Test
  void shouldPassOnDiamondDependency() {
    Pipeline pipeline = createPipeline(
        List.of("test"),
        Map.of(
            "job1", createJob("job1", "test", null),
            "job2", createJob("job2", "test", List.of("job1")),
            "job3", createJob("job3", "test", List.of("job1")),
            "job4", createJob("job4", "test", List.of("job2", "job3"))
        )
    );

    assertThatCode(() -> validator.validateNeeds(testPath, pipeline))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldPassOnLinearDependencyChain() {
    Pipeline pipeline = createPipeline(
        List.of("test"),
        Map.of(
            "job1", createJob("job1", "test", null),
            "job2", createJob("job2", "test", List.of("job1")),
            "job3", createJob("job3", "test", List.of("job2")),
            "job4", createJob("job4", "test", List.of("job3"))
        )
    );

    assertThatCode(() -> validator.validateNeeds(testPath, pipeline))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldFailOnSelfDependency() {
    Pipeline pipeline = createPipeline(
        List.of("test"),
        Map.of(
            "job1", createJob("job1", "test", List.of("job1"))
        )
    );

    assertThatThrownBy(() -> validator.validateNeeds(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Circular dependency detected")
        .hasMessageContaining("job1");
  }

  @Test
  void shouldDetectCycleInMultipleStages() {
    Pipeline pipeline = createPipeline(
        List.of("build", "test"),
        Map.of(
            "build1", createJob("build1", "build", null),
            "test1", createJob("test1", "test", List.of("test2")),
            "test2", createJob("test2", "test", List.of("test1"))
        )
    );

    assertThatThrownBy(() -> validator.validateNeeds(testPath, pipeline))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Circular dependency detected in stage 'test'");
  }

  private Pipeline createPipeline(List<String> stages, Map<String, Job> jobs) {
    return Pipeline.builder()
        .pipeline(PipelineMetadata.builder().name("test").build())
        .stages(stages)
        .jobs(jobs)
        .build();
  }

  private Job createJob(String name, String stage, List<String> needs) {
    return Job.builder()
        .name(name)
        .stage(stage)
        .image("alpine:latest")
        .script("echo test")
        .needs(needs)
        .build();
  }
}
