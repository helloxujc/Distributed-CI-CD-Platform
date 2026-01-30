package edu.northeastern.cs7580.cicd.pipeline.validators;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationErrorCollector;
import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.services.PositionAwareYamlParser;
import edu.northeastern.cs7580.cicd.pipeline.services.PositionAwareYamlParser.Position;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.*;

/**
 * Validator for stage-related rules and constraints.
 */
@Slf4j
@Component
public class StageValidator {

  private static final List<String> DEFAULT_STAGES = List.of("build", "test", "docs");

  /**
   * Validates all stage-related rules.
   */
  public void validateStages(
      Path filePath,
      Pipeline pipeline,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    List<String> stages = pipeline.getStages();

    // If no stages defined, use default stages
    if (stages == null || stages.isEmpty()) {
      stages = DEFAULT_STAGES;
      log.debug("No stages defined, using default stages: {}", DEFAULT_STAGES);
    }

    // Check for duplicate stage names
    validateUniqueStageNames(stages, parser, errorCollector);

    // Check that all stages have at least one job
    validateNoEmptyStages(filePath, pipeline, stages, parser, errorCollector);

    // Validate that all jobs reference valid stages
    validateJobStageReferences(filePath, pipeline, stages, parser, errorCollector);
  }

  /**
   * Validates that stage names are unique.
   */
  private void validateUniqueStageNames(
      List<String> stages,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    Set<String> seenStages = new HashSet<>();

    for (int i = 0; i < stages.size(); i++) {
      String stage = stages.get(i);

      if (seenStages.contains(stage)) {
        Position pos = parser.getValuePosition("stages[" + i + "]");
        errorCollector.addError(pos, "Duplicate stage name '" + stage + "'");
      }

      seenStages.add(stage);
    }
  }

  /**
   * Validates that no stages are empty (all stages have at least one job).
   */
  private void validateNoEmptyStages(
      Path filePath,
      Pipeline pipeline,
      List<String> stages,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    Map<String, Job> jobs = pipeline.getJobs();

    // Count jobs per stage
    Map<String, Integer> jobCountPerStage = new HashMap<>();
    for (String stage : stages) {
      jobCountPerStage.put(stage, 0);
    }

    for (Job job : jobs.values()) {
      String jobStage = job.getStage();
      if (jobStage != null && jobCountPerStage.containsKey(jobStage)) {
        jobCountPerStage.put(jobStage, jobCountPerStage.get(jobStage) + 1);
      }
    }

    // Report empty stages
    for (int i = 0; i < stages.size(); i++) {
      String stage = stages.get(i);
      if (jobCountPerStage.get(stage) == 0) {
        Position pos = parser.getValuePosition("stages[" + i + "]");
        errorCollector.addError(pos,
            "Stage '" + stage + "' has no jobs assigned to it");
      }
    }
  }

  /**
   * Validates that all jobs reference valid stages.
   */
  private void validateJobStageReferences(
      Path filePath,
      Pipeline pipeline,
      List<String> stages,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    Set<String> validStages = new HashSet<>(stages);
    Map<String, Job> jobs = pipeline.getJobs();

    for (Map.Entry<String, Job> entry : jobs.entrySet()) {
      String jobName = entry.getKey();
      Job job = entry.getValue();
      String jobStage = job.getStage();

      if (jobStage != null && !validStages.contains(jobStage)) {
        Position pos = parser.getValuePosition(jobName + "[0].stage");
        if (pos == null) {
          pos = parser.getKeyPosition(jobName);
        }
        errorCollector.addError(pos,
            "Job '" + jobName + "' references unknown stage '" + jobStage + "'");
      }
    }
  }
}
