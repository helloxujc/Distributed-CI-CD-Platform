package edu.northeastern.cs7580.cicd.pipeline.api;

import edu.northeastern.cs7580.cicd.pipeline.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.model.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipeline.model.Pipeline;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Public API for pipeline validation and execution planning.
 */
public interface PipelineService {

  /**
   * Validates a pipeline configuration file.
   *
   * @param configFile the path to the pipeline configuration file
   * @return a validated Pipeline object
   * @throws ValidationException if the pipeline configuration is invalid
   */
  Pipeline validatePipeline(Path configFile) throws ValidationException;

  /**
   * Validates all pipeline configuration files in a directory.
   *
   * @param directory the directory containing pipeline configuration files
   * @throws ValidationException if any pipeline is invalid or if duplicate
   *     pipeline names are detected
   */
  void validateDirectory(Path directory) throws ValidationException;

  /**
   * Creates an execution plan for a pipeline configuration file.
   *
   * @param configFile the path to the pipeline configuration file
   * @return an ExecutionPlan ready for execution
   * @throws ValidationException if the pipeline configuration is invalid
   */
  ExecutionPlan createExecutionPlan(Path configFile) throws ValidationException;

}

