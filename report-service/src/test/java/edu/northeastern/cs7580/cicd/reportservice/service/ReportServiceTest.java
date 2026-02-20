package edu.northeastern.cs7580.cicd.reportservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import edu.northeastern.cs7580.cicd.reportservice.entity.JobExecution;
import edu.northeastern.cs7580.cicd.reportservice.entity.PipelineRun;
import edu.northeastern.cs7580.cicd.reportservice.entity.StageExecution;
import edu.northeastern.cs7580.cicd.reportservice.exception.ResourceNotFoundException;
import edu.northeastern.cs7580.cicd.reportservice.repository.JobExecutionRepository;
import edu.northeastern.cs7580.cicd.reportservice.repository.PipelineRunRepository;
import edu.northeastern.cs7580.cicd.reportservice.repository.StageExecutionRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

  @Mock
  private PipelineRunRepository pipelineRunRepository;

  @Mock
  private StageExecutionRepository stageExecutionRepository;

  @Mock
  private JobExecutionRepository jobExecutionRepository;

  @InjectMocks
  private ReportService reportService;

  private PipelineRun pipelineRun;
  private StageExecution stageExecution;
  private JobExecution jobExecution;

  @BeforeEach
  void setUp() {
    OffsetDateTime start = OffsetDateTime.of(
        2025, 8, 29, 16, 17, 52, 0, ZoneOffset.ofHours(-7));
    OffsetDateTime end = OffsetDateTime.of(
        2025, 8, 29, 16, 24, 32, 0, ZoneOffset.ofHours(-7));

    pipelineRun = PipelineRun.builder()
        .id(1L)
        .pipelineName("default")
        .runNumber(1)
        .status("success")
        .gitRepo("git@github.com:user/repo.git")
        .gitBranch("main")
        .gitHash("c3aefda")
        .startTime(start)
        .endTime(end)
        .build();

    stageExecution = StageExecution.builder()
        .id(10L)
        .pipelineRunId(1L)
        .stageName("build")
        .status("success")
        .startTime(start.plusMinutes(1))
        .endTime(end.minusMinutes(3))
        .build();

    jobExecution = JobExecution.builder()
        .id(100L)
        .stageExecutionId(10L)
        .jobName("compile")
        .status("success")
        .startTime(start.plusMinutes(1))
        .endTime(end.minusMinutes(3))
        .build();
  }

  @Test
  void getPipelineReport_success_returnsRuns() {
    when(pipelineRunRepository.findByPipelineName("default"))
        .thenReturn(Flux.just(pipelineRun));

    StepVerifier.create(reportService.getPipelineReport("default"))
        .assertNext(response -> {
          assertNotNull(response.getPipeline());
          assertEquals("default", response.getPipeline().getName());
          assertEquals(1, response.getPipeline().getRuns().size());
          assertEquals(1, response.getPipeline().getRuns().get(0).getRunNo());
          assertEquals("success",
              response.getPipeline().getRuns().get(0).getStatus());
        })
        .verifyComplete();
  }

  @Test
  void getPipelineReport_notFound_throwsException() {
    when(pipelineRunRepository.findByPipelineName("nonexistent"))
        .thenReturn(Flux.empty());

    StepVerifier.create(reportService.getPipelineReport("nonexistent"))
        .expectErrorMatches(ex ->
            ex instanceof ResourceNotFoundException
                && ex.getMessage().contains("nonexistent"))
        .verify();
  }

  @Test
  void getRunReport_success_returnsRunWithStages() {
    when(pipelineRunRepository
        .findByPipelineNameAndRunNumber("default", 1))
        .thenReturn(Mono.just(pipelineRun));
    when(stageExecutionRepository.findByPipelineRunId(1L))
        .thenReturn(Flux.just(stageExecution));

    StepVerifier.create(reportService.getRunReport("default", 1))
        .assertNext(response -> {
          assertEquals("default", response.getPipeline().getName());
          assertEquals(1, response.getPipeline().getRunNo());
          assertEquals("success", response.getPipeline().getStatus());
          assertEquals(1, response.getPipeline().getStages().size());
          assertEquals("build",
              response.getPipeline().getStages().get(0).getName());
        })
        .verifyComplete();
  }

  @Test
  void getRunReport_runNotFound_throwsException() {
    when(pipelineRunRepository
        .findByPipelineNameAndRunNumber("default", 99))
        .thenReturn(Mono.empty());

    StepVerifier.create(reportService.getRunReport("default", 99))
        .expectErrorMatches(ex ->
            ex instanceof ResourceNotFoundException
                && ex.getMessage().contains("Run 99"))
        .verify();
  }

  @Test
  void getStageReport_success_returnsStageWithJobs() {
    when(pipelineRunRepository
        .findByPipelineNameAndRunNumber("default", 1))
        .thenReturn(Mono.just(pipelineRun));
    when(stageExecutionRepository
        .findByPipelineRunIdAndStageName(1L, "build"))
        .thenReturn(Mono.just(stageExecution));
    when(jobExecutionRepository.findByStageExecutionId(10L))
        .thenReturn(Flux.just(jobExecution));

    StepVerifier.create(
        reportService.getStageReport("default", 1, "build"))
        .assertNext(response -> {
          assertEquals("build",
              response.getPipeline().getStage().getName());
          assertEquals(1,
              response.getPipeline().getStage().getJobs().size());
          assertEquals("compile",
              response.getPipeline().getStage().getJobs().get(0).getName());
        })
        .verifyComplete();
  }

  @Test
  void getStageReport_stageNotFound_throwsException() {
    when(pipelineRunRepository
        .findByPipelineNameAndRunNumber("default", 1))
        .thenReturn(Mono.just(pipelineRun));
    when(stageExecutionRepository
        .findByPipelineRunIdAndStageName(1L, "nonexistent"))
        .thenReturn(Mono.empty());

    StepVerifier.create(
        reportService.getStageReport("default", 1, "nonexistent"))
        .expectErrorMatches(ex ->
            ex instanceof ResourceNotFoundException
                && ex.getMessage().contains("Stage 'nonexistent'"))
        .verify();
  }

  @Test
  void getJobReport_success_returnsJobDetail() {
    when(pipelineRunRepository
        .findByPipelineNameAndRunNumber("default", 1))
        .thenReturn(Mono.just(pipelineRun));
    when(stageExecutionRepository
        .findByPipelineRunIdAndStageName(1L, "build"))
        .thenReturn(Mono.just(stageExecution));
    when(jobExecutionRepository
        .findByStageExecutionIdAndJobName(10L, "compile"))
        .thenReturn(Mono.just(jobExecution));

    StepVerifier.create(
        reportService.getJobReport("default", 1, "build", "compile"))
        .assertNext(response -> {
          assertEquals("compile",
              response.getPipeline().getStage().getJob().getName());
          assertEquals("success",
              response.getPipeline().getStage().getJob().getStatus());
        })
        .verifyComplete();
  }

  @Test
  void getJobReport_jobNotFound_throwsException() {
    when(pipelineRunRepository
        .findByPipelineNameAndRunNumber("default", 1))
        .thenReturn(Mono.just(pipelineRun));
    when(stageExecutionRepository
        .findByPipelineRunIdAndStageName(1L, "build"))
        .thenReturn(Mono.just(stageExecution));
    when(jobExecutionRepository
        .findByStageExecutionIdAndJobName(10L, "nonexistent"))
        .thenReturn(Mono.empty());

    StepVerifier.create(
        reportService.getJobReport("default", 1, "build", "nonexistent"))
        .expectErrorMatches(ex ->
            ex instanceof ResourceNotFoundException
                && ex.getMessage().contains("Job 'nonexistent'"))
        .verify();
  }

  @Test
  void getPipelineReport_multipleRuns_returnsAll() {
    PipelineRun run2 = PipelineRun.builder()
        .id(2L)
        .pipelineName("default")
        .runNumber(2)
        .status("failed")
        .gitRepo("git@github.com:user/repo.git")
        .gitBranch("main")
        .gitHash("def456")
        .startTime(pipelineRun.getStartTime().plusHours(1))
        .endTime(pipelineRun.getEndTime().plusHours(1))
        .build();

    when(pipelineRunRepository.findByPipelineName("default"))
        .thenReturn(Flux.just(pipelineRun, run2));

    StepVerifier.create(reportService.getPipelineReport("default"))
        .assertNext(response -> {
          assertEquals(2, response.getPipeline().getRuns().size());
          assertEquals(1, response.getPipeline().getRuns().get(0).getRunNo());
          assertEquals(2, response.getPipeline().getRuns().get(1).getRunNo());
          assertEquals("failed",
              response.getPipeline().getRuns().get(1).getStatus());
        })
        .verifyComplete();
  }

  @Test
  void getRunReport_noStages_returnsEmptyStagesList() {
    when(pipelineRunRepository
        .findByPipelineNameAndRunNumber("default", 1))
        .thenReturn(Mono.just(pipelineRun));
    when(stageExecutionRepository.findByPipelineRunId(1L))
        .thenReturn(Flux.empty());

    StepVerifier.create(reportService.getRunReport("default", 1))
        .assertNext(response -> {
          assertEquals(0, response.getPipeline().getStages().size());
        })
        .verifyComplete();
  }

  @Test
  void getStageReport_noJobs_returnsEmptyJobsList() {
    when(pipelineRunRepository
        .findByPipelineNameAndRunNumber("default", 1))
        .thenReturn(Mono.just(pipelineRun));
    when(stageExecutionRepository
        .findByPipelineRunIdAndStageName(1L, "build"))
        .thenReturn(Mono.just(stageExecution));
    when(jobExecutionRepository.findByStageExecutionId(10L))
        .thenReturn(Flux.empty());

    StepVerifier.create(
        reportService.getStageReport("default", 1, "build"))
        .assertNext(response -> {
          assertEquals(0,
              response.getPipeline().getStage().getJobs().size());
        })
        .verifyComplete();
  }
}
