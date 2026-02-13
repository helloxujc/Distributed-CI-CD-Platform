package edu.northeastern.cs7580.cicd.pipelinelib.api;

import edu.northeastern.cs7580.cicd.pipelinelib.internal.builder.ExecutionPlanBuilder;
import edu.northeastern.cs7580.cicd.pipelinelib.internal.services.PipelineDryRunService;
import edu.northeastern.cs7580.cicd.pipelinelib.internal.services.PipelineServiceImpl;
import edu.northeastern.cs7580.cicd.pipelinelib.internal.services.PipelineValidationService;
import edu.northeastern.cs7580.cicd.pipelinelib.internal.validators.JobValidator;
import edu.northeastern.cs7580.cicd.pipelinelib.internal.validators.NeedValidator;
import edu.northeastern.cs7580.cicd.pipelinelib.internal.validators.StageValidator;
import edu.northeastern.cs7580.cicd.pipelinelib.internal.validators.YamlValidator;

/**
 * Factory for creating PipelineService instances.
 */
public final class PipelineServiceFactory {

  /**
   * Creates a new PipelineService instance with default configuration.
   *
   * @return a fully configured PipelineService instance
   */
  public static PipelineService create() {
    // Wire up all dependencies
    YamlValidator yamlValidator = new YamlValidator();
    StageValidator stageValidator = new StageValidator();
    JobValidator jobValidator = new JobValidator();
    NeedValidator needValidator = new NeedValidator();

    ExecutionPlanBuilder executionPlanBuilder = new ExecutionPlanBuilder();

    PipelineValidationService validationService = new PipelineValidationService(
        yamlValidator,
        stageValidator,
        jobValidator,
        needValidator
    );

    PipelineDryRunService dryRunService = new PipelineDryRunService(
        validationService,
        executionPlanBuilder
    );

    return new PipelineServiceImpl(validationService, dryRunService);
  }

  public PipelineServiceFactory() {
    throw new UnsupportedOperationException("Factory class cannot be instantiated");
  }
}
