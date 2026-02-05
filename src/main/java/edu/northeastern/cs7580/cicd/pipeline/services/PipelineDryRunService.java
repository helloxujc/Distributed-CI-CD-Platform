package edu.northeastern.cs7580.cicd.pipeline.services;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.builder.ExecutionPlanBuilder;
import edu.northeastern.cs7580.cicd.pipeline.entities.ExecutionPlan;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import java.io.IOException;
import java.nio.file.Path;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PipelineDryRunService {
  private final PipelineValidationService validationService;
  private final ExecutionPlanBuilder executionPlanBuilder;

   public ExecutionPlan buildExecutionPlan(Path configFile)
       throws ValidationException, IOException {
     // 1. Validate and parse (reuse validation service)
     Pipeline pipeline = validationService.validateAndParse(configFile);

     // 2. Build execution plan
     return executionPlanBuilder.build(pipeline);
   }
}
