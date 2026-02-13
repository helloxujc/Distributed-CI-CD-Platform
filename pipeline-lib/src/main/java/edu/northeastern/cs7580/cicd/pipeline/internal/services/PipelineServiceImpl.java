package edu.northeastern.cs7580.cicd.pipeline.internal.services;

import edu.northeastern.cs7580.cicd.pipeline.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipeline.api.PipelineServiceFactory;
import edu.northeastern.cs7580.cicd.pipeline.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.internal.builder.ExecutionPlanBuilder;
import edu.northeastern.cs7580.cicd.pipeline.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipeline.model.Pipeline;
import lombok.RequiredArgsConstructor;

import java.nio.file.Path;

/**
 * Default implementation of PipelineService.
 *
 * <p>This class is internal and should not be used directly by consumers.
 * Use {@link PipelineServiceFactory}
 * to obtain instances instead.
 *
 * <p><b>INTERNAL API - Do not use directly.</b> This implementation is subject
 * to change without notice. External code should only depend on the
 * {@link PipelineService} interface.
 *
 * @see PipelineService
 * @see PipelineServiceFactory
 */
@RequiredArgsConstructor
public class PipelineServiceImpl implements PipelineService {

  private final PipelineValidationService validationService;
  private final ExecutionPlanBuilder executionPlanBuilder;

  @Override
  public Pipeline validatePipeline(Path configFile) throws ValidationException {
    return validationService.validateAndParse(configFile);
  }

  @Override
  public void validateDirectory(Path directory) throws ValidationException {
    validationService.validateDirectory(directory);
  }

  @Override
  public ExecutionPlan createExecutionPlan(Path configFile) throws ValidationException {
    Pipeline pipeline = validationService.validateAndParse(configFile);
    return executionPlanBuilder.build(pipeline);
  }
}
