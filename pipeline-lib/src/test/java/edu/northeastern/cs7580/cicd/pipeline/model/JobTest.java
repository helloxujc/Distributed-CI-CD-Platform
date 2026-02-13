package edu.northeastern.cs7580.cicd.pipeline.model;


import static org.assertj.core.api.Assertions.assertThat;

import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import java.util.List;
import org.junit.jupiter.api.Test;

class JobTest {

  @Test
  void shouldBuildJobWithAllFields() {
    Job job = Job.builder()
        .name("test-job")
        .stage("build")
        .image("alpine:latest")
        .script("echo test")
        .needs(List.of("job1", "job2"))
        .build();

    assertThat(job.getName()).isEqualTo("test-job");
    assertThat(job.getStage()).isEqualTo("build");
    assertThat(job.getImage()).isEqualTo("alpine:latest");
    assertThat(job.getScript()).isEqualTo("echo test");
    assertThat(job.getNeeds()).containsExactly("job1", "job2");
  }

  @Test
  void shouldBuildJobWithoutNeeds() {
    Job job = Job.builder()
        .name("test-job")
        .stage("build")
        .image("alpine:latest")
        .script("echo test")
        .build();

    assertThat(job.getNeeds()).isNull();
  }

  @Test
  void shouldConvertStringScriptToList() {
    Job job = Job.builder()
        .name("test-job")
        .stage("build")
        .image("alpine:latest")
        .script("echo test")
        .build();

    List<String> commands = job.getScriptCommands();

    assertThat(commands).hasSize(1);
    assertThat(commands).containsExactly("echo test");
  }

  @Test
  void shouldReturnListScriptAsIs() {
    List<String> scriptList = List.of("echo test1", "echo test2", "echo test3");

    Job job = Job.builder()
        .name("test-job")
        .stage("build")
        .image("alpine:latest")
        .script(scriptList)
        .build();

    List<String> commands = job.getScriptCommands();

    assertThat(commands).hasSize(3);
    assertThat(commands).containsExactly("echo test1", "echo test2", "echo test3");
  }

  @Test
  void shouldReturnEmptyListWhenScriptIsNull() {
    Job job = Job.builder()
        .name("test-job")
        .stage("build")
        .image("alpine:latest")
        .script(null)
        .build();

    List<String> commands = job.getScriptCommands();

    assertThat(commands).isEmpty();
  }

  @Test
  void shouldReturnEmptyListWhenScriptIsInvalidType() {
    Job job = Job.builder()
        .name("test-job")
        .stage("build")
        .image("alpine:latest")
        .script(123)
        .build();

    List<String> commands = job.getScriptCommands();

    assertThat(commands).isEmpty();
  }

  @Test
  void shouldSupportSetters() {
    Job job = Job.builder().build();

    job.setName("updated-job");
    job.setStage("test");
    job.setImage("ubuntu:latest");
    job.setScript("echo updated");
    job.setNeeds(List.of("dep1"));

    assertThat(job.getName()).isEqualTo("updated-job");
    assertThat(job.getStage()).isEqualTo("test");
    assertThat(job.getImage()).isEqualTo("ubuntu:latest");
    assertThat(job.getScript()).isEqualTo("echo updated");
    assertThat(job.getNeeds()).containsExactly("dep1");
  }

  @Test
  void shouldSupportEqualsAndHashCode() {
    Job job1 = Job.builder()
        .name("job1")
        .stage("build")
        .image("alpine:latest")
        .script("echo test")
        .build();

    Job job2 = Job.builder()
        .name("job1")
        .stage("build")
        .image("alpine:latest")
        .script("echo test")
        .build();

    Job job3 = Job.builder()
        .name("job2")
        .stage("build")
        .image("alpine:latest")
        .script("echo test")
        .build();

    assertThat(job1).isEqualTo(job2);
    assertThat(job1).isNotEqualTo(job3);
    assertThat(job1.hashCode()).isEqualTo(job2.hashCode());
  }
}
