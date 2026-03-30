package edu.northeastern.cs7580.cicd.executionservice.service;

import edu.northeastern.cs7580.cicd.executionservice.dto.GitMetadata;
import edu.northeastern.cs7580.cicd.executionservice.dto.PipelineExecutionMessage;
import edu.northeastern.cs7580.cicd.executionservice.entity.PipelineRunEntity;
import edu.northeastern.cs7580.cicd.executionservice.executor.DockerExecutor;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus;
import edu.northeastern.cs7580.cicd.executionservice.model.JobResult;
import edu.northeastern.cs7580.cicd.executionservice.model.JobStatus;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Job;
import edu.northeastern.cs7580.cicd.pipelinelib.model.StageExecution;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.logging.log4j.internal.annotation.SuppressFBWarnings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Orchestrates sequential pipeline execution and persists results to the database.
 *
 * <p><b>Execution Flow:</b>
 * <ol>
 *   <li>Upsert the pipeline definition row in {@code pipelines}</li>
 *   <li>Insert a {@code pipeline_runs} row with {@code status=RUNNING}</li>
 *   <li>Pre-create all stage/job rows as {@code PENDING} (for immediate UI visibility)</li>
 *   <li>For each stage: transition {@code PENDING → RUNNING}, execute all jobs,
 *       then update to {@code SUCCESS} or {@code FAILED}</li>
 *   <li>For each job: transition {@code PENDING → RUNNING}, execute in Docker,
 *       then update to {@code SUCCESS} or {@code FAILED}; skipped jobs go
 *       directly from {@code PENDING} to {@code FAILED} without a {@code RUNNING}
 *       transition</li>
 *   <li>Update the {@code pipeline_runs} row with the final status and
 *       {@code end_time}</li>
 * </ol>
 *
 * <p><b>Fail-fast Behaviour:</b>
 * If any non-optional job fails (i.e., not marked {@code failures: true}),
 * all subsequent jobs are marked {@link JobStatus#SKIPPED}.
 * Execution does not abort mid-loop — every job always produces a result entry.
 *
 * <p><b>Fail-open DB Writes:</b>
 * All database operations are delegated to {@link ExecutionPersistenceService}, which
 * catches every exception internally. A DB outage produces warning logs but never
 * interrupts pipeline execution. When the DB is unavailable the pipeline still runs
 * and the returned {@link ExecutionResult} carries {@code runNumber=0}.
 *
 * <p><b>Blocking Operations:</b>
 * {@link DockerExecutor} uses a synchronous library. The entire
 * {@link #executeWithWorkspace} loop is therefore offloaded to
 * {@link Schedulers#boundedElastic()} so it never blocks the R2DBC event loop.
 * Persistence calls inside that loop use {@code .block()} safely because the
 * method already runs on a bounded-elastic thread.
 *
 * <p><b>Thread Safety:</b>
 * Stateless. Each invocation of {@link #executeSequential} is safe to call
 * concurrently.
 */
@SuppressFBWarnings(
    value = "EI_EXPOSE_REP2",
    justification = "ExecutionPersistenceService and Tracer are Spring-managed singleton beans; "
        + "storing the references is intentional and safe."
)
@Service
public class ExecutionService {

  private static final Logger log = LoggerFactory.getLogger(ExecutionService.class);
  private static final String SKIPPED_MESSAGE = "Job skipped due to previous job failure";
  private static final String STAGE_RUN_ID_KEY = "__stageRunId__";

  private final DockerExecutor dockerExecutor;
  private final ExecutionPersistenceService persistenceService;
  private final Tracer tracer;
  private final MeterRegistry meterRegistry;

  /**
   * Constructs an {@code ExecutionService} with the required collaborators.
   *
   * @param dockerExecutor     executes individual jobs inside Docker containers
   * @param persistenceService writes and updates execution records in PostgreSQL
   * @param tracer             Micrometer tracer for creating stage and job spans
   * @param meterRegistry      Micrometer registry for recording pipeline, stage, and job metrics
   */
  public ExecutionService(DockerExecutor dockerExecutor,
                          ExecutionPersistenceService persistenceService,
                          Tracer tracer,
                          MeterRegistry meterRegistry) {
    this.dockerExecutor = dockerExecutor;
    this.persistenceService = persistenceService;
    this.tracer = tracer;
    this.meterRegistry = meterRegistry;
  }

  /**
   * Executes the provided plan sequentially and persists all results to the database.
   *
   * <p>The reactive chain is:
   * <pre>
   *   upsertPipeline
   *     → createPipelineRun
   *     → preCreateStagesAndJobs
   *     → [boundedElastic] executeWithWorkspace   ← blocking Docker calls here
   *     → updatePipelineRun
   * </pre>
   *
   * <p>If the DB is unavailable at any step before {@code executeWithWorkspace}
   * (the chain emits empty), a fallback path executes the pipeline without
   * persistence and returns {@code runNumber=0}.
   *
   * <p>The workspace directory is prepared by the caller
   * ({@code ExecutionController}) before invoking this method. Cleanup is also
   * the caller's responsibility.
   *
   * @param plan          validated execution plan produced by the pipeline library
   * @param gitMetadata   repository metadata (URL, branch, commit hash)
   * @param pipelineName  logical name of the pipeline
   * @param workspacePath path to the pre-cloned repository workspace
   * @return {@code Mono} emitting the complete execution result, including all job
   *         outcomes and the database-assigned {@code run_no}
   */
  public Mono<ExecutionResult> executeSequential(ExecutionPlan plan,
                                                 GitMetadata gitMetadata,
                                                 String pipelineName,
                                                 Path workspacePath) {
    return persistenceService.upsertPipeline(pipelineName, gitMetadata)

        .flatMap(pipelineId -> persistenceService.createPipelineRun(pipelineId, gitMetadata,
            ExecutionStatus.RUNNING))

        .flatMap(pipelineRun ->
            persistenceService.preCreateStagesAndJobs(pipelineRun.getId(), plan)
                .map(idMap -> new RunContext(pipelineRun, idMap))
        )
        .flatMap(ctx ->
            Mono.fromCallable(() -> executeWithWorkspace(plan, workspacePath, ctx.idMap,
                    pipelineName, ctx.pipelineRun.getRunNo()))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(result -> {
                  ExecutionStatus finalStatus = result.isSuccess()
                      ? ExecutionStatus.SUCCESS
                      : ExecutionStatus.FAILED;
                  return persistenceService.updatePipelineRun(ctx.pipelineRun.getId(), finalStatus)
                      .thenReturn(ExecutionResult.builder()
                          .jobResults(result.getJobResults())
                          .success(result.isSuccess())
                          .failedJobName(result.getFailedJobName())
                          .runNumber(ctx.pipelineRun.getRunNo())
                          .build());
                })
        )
        .switchIfEmpty(Mono.fromCallable(
                () -> executeWithWorkspace(plan, workspacePath, Map.of(), pipelineName, 0))
            .subscribeOn(Schedulers.boundedElastic())
            .map(result -> ExecutionResult.builder()
                .jobResults(result.getJobResults())
                .success(result.isSuccess())
                .failedJobName(result.getFailedJobName())
                .runNumber(0)
                .build())
        );
  }

  /**
   * Sets up the DB records needed for an async pipeline run and returns the data
   * required to build a {@link PipelineExecutionMessage}.
   *
   * <p>This is the first half of the async execution flow, called by the HTTP
   * endpoint before publishing to RabbitMQ:
   * <pre>
   *   upsertPipeline
   *     → createPipelineRun (status=PENDING)
   *     → preCreateStagesAndJobs (all PENDING)
   *     → return (runId, runNo, idMap)
   * </pre>
   *
   * <p>If any DB step fails the chain emits empty, which the controller treats
   * as a 500 — no orphaned records are left because nothing was committed.</p>
   *
   * @param plan         validated execution plan
   * @param gitMetadata  repository metadata
   * @param pipelineName logical name of the pipeline
   * @return {@code Mono} emitting the message payload needed to publish to the
   *         queue, or empty on DB failure
   */
  public Mono<PipelineExecutionMessage> initializePipelineRun(ExecutionPlan plan,
                                                              GitMetadata gitMetadata,
                                                              String pipelineName,
                                                              String pipelineFilePath) {
    return persistenceService.upsertPipeline(pipelineName, gitMetadata)
        .flatMap(pipelineId -> persistenceService.createPipelineRun(pipelineId, gitMetadata,
            ExecutionStatus.PENDING))
        .flatMap(pipelineRun ->
            persistenceService.preCreateStagesAndJobs(pipelineRun.getId(), plan)
                .map(idMap -> PipelineExecutionMessage.builder()
                    .runId(pipelineRun.getId())
                    .runNo(pipelineRun.getRunNo())
                    .pipelineName(pipelineName)
                    .pipelineFilePath(pipelineFilePath)
                    .gitMetadata(gitMetadata)
                    .idMap(idMap)
                    .build())
        );
  }

  /**
   * Executes a pipeline run picked up from the RabbitMQ queue.
   *
   * <p>This is the second half of the async execution flow, called by the
   * consumer on a separate thread:
   * <pre>
   *   markPipelineRunRunning
   *     → [blocking] executeWithWorkspace   ← Docker calls here
   *     → updatePipelineRun (SUCCESS or FAILED)
   * </pre>
   *
   * <p>This method is intentionally synchronous — it is always called from the
   * consumer, which runs on a RabbitMQ listener thread, so blocking is safe.</p>
   *
   * @param plan          validated execution plan (re-parsed by the consumer)
   * @param workspacePath path to the freshly-cloned repository workspace
   * @param runId         surrogate PK of the {@code pipeline_runs} row to update
   * @param idMap         pre-created stage/job DB ids from {@link #initializePipelineRun}
   * @param pipelineName  logical name of the pipeline (used for MDC log fields)
   * @param runNo         pipeline run number (used for MDC log fields)
   */
  public void executeFromMessage(ExecutionPlan plan,
                                 Path workspacePath,
                                 Long runId,
                                 Map<String, Map<String, Long>> idMap,
                                 String pipelineName,
                                 int runNo) {
    persistenceService.markPipelineRunRunning(runId).block();

    long startNanos = System.nanoTime();
    ExecutionResult result = executeWithWorkspace(plan, workspacePath, idMap, pipelineName, runNo);
    long durationNanos = System.nanoTime() - startNanos;

    ExecutionStatus finalStatus = result.isSuccess()
        ? ExecutionStatus.SUCCESS
        : ExecutionStatus.FAILED;
    persistenceService.updatePipelineRun(runId, finalStatus).block();

    String statusLabel = result.isSuccess() ? "success" : "failure";
    Counter.builder("cicd.pipeline.runs")
        .tag("pipeline", pipelineName)
        .tag("status", statusLabel)
        .register(meterRegistry)
        .increment();
    Timer.builder("cicd.pipeline.duration")
        .tag("pipeline", pipelineName)
        .register(meterRegistry)
        .record(durationNanos, TimeUnit.NANOSECONDS);

    MDC.put("pipeline", pipelineName);
    MDC.put("run_no", String.valueOf(runNo));
    MDC.put("status", statusLabel);
    MDC.put("duration_ms", String.valueOf(TimeUnit.NANOSECONDS.toMillis(durationNanos)));
    log.info("Pipeline run completed: pipeline={}, runNo={}, status={}", pipelineName, runNo,
        statusLabel);
    MDC.remove("pipeline");
    MDC.remove("run_no");
    MDC.remove("status");
    MDC.remove("duration_ms");
  }

  /**
   * Iterates over every stage and job in the plan, running each job in Docker and
   * recording the outcome using the pre-created DB row IDs in {@code idMap}.
   *
   * <p>This method is intentionally synchronous. It is always invoked via
   * {@code Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())}
   * so it never blocks the R2DBC event-loop thread. Persistence calls inside
   * this method use {@code .block()} safely because the method already runs on
   * a bounded-elastic thread.
   *
   * <p>A job is skipped (without executing) when:
   * <ul>
   *   <li>An earlier job has already failed ({@code pipelineFailed == true}), or</li>
   *   <li>One or more of the job's declared dependencies did not complete
   *       successfully and are not marked {@code failures: true}.</li>
   * </ul>
   *
   * @param plan          the execution plan
   * @param workspacePath path to the cloned repository workspace
   * @param idMap         stage name → ({@code "__stageRunId__"} → stage DB id,
   *                      job name → job DB id); produced by
   *                      {@link ExecutionPersistenceService#preCreateStagesAndJobs}
   * @return the complete execution result
   */
  private ExecutionResult executeWithWorkspace(ExecutionPlan plan,
                                               Path workspacePath,
                                               Map<String, Map<String, Long>> idMap,
                                               String pipelineName,
                                               int runNo) {
    List<JobResult> jobResults = new ArrayList<>();
    Map<String, JobStatus> jobStatusMap = new HashMap<>();
    boolean pipelineFailed = false;
    String failedJobName = null;

    log.info("Starting pipeline execution: {} stage(s)", plan.getStages().size());

    for (StageExecution stage : plan.getStages()) {
      Map<String, Long> stageIds = idMap.getOrDefault(stage.getStageName(), Map.of());
      Long stageRunId = stageIds.get(STAGE_RUN_ID_KEY);
      boolean stageFailed = false;
      boolean stageSkipped = pipelineFailed;
      long stageStartNanos = System.nanoTime();

      Span stageSpan = tracer.nextSpan()
          .name("stage.execute")
          .tag("stage.name", stage.getStageName());
      try (Tracer.SpanInScope stageScope = tracer.withSpan(stageSpan.start())) {

        if (!stageSkipped) {
          persistenceService.markStageRunning(stageRunId).block();
        }

        Map<String, Job> jobsByName = new HashMap<>();
        for (Job job : stage.getJobs()) {
          jobsByName.put(job.getName(), job);
        }

        for (Job job : stage.getJobs()) {
          Long jobRunId = stageIds.get(job.getName());
          JobResult jobResult;
          long jobStartNanos = System.nanoTime();

          Span jobSpan = tracer.nextSpan()
              .name("job.execute")
              .tag("job.name", job.getName());
          try (Tracer.SpanInScope jobScope = tracer.withSpan(jobSpan.start())) {

            if (pipelineFailed || !canRun(job, jobStatusMap, jobsByName)) {
              jobResult = skippedResult(job.getName());
              log.info("Job '{}' skipped", job.getName());
            } else {
              MDC.put("pipeline", pipelineName);
              MDC.put("run_no", String.valueOf(runNo));
              MDC.put("stage", stage.getStageName());
              MDC.put("job", job.getName());
              try {
                persistenceService.markJobRunning(jobRunId).block();
                log.info("Executing job '{}'", job.getName());
                jobResult = runInDocker(job, workspacePath);
                log.info("Job '{}' finished: {}", job.getName(), jobResult.getStatus());

                if (jobResult.getStatus() == JobStatus.FAILED && !job.isFailures()) {
                  pipelineFailed = true;
                  stageFailed = true;
                  failedJobName = job.getName();
                }
              } finally {
                MDC.remove("pipeline");
                MDC.remove("run_no");
                MDC.remove("stage");
                MDC.remove("job");
              }
            }

            jobSpan.tag("job.status", jobResult.getStatus().name());
          } finally {
            jobSpan.end();
          }

          jobResults.add(jobResult);
          jobStatusMap.put(job.getName(), jobResult.getStatus());
          persistenceService.updateJobRun(jobRunId, toDbStatus(jobResult.getStatus())).block();
          Counter.builder("cicd.job.runs")
              .tag("pipeline", pipelineName)
              .tag("stage", stage.getStageName())
              .tag("job_name", job.getName())
              .tag("run_no", String.valueOf(runNo))
              .tag("status", toStatusLabel(jobResult.getStatus()))
              .register(meterRegistry)
              .increment();
          if (jobResult.getStatus() != JobStatus.SKIPPED) {
            Timer.builder("cicd.job.duration")
                .tag("pipeline", pipelineName)
                .tag("stage", stage.getStageName())
                .tag("job_name", job.getName())
                .tag("run_no", String.valueOf(runNo))
                .register(meterRegistry)
                .record(System.nanoTime() - jobStartNanos, TimeUnit.NANOSECONDS);
          }
        }

        ExecutionStatus stageStatus = (stageFailed || stageSkipped)
            ? ExecutionStatus.FAILED
            : ExecutionStatus.SUCCESS;
        persistenceService.updateStageRun(stageRunId, stageStatus).block();
        if (!stageSkipped) {
          Timer.builder("cicd.stage.duration")
              .tag("pipeline", pipelineName)
              .tag("stage", stage.getStageName())
              .tag("run_no", String.valueOf(runNo))
              .register(meterRegistry)
              .record(System.nanoTime() - stageStartNanos, TimeUnit.NANOSECONDS);
        }
        stageSpan.tag("stage.status", stageStatus.name());

      } finally {
        stageSpan.end();
      }
    }

    boolean success = !pipelineFailed;
    if (success) {
      log.info("All jobs completed successfully");
    }

    return ExecutionResult.builder()
        .jobResults(jobResults)
        .success(success)
        .failedJobName(failedJobName)
        .build();
  }

  /**
   * Delegates job execution to {@link DockerExecutor} and wraps any thrown
   * exception in a {@link JobStatus#FAILED} result so the caller never has to
   * handle exceptions.
   *
   * @param job           the job to execute
   * @param workspacePath path to the cloned repository workspace
   * @return the job result; never {@code null}
   */
  private JobResult runInDocker(Job job, Path workspacePath) {
    try {
      return dockerExecutor.executeJob(job, workspacePath);
    } catch (Exception e) {
      log.error("Docker error for job '{}': {}", job.getName(), e.getMessage(), e);
      return JobResult.builder()
          .jobName(job.getName())
          .status(JobStatus.FAILED)
          .output("Docker execution error: " + e.getMessage())
          .exitCode(1)
          .executionTime(Duration.ZERO)
          .build();
    }
  }

  /**
   * Builds a {@link JobStatus#SKIPPED} result for a job that was not executed.
   *
   * @param jobName the name of the skipped job
   * @return a skipped {@link JobResult}
   */
  private static JobResult skippedResult(String jobName) {
    return JobResult.builder()
        .jobName(jobName)
        .status(JobStatus.SKIPPED)
        .output(SKIPPED_MESSAGE)
        .exitCode(0)
        .executionTime(null)
        .build();
  }

  /**
   * Returns {@code true} if all of the job's declared dependencies are satisfied.
   *
   * <p>A job with no {@code needs} declaration is always eligible to run. A
   * dependency absent from {@code statusMap} is treated as
   * {@link JobStatus#SKIPPED}, which causes the dependent job to be skipped
   * unless the dependency is marked {@code failures: true}.
   *
   * @param job       the job whose eligibility is being checked
   * @param statusMap map of job name → completed status for jobs already run
   * @param jobsByName map of job name → job definition for the current stage
   * @return {@code true} if the job may execute
   */
  private boolean canRun(Job job, Map<String, JobStatus> statusMap, Map<String, Job> jobsByName) {
    List<String> needs = job.getNeeds();
    if (needs == null || needs.isEmpty()) {
      return true;
    }
    return needs.stream()
        .allMatch(dep -> {
          JobStatus status = statusMap.getOrDefault(dep, JobStatus.SKIPPED);
          if (status == JobStatus.COMPLETED) {
            return true;
          }
          Job depJob = jobsByName.get(dep);
          return depJob != null && depJob.isFailures();
        });
  }

  /**
   * Maps a {@link JobStatus} to the {@link ExecutionStatus} stored in the database.
   *
   * <p>Mapping rules:
   * <ul>
   *   <li>{@link JobStatus#COMPLETED} → {@link ExecutionStatus#SUCCESS}</li>
   *   <li>All other statuses → {@link ExecutionStatus#FAILED}</li>
   * </ul>
   *
   * @param status the job status to convert
   * @return the corresponding DB execution status
   */
  private static ExecutionStatus toDbStatus(JobStatus status) {
    return status == JobStatus.COMPLETED
        ? ExecutionStatus.SUCCESS
        : ExecutionStatus.FAILED;
  }

  /**
   * Maps a {@link JobStatus} to a short label string for use as a metric tag.
   *
   * @param status the job status to convert
   * @return {@code "success"}, {@code "failure"}, {@code "skipped"}, or the
   *         lower-cased status name for any other value
   */
  private static String toStatusLabel(JobStatus status) {
    return switch (status) {
      case COMPLETED -> "success";
      case FAILED -> "failure";
      case SKIPPED -> "skipped";
      default -> status.name().toLowerCase();
    };
  }

  /**
   * Carries the pipeline run entity and the pre-created stage/job id map through
   * the reactive chain so both are available when {@link #executeWithWorkspace}
   * is invoked.
   *
   * @param pipelineRun the saved pipeline run entity (with {@code id} and
   *                    {@code runNo} populated)
   * @param idMap       stage name → (key → DB id) map produced by
   *                    {@link ExecutionPersistenceService#preCreateStagesAndJobs}
   */
  private record RunContext(PipelineRunEntity pipelineRun,
                            Map<String, Map<String, Long>> idMap) {
  }
}
