package edu.northeastern.cs7580.cicd.pipeline.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExecutionPlanTest {

  @Test
  void testBuilderCreatesExecutionPlan() {
    Job job = Job.builder()
        .name("compile")
        .stage("build")
        .image("gradle:8.12-jdk21")
        .script("./gradlew build")
        .build();

    StageExecution stage = StageExecution.builder()
        .stageName("build")
        .jobs(Collections.singletonList(job))
        .build();

    ExecutionPlan plan = ExecutionPlan.builder()
        .stages(Collections.singletonList(stage))
        .build();

    assertNotNull(plan);
    assertEquals(1, plan.getStages().size());
    assertEquals("build", plan.getStages().get(0).getStageName());
  }

  @Test
  void testGetStagesReturnsCorrectList() {
    Job job1 = Job.builder().name("job1").stage("build").image("img").script("script").build();
    Job job2 = Job.builder().name("job2").stage("test").image("img").script("script").build();

    StageExecution buildStage = StageExecution.builder()
        .stageName("build")
        .jobs(Collections.singletonList(job1))
        .build();

    StageExecution testStage = StageExecution.builder()
        .stageName("test")
        .jobs(Collections.singletonList(job2))
        .build();

    ExecutionPlan plan = ExecutionPlan.builder()
        .stages(Arrays.asList(buildStage, testStage))
        .build();

    List<StageExecution> stages = plan.getStages();

    assertEquals(2, stages.size());
    assertEquals("build", stages.get(0).getStageName());
    assertEquals("test", stages.get(1).getStageName());
  }

  @Test
  void testEmptyStagesList() {
    ExecutionPlan plan = ExecutionPlan.builder()
        .stages(Collections.emptyList())
        .build();

    assertNotNull(plan);
    assertTrue(plan.getStages().isEmpty());
  }

  @Test
  void testMultipleStagesWithMultipleJobs() {
    Job job1 = Job.builder().name("compile").stage("build").image("img").script("script").build();
    Job job2 = Job.builder().name("lint").stage("build").image("img").script("script").build();
    Job job3 = Job.builder().name("unit").stage("test").image("img").script("script").build();
    Job job4 = Job.builder()
        .name("integration")
        .stage("test")
        .image("img")
        .script("script")
        .build();

    StageExecution buildStage = StageExecution.builder()
        .stageName("build")
        .jobs(Arrays.asList(job1, job2))
        .build();

    StageExecution testStage = StageExecution.builder()
        .stageName("test")
        .jobs(Arrays.asList(job3, job4))
        .build();

    ExecutionPlan plan = ExecutionPlan.builder()
        .stages(Arrays.asList(buildStage, testStage))
        .build();

    assertEquals(2, plan.getStages().size());
    assertEquals(2, plan.getStages().get(0).getJobs().size());
    assertEquals(2, plan.getStages().get(1).getJobs().size());
  }

  @Test
  void testEqualsAndHashCode() {
    Job job = Job.builder().name("job1").stage("build").image("img").script("script").build();
    StageExecution stage = StageExecution.builder()
        .stageName("build")
        .jobs(Collections.singletonList(job))
        .build();

    ExecutionPlan plan1 = ExecutionPlan.builder()
        .stages(Collections.singletonList(stage))
        .build();

    ExecutionPlan plan2 = ExecutionPlan.builder()
        .stages(Collections.singletonList(stage))
        .build();

    assertEquals(plan1, plan2);
    assertEquals(plan1.hashCode(), plan2.hashCode());
  }
}