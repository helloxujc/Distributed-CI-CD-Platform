package edu.northeastern.cs7580.cicd.cli.clients;

import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunRequestDto;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunResponseDto;

/**
 * Abstraction for starting pipeline executions.
 */
public interface PipelineExecutionClient {

  /**
   * Executes a pipeline remotely.
   *
   * @param request execution request
   * @return execution response
   * @throws Exception if execution fails
   */
  RunResponseDto executePipeline(RunRequestDto request) throws Exception;
}