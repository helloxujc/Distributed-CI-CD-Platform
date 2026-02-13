package edu.northeastern.cs7580.cicd.pipeline.api;

import edu.northeastern.cs7580.cicd.pipeline.internal.builder.ExecutionPlanBuilder;
import edu.northeastern.cs7580.cicd.pipeline.internal.services.PipelineDryRunService;
import edu.northeastern.cs7580.cicd.pipeline.internal.services.PipelineServiceImpl;
import edu.northeastern.cs7580.cicd.pipeline.internal.services.PipelineValidationService;
import edu.northeastern.cs7580.cicd.pipeline.internal.validators.JobValidator;
import edu.northeastern.cs7580.cicd.pipeline.internal.validators.NeedValidator;
import edu.northeastern.cs7580.cicd.pipeline.internal.validators.StageValidator;
import edu.northeastern.cs7580.cicd.pipeline.internal.validators.YamlValidator;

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

  private PipelineServiceFactory() {
    throw new UnsupportedOperationException("Factory class cannot be instantiated");
  }
}
