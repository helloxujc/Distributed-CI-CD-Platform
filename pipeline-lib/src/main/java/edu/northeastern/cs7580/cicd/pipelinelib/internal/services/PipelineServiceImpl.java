package edu.northeastern.cs7580.cicd.pipelinelib.internal.services;

import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineService;
import edu.northeastern.cs7580.cicd.pipelinelib.api.PipelineServiceFactory;
import edu.northeastern.cs7580.cicd.pipelinelib.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipelinelib.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipelinelib.model.Pipeline;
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
  private final PipelineDryRunService dryRunService;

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
    return dryRunService.buildExecutionPlan(configFile);
  }

}
