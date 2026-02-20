package edu.northeastern.cs7580.cicd.reportservice.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import edu.northeastern.cs7580.cicd.reportservice.entity.JobExecution;
import edu.northeastern.cs7580.cicd.reportservice.entity.PipelineRun;
import edu.northeastern.cs7580.cicd.reportservice.entity.StageExecution;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.test.StepVerifier;

@SpringBootTest
@Testcontainers
@Tag("integration")
class ReportRepositoryIntegrationTest {

  @Container
  static PostgreSQLContainer<?> postgres =
      new PostgreSQLContainer<>("postgres:13")
          .withDatabaseName("cicd_test_db")
          .withUsername("test")
          .withPassword("test");

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.r2dbc.url", () ->
        "r2dbc:postgresql://" + postgres.getHost() + ":"
            + postgres.getFirstMappedPort() + "/cicd_test_db");
    registry.add("spring.r2dbc.username", () -> "test");
    registry.add("spring.r2dbc.password", () -> "test");
  }

  @Autowired
  private PipelineRunRepository pipelineRunRepository;

  @Autowired
  private StageExecutionRepository stageExecutionRepository;

  @Autowired
  private JobExecutionRepository jobExecutionRepository;

  @Autowired
  private DatabaseClient databaseClient;

  private final OffsetDateTime start = OffsetDateTime.of(
      2025, 8, 29, 16, 17, 52, 0, ZoneOffset.ofHours(-7));
  private final OffsetDateTime end = OffsetDateTime.of(
      2025, 8, 29, 16, 24, 32, 0, ZoneOffset.ofHours(-7));

  @BeforeEach
  void setUp() {
    databaseClient.sql("DELETE FROM job_executions").then().block();
    databaseClient.sql("DELETE FROM stage_executions").then().block();
    databaseClient.sql("DELETE FROM pipeline_runs").then().block();
  }

  @Test
  void findByPipelineName_returnsMatchingRuns() {
    PipelineRun run = PipelineRun.builder()
        .pipelineName("default")
        .runNumber(1)
        .status("success")
        .gitRepo("git@github.com:user/repo.git")
        .gitBranch("main")
        .gitHash("abc123")
        .startTime(start)
        .endTime(end)
        .build();

    pipelineRunRepository.save(run).block();

    StepVerifier.create(pipelineRunRepository.findByPipelineName("default"))
        .assertNext(found -> {
          assertNotNull(found.getId());
          assertEquals("default", found.getPipelineName());
          assertEquals(1, found.getRunNumber());
          assertEquals("success", found.getStatus());
        })
        .verifyComplete();
  }

  @Test
  void findByPipelineName_emptyForNonexistent() {
    StepVerifier.create(
        pipelineRunRepository.findByPipelineName("nonexistent"))
        .verifyComplete();
  }

  @Test
  void findByPipelineNameAndRunNumber_returnsExactMatch() {
    PipelineRun run = PipelineRun.builder()
        .pipelineName("default")
        .runNumber(1)
        .status("success")
        .gitRepo("git@github.com:user/repo.git")
        .gitBranch("main")
        .gitHash("abc123")
        .startTime(start)
        .endTime(end)
        .build();

    pipelineRunRepository.save(run).block();

    StepVerifier.create(
        pipelineRunRepository.findByPipelineNameAndRunNumber("default", 1))
        .assertNext(found -> {
          assertEquals("default", found.getPipelineName());
          assertEquals(1, found.getRunNumber());
        })
        .verifyComplete();
  }

  @Test
  void findByPipelineNameAndRunNumber_emptyForWrongRun() {
    PipelineRun run = PipelineRun.builder()
        .pipelineName("default")
        .runNumber(1)
        .status("success")
        .gitRepo("git@github.com:user/repo.git")
        .gitBranch("main")
        .gitHash("abc123")
        .startTime(start)
        .endTime(end)
        .build();

    pipelineRunRepository.save(run).block();

    StepVerifier.create(
        pipelineRunRepository.findByPipelineNameAndRunNumber("default", 99))
        .verifyComplete();
  }

  @Test
  void findStagesByPipelineRunId_returnsMatchingStages() {
    PipelineRun run = pipelineRunRepository.save(PipelineRun.builder()
        .pipelineName("default")
        .runNumber(1)
        .status("success")
        .gitRepo("git@github.com:user/repo.git")
        .gitBranch("main")
        .gitHash("abc123")
        .startTime(start)
        .endTime(end)
        .build()).block();

    assertNotNull(run);

    stageExecutionRepository.save(StageExecution.builder()
        .pipelineRunId(run.getId())
        .stageName("build")
        .status("success")
        .startTime(start.plusMinutes(1))
        .endTime(end.minusMinutes(3))
        .build()).block();

    StepVerifier.create(
        stageExecutionRepository.findByPipelineRunId(run.getId()))
        .assertNext(found -> {
          assertEquals("build", found.getStageName());
          assertEquals("success", found.getStatus());
          assertEquals(run.getId(), found.getPipelineRunId());
        })
        .verifyComplete();
  }

  @Test
  void findStageByPipelineRunIdAndName_returnsExactMatch() {
    PipelineRun run = pipelineRunRepository.save(PipelineRun.builder()
        .pipelineName("default")
        .runNumber(1)
        .status("success")
        .gitRepo("git@github.com:user/repo.git")
        .gitBranch("main")
        .gitHash("abc123")
        .startTime(start)
        .endTime(end)
        .build()).block();

    assertNotNull(run);

    stageExecutionRepository.save(StageExecution.builder()
        .pipelineRunId(run.getId())
        .stageName("build")
        .status("success")
        .startTime(start.plusMinutes(1))
        .endTime(end.minusMinutes(3))
        .build()).block();

    StepVerifier.create(stageExecutionRepository
        .findByPipelineRunIdAndStageName(run.getId(), "build"))
        .assertNext(found -> assertEquals("build", found.getStageName()))
        .verifyComplete();
  }

  @Test
  void findJobsByStageExecutionId_returnsMatchingJobs() {
    PipelineRun run = pipelineRunRepository.save(PipelineRun.builder()
        .pipelineName("default")
        .runNumber(1)
        .status("success")
        .gitRepo("git@github.com:user/repo.git")
        .gitBranch("main")
        .gitHash("abc123")
        .startTime(start)
        .endTime(end)
        .build()).block();

    assertNotNull(run);

    StageExecution stage = stageExecutionRepository.save(
        StageExecution.builder()
            .pipelineRunId(run.getId())
            .stageName("build")
            .status("success")
            .startTime(start.plusMinutes(1))
            .endTime(end.minusMinutes(3))
            .build()).block();

    assertNotNull(stage);

    jobExecutionRepository.save(JobExecution.builder()
        .stageExecutionId(stage.getId())
        .jobName("compile")
        .status("success")
        .startTime(start.plusMinutes(1))
        .endTime(end.minusMinutes(3))
        .build()).block();

    StepVerifier.create(
        jobExecutionRepository.findByStageExecutionId(stage.getId()))
        .assertNext(found -> {
          assertEquals("compile", found.getJobName());
          assertEquals("success", found.getStatus());
          assertEquals(stage.getId(), found.getStageExecutionId());
        })
        .verifyComplete();
  }

  @Test
  void findJobByStageExecutionIdAndName_returnsExactMatch() {
    PipelineRun run = pipelineRunRepository.save(PipelineRun.builder()
        .pipelineName("default")
        .runNumber(1)
        .status("success")
        .gitRepo("git@github.com:user/repo.git")
        .gitBranch("main")
        .gitHash("abc123")
        .startTime(start)
        .endTime(end)
        .build()).block();

    assertNotNull(run);

    StageExecution stage = stageExecutionRepository.save(
        StageExecution.builder()
            .pipelineRunId(run.getId())
            .stageName("build")
            .status("success")
            .startTime(start.plusMinutes(1))
            .endTime(end.minusMinutes(3))
            .build()).block();

    assertNotNull(stage);

    jobExecutionRepository.save(JobExecution.builder()
        .stageExecutionId(stage.getId())
        .jobName("compile")
        .status("success")
        .startTime(start.plusMinutes(1))
        .endTime(end.minusMinutes(3))
        .build()).block();

    StepVerifier.create(jobExecutionRepository
        .findByStageExecutionIdAndJobName(stage.getId(), "compile"))
        .assertNext(found -> assertEquals("compile", found.getJobName()))
        .verifyComplete();
  }
}
