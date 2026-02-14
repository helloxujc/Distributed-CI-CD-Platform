package edu.northeastern.cs7580.cicd.executionservice.controller;

import edu.northeastern.cs7580.cicd.executionservice.dto.RunRequestDto;
import edu.northeastern.cs7580.cicd.executionservice.dto.RunResponseDto;
import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionResult;
import edu.northeastern.cs7580.cicd.executionservice.service.ExecutionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/execution")
public class ExecutionController {

  private final ExecutionService executionService;

  @Autowired
  public ExecutionController(ExecutionService executionService) {
    this.executionService = executionService;
  }

  /**
   * POST /api/v1/execution/run
   * Starts a pipeline execution.
   */
  @PostMapping("/run")
  public ResponseEntity<RunResponseDto> runPipeline(
      @RequestBody RunRequestDto request) {
    // Validate request (name XOR file)
    // Load/parse pipeline
    // Create ExecutionPlan
    // Call executionService.executeSequential()
    // Return response with runId, status
  }

  /**
   * GET /api/v1/execution/status/{runId}
   * Gets execution status (optional for now).
   */
  @GetMapping("/status/{runId}")
  public ResponseEntity<ExecutionResult> getStatus(@PathVariable long runId) {
    // Future enhancement
  }
}
