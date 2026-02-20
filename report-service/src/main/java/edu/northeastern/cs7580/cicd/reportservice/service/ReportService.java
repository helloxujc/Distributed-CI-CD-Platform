package edu.northeastern.cs7580.cicd.reportservice.service;

import edu.northeastern.cs7580.cicd.reportservice.dto.JobDetailResponse;
import edu.northeastern.cs7580.cicd.reportservice.dto.JobSummary;
import edu.northeastern.cs7580.cicd.reportservice.dto.PipelineReportResponse;
import edu.northeastern.cs7580.cicd.reportservice.dto.RunDetailResponse;
import edu.northeastern.cs7580.cicd.reportservice.dto.RunSummary;
import edu.northeastern.cs7580.cicd.reportservice.dto.StageDetailResponse;
import edu.northeastern.cs7580.cicd.reportservice.dto.StageSummary;
import edu.northeastern.cs7580.cicd.reportservice.entity.JobExecution;
import edu.northeastern.cs7580.cicd.reportservice.entity.PipelineRun;
import edu.northeastern.cs7580.cicd.reportservice.entity.StageExecution;
import edu.northeastern.cs7580.cicd.reportservice.exception.ResourceNotFoundException;
import edu.northeastern.cs7580.cicd.reportservice.repository.JobExecutionRepository;
import edu.northeastern.cs7580.cicd.reportservice.repository.PipelineRunRepository;
import edu.northeastern.cs7580.cicd.reportservice.repository.StageExecutionRepository;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Service layer for assembling pipeline execution report data from the
 * database into structured response DTOs.
 *
 * <p>This service is the core business logic component of the Report Service.
 * It queries the three database tables ({@code pipeline_runs},
 * {@code stage_executions}, {@code job_executions}) via their respective
 * reactive repositories, and assembles the results into nested DTO objects
 * that match the project specification's report output format.
 *
 * <p>Each public method corresponds to one of the four report endpoints:
 * <ul>
 *   <li>{@link #getPipelineReport(String)} — all runs for a pipeline</li>
 *   <li>{@link #getRunReport(String, int)} — details of a specific run</li>
 *   <li>{@link #getStageReport(String, int, String)} — details of a
 *       specific stage in a run</li>
 *   <li>{@link #getJobReport(String, int, String, String)} — details of
 *       a specific job in a stage</li>
 * </ul>
 *
 * <p>All methods return {@link Mono} for non-blocking reactive execution.
 * When a requested resource is not found, a
 * {@link ResourceNotFoundException} is emitted, which the
 * {@link edu.northeastern.cs7580.cicd.reportservice.exception.GlobalExceptionHandler}
 * translates into an HTTP 404 response.
 */
@Service
public class ReportService {

  private static final Logger log =
      LoggerFactory.getLogger(ReportService.class);

  private final PipelineRunRepository pipelineRunRepository;
  private final StageExecutionRepository stageExecutionRepository;
  private final JobExecutionRepository jobExecutionRepository;

  /**
   * Creates a new report service with the required repositories.
   *
   * @param pipelineRunRepository    repository for pipeline run queries
   * @param stageExecutionRepository repository for stage execution queries
   * @param jobExecutionRepository   repository for job execution queries
   */
  public ReportService(PipelineRunRepository pipelineRunRepository,
      StageExecutionRepository stageExecutionRepository,
      JobExecutionRepository jobExecutionRepository) {
    this.pipelineRunRepository = pipelineRunRepository;
    this.stageExecutionRepository = stageExecutionRepository;
    this.jobExecutionRepository = jobExecutionRepository;
  }

  /**
   * Retrieves a report of all runs for the given pipeline.
   *
   * <p>Queries the database for all pipeline runs matching the given name
   * and assembles them into a {@link PipelineReportResponse} containing
   * a list of {@link RunSummary} entries.
   *
   * @param pipelineName the pipeline name to query
   * @return a {@link Mono} containing the pipeline report response
   * @throws ResourceNotFoundException if no runs exist for the pipeline
   */
  public Mono<PipelineReportResponse> getPipelineReport(String pipelineName) {
    log.debug("Fetching report for pipeline: {}", pipelineName);

    return pipelineRunRepository.findByPipelineName(pipelineName)
        .map(this::toRunSummary)
        .collectList()
        .flatMap(runs -> {
          if (runs.isEmpty()) {
            return Mono.error(new ResourceNotFoundException(
                "Pipeline '" + pipelineName + "' not found"));
          }
          return Mono.just(PipelineReportResponse.builder()
              .pipeline(PipelineReportResponse.PipelineData.builder()
                  .name(pipelineName)
                  .runs(runs)
                  .build())
              .build());
        });
  }

  /**
   * Retrieves a detailed report for a specific run of a pipeline,
   * including all stages in that run.
   *
   * @param pipelineName the pipeline name
   * @param runNo        the run number
   * @return a {@link Mono} containing the run detail response
   * @throws ResourceNotFoundException if the pipeline or run is not found
   */
  public Mono<RunDetailResponse> getRunReport(String pipelineName, int runNo) {
    log.debug("Fetching report for pipeline: {}, run: {}", pipelineName, runNo);

    return findPipelineRun(pipelineName, runNo)
        .flatMap(run -> stageExecutionRepository
            .findByPipelineRunId(run.getId())
            .map(this::toStageSummary)
            .collectList()
            .map(stages -> RunDetailResponse.builder()
                .pipeline(RunDetailResponse.PipelineRunData.builder()
                    .name(pipelineName)
                    .runNo(run.getRunNumber())
                    .status(run.getStatus())
                    .start(formatTimestamp(run.getStartTime()))
                    .end(formatTimestamp(run.getEndTime()))
                    .stages(stages)
                    .build())
                .build()));
  }

  /**
   * Retrieves a detailed report for a specific stage within a pipeline run,
   * including all jobs in that stage.
   *
   * @param pipelineName the pipeline name
   * @param runNo        the run number
   * @param stageName    the stage name
   * @return a {@link Mono} containing the stage detail response
   * @throws ResourceNotFoundException if the pipeline, run, or stage is
   *     not found
   */
  public Mono<StageDetailResponse> getStageReport(
      String pipelineName, int runNo, String stageName) {
    log.debug("Fetching report for pipeline: {}, run: {}, stage: {}",
        pipelineName, runNo, stageName);

    return findPipelineRun(pipelineName, runNo)
        .flatMap(run -> findStageExecution(run.getId(), stageName,
            pipelineName, runNo)
            .flatMap(stage -> jobExecutionRepository
                .findByStageExecutionId(stage.getId())
                .map(this::toJobSummary)
                .collectList()
                .map(jobs -> StageDetailResponse.builder()
                    .pipeline(StageDetailResponse.PipelineStageData.builder()
                        .name(pipelineName)
                        .runNo(run.getRunNumber())
                        .status(run.getStatus())
                        .start(formatTimestamp(run.getStartTime()))
                        .end(formatTimestamp(run.getEndTime()))
                        .stage(StageDetailResponse.StageWithJobs.builder()
                            .name(stage.getStageName())
                            .status(stage.getStatus())
                            .start(formatTimestamp(stage.getStartTime()))
                            .end(formatTimestamp(stage.getEndTime()))
                            .jobs(jobs)
                            .build())
                        .build())
                    .build())));
  }

  /**
   * Retrieves a detailed report for a specific job within a stage of a
   * pipeline run.
   *
   * @param pipelineName the pipeline name
   * @param runNo        the run number
   * @param stageName    the stage name
   * @param jobName      the job name
   * @return a {@link Mono} containing the job detail response
   * @throws ResourceNotFoundException if the pipeline, run, stage, or job
   *     is not found
   */
  public Mono<JobDetailResponse> getJobReport(
      String pipelineName, int runNo, String stageName, String jobName) {
    log.debug("Fetching report for pipeline: {}, run: {}, stage: {}, job: {}",
        pipelineName, runNo, stageName, jobName);

    return findPipelineRun(pipelineName, runNo)
        .flatMap(run -> findStageExecution(run.getId(), stageName,
            pipelineName, runNo)
            .flatMap(stage -> findJobExecution(stage.getId(), jobName,
                stageName, runNo, pipelineName)
                .map(job -> JobDetailResponse.builder()
                    .pipeline(JobDetailResponse.PipelineJobData.builder()
                        .name(pipelineName)
                        .runNo(run.getRunNumber())
                        .status(run.getStatus())
                        .start(formatTimestamp(run.getStartTime()))
                        .end(formatTimestamp(run.getEndTime()))
                        .stage(JobDetailResponse.StageWithJob.builder()
                            .name(stage.getStageName())
                            .status(stage.getStatus())
                            .start(formatTimestamp(stage.getStartTime()))
                            .end(formatTimestamp(stage.getEndTime()))
                            .job(JobSummary.builder()
                                .name(job.getJobName())
                                .status(job.getStatus())
                                .start(formatTimestamp(job.getStartTime()))
                                .end(formatTimestamp(job.getEndTime()))
                                .build())
                            .build())
                        .build())
                    .build())));
  }

  private Mono<PipelineRun> findPipelineRun(String pipelineName, int runNo) {
    return pipelineRunRepository
        .findByPipelineNameAndRunNumber(pipelineName, runNo)
        .switchIfEmpty(Mono.error(new ResourceNotFoundException(
            "Run " + runNo + " not found for pipeline '" + pipelineName + "'"
        )));
  }

  private Mono<StageExecution> findStageExecution(
      Long pipelineRunId, String stageName,
      String pipelineName, int runNo) {
    return stageExecutionRepository
        .findByPipelineRunIdAndStageName(pipelineRunId, stageName)
        .switchIfEmpty(Mono.error(new ResourceNotFoundException(
            "Stage '" + stageName + "' not found in run " + runNo
                + " of pipeline '" + pipelineName + "'"
        )));
  }

  private Mono<JobExecution> findJobExecution(
      Long stageExecutionId, String jobName,
      String stageName, int runNo, String pipelineName) {
    return jobExecutionRepository
        .findByStageExecutionIdAndJobName(stageExecutionId, jobName)
        .switchIfEmpty(Mono.error(new ResourceNotFoundException(
            "Job '" + jobName + "' not found in stage '" + stageName
                + "' of run " + runNo + " of pipeline '" + pipelineName + "'"
        )));
  }

  private RunSummary toRunSummary(PipelineRun run) {
    return RunSummary.builder()
        .runNo(run.getRunNumber())
        .status(run.getStatus())
        .gitRepo(run.getGitRepo())
        .gitBranch(run.getGitBranch())
        .gitHash(run.getGitHash())
        .start(formatTimestamp(run.getStartTime()))
        .end(formatTimestamp(run.getEndTime()))
        .build();
  }

  private StageSummary toStageSummary(StageExecution stage) {
    return StageSummary.builder()
        .name(stage.getStageName())
        .status(stage.getStatus())
        .start(formatTimestamp(stage.getStartTime()))
        .end(formatTimestamp(stage.getEndTime()))
        .build();
  }

  private JobSummary toJobSummary(JobExecution job) {
    return JobSummary.builder()
        .name(job.getJobName())
        .status(job.getStatus())
        .start(formatTimestamp(job.getStartTime()))
        .end(formatTimestamp(job.getEndTime()))
        .build();
  }

  private String formatTimestamp(OffsetDateTime timestamp) {
    if (timestamp == null) {
      return null;
    }
    return timestamp.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
  }
}
