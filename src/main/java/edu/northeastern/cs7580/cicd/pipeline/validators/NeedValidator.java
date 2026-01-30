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
 * Validator for job dependency (needs) rules and constraints.
 */
@Slf4j
@Component
public class NeedValidator {

  /**
   * Validates all job dependency rules.
   */
  public void validateNeeds(
      Path filePath,
      Pipeline pipeline,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    Map<String, Job> jobs = pipeline.getJobs();

    for (Map.Entry<String, Job> entry : jobs.entrySet()) {
      String jobName = entry.getKey();
      Job job = entry.getValue();
      List<String> needs = job.getNeeds();

      if (needs == null || needs.isEmpty()) {
        continue; // No dependencies, skip
      }

      // Validate needs is not empty list
      validateNonEmptyNeedsList(jobName, needs, parser, errorCollector);

      // Validate all referenced jobs exist
      validateReferencedJobsExist(jobName, job, needs, jobs, parser, errorCollector);

      // Validate all needs are in the same stage
      validateSameStage(jobName, job, needs, jobs, parser, errorCollector);
    }

    // Validate no circular dependencies
    validateNoCycles(jobs, parser, errorCollector);
  }

  /**
   * Validates that needs list is not empty.
   */
  private void validateNonEmptyNeedsList(
      String jobName,
      List<String> needs,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    if (needs.isEmpty()) {
      Position pos = parser.getKeyPosition(jobName);
      errorCollector.addError(pos,
          "Job '" + jobName + "' has empty 'needs' list");
    }
  }

  /**
   * Validates that all referenced jobs exist.
   */
  private void validateReferencedJobsExist(
      String jobName,
      Job job,
      List<String> needs,
      Map<String, Job> allJobs,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    for (int i = 0; i < needs.size(); i++) {
      String neededJob = needs.get(i);

      if (!allJobs.containsKey(neededJob)) {
        // Try to get position of the specific needs item
        Position pos = parser.getValuePosition(jobName + "[?].needs[" + i + "]");
        if (pos == null) {
          pos = parser.getKeyPosition(jobName);
        }
        errorCollector.addError(pos,
            "Job '" + jobName + "' references non-existent job '" + neededJob + "' in 'needs'");
      }
    }
  }

  /**
   * Validates that all needs are in the same stage.
   */
  private void validateSameStage(
      String jobName,
      Job job,
      List<String> needs,
      Map<String, Job> allJobs,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    String jobStage = job.getStage();

    for (String neededJob : needs) {
      Job neededJobObj = allJobs.get(neededJob);

      if (neededJobObj != null) {
        String neededJobStage = neededJobObj.getStage();

        if (!jobStage.equals(neededJobStage)) {
          Position pos = parser.getKeyPosition(jobName);
          errorCollector.addError(pos,
              "Job '" + jobName + "' (stage: '" + jobStage + "') cannot depend on job '" +
                  neededJob + "' (stage: '" + neededJobStage + "'). Dependencies must be in the same stage");
        }
      }
    }
  }

  /**
   * Validates that there are no circular dependencies.
   */
  private void validateNoCycles(
      Map<String, Job> jobs,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    // Build dependency graph
    Map<String, List<String>> graph = new HashMap<>();
    for (Map.Entry<String, Job> entry : jobs.entrySet()) {
      String jobName = entry.getKey();
      List<String> needs = entry.getValue().getNeeds();
      graph.put(jobName, needs == null ? new ArrayList<>() : new ArrayList<>(needs));
    }

    // Check for cycles using DFS
    Set<String> visited = new HashSet<>();
    Set<String> recursionStack = new HashSet<>();

    for (String jobName : graph.keySet()) {
      if (!visited.contains(jobName)) {
        List<String> cycle = detectCycle(jobName, graph, visited, recursionStack, new ArrayList<>());
        if (cycle != null) {
          // Found a cycle, report it
          String cycleString = String.join(" -> ", cycle) + " -> " + cycle.get(0);
          Position pos = parser.getKeyPosition(jobName);
          errorCollector.addError(pos,
              "Cycle detected in 'needs' requirements: " + cycleString);
          return; // Report only the first cycle found
        }
      }
    }
  }

  /**
   * Detects cycles in the dependency graph using DFS.
   *
   * @return List of job names forming the cycle, or null if no cycle
   */
  private List<String> detectCycle(
      String node,
      Map<String, List<String>> graph,
      Set<String> visited,
      Set<String> recursionStack,
      List<String> path) {

    visited.add(node);
    recursionStack.add(node);
    path.add(node);

    List<String> neighbors = graph.get(node);
    if (neighbors != null) {
      for (String neighbor : neighbors) {
        if (!visited.contains(neighbor)) {
          List<String> cycle = detectCycle(neighbor, graph, visited, recursionStack, new ArrayList<>(path));
          if (cycle != null) {
            return cycle;
          }
        } else if (recursionStack.contains(neighbor)) {
          // Found a cycle
          int cycleStart = path.indexOf(neighbor);
          return new ArrayList<>(path.subList(cycleStart, path.size()));
        }
      }
    }

    recursionStack.remove(node);
    return null;
  }
}