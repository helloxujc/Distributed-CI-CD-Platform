package edu.northeastern.cs7580.cicd.pipeline.dryrun;

import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DefaultDryrunFormatterTest {

  @Test
  void formatPrintsStageAndJobHierarchy() {
    Pipeline pipeline = Pipeline.builder().build();
    ExecutionPlan plan = new ExecutionPlan(
        List.of("build"),
        Map.of("build", List.of("compile"))
    );

    DryrunFormatter formatter = new DefaultDryrunFormatter();
    String actual = formatter.format(pipeline, plan);

    String expected = ""
        + "build:\n"
        + "    compile:\n";

    assertEquals(expected, actual);
  }

  @Test
  void formatPrintsImageAndScript() {
    Pipeline pipeline = Pipeline.builder()
        .jobs(Map.of(
            "compile",
            Job.builder()
                .name("compile")
                .stage("build")
                .image("gradle:8.12-jdk21")
                .script(List.of("./gradlew classes"))
                .build()
        ))
        .build();

    ExecutionPlan plan = new ExecutionPlan(
        List.of("build"),
        Map.of("build", List.of("compile"))
    );

    DryrunFormatter formatter = new DefaultDryrunFormatter();
    String actual = formatter.format(pipeline, plan);

    String expected = ""
        + "build:\n"
        + "    compile:\n"
        + "        image: gradle:8.12-jdk21\n"
        + "        script:\n"
        + "            - ./gradlew classes\n";

    assertEquals(expected, actual);
  }

  @Test
  void formatPrintsMultipleStagesAndJobs() {
    Pipeline pipeline = Pipeline.builder()
        .jobs(Map.of(
            "compile",
            Job.builder()
                .name("compile")
                .stage("build")
                .image("gradle:8.12-jdk21")
                .script(List.of("./gradlew classes"))
                .build(),
            "test",
            Job.builder()
                .name("test")
                .stage("test")
                .image("gradle:8.12-jdk21")
                .script(List.of("./gradlew test"))
                .build()
        ))
        .build();

    ExecutionPlan plan = new ExecutionPlan(
        List.of("build", "test"),
        Map.of(
            "build", List.of("compile"),
            "test", List.of("test")
        )
    );

    DryrunFormatter formatter = new DefaultDryrunFormatter();
    String actual = formatter.format(pipeline, plan);

    String expected = ""
        + "build:\n"
        + "    compile:\n"
        + "        image: gradle:8.12-jdk21\n"
        + "        script:\n"
        + "            - ./gradlew classes\n"
        + "test:\n"
        + "    test:\n"
        + "        image: gradle:8.12-jdk21\n"
        + "        script:\n"
        + "            - ./gradlew test\n";

    assertEquals(expected, actual);
  }
}
