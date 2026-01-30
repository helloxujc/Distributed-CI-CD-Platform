package edu.northeastern.cs7580.cicd.pipeline;

import edu.northeastern.cs7580.cicd.common.error.ValidationError;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates the {@code needs} relationships between jobs in a pipeline.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>If {@code needs} is present for a job, it must be a non-empty list.</li>
 *   <li>Each entry in {@code needs} must reference an existing job name.</li>
 *   <li>All needed jobs must be in the same stage as the dependent job.</li>
 *   <li>Detects cycles in the {@code needs} graph <b>within each stage</b>
 *   and reports the cycle path.</li>
 * </ul>
 *
 * <p>This validator is pure and returns a list of validation errors.
 */
public class NeedsValidator {

  /**
   * Validates {@code needs} constraints across all jobs and performs per-stage cycle detection.
   *
   * <p>Validation rules:
   * <ul>
   *   <li>{@code needs: []} produces a {@code NEEDS_EMPTY} error.</li>
   *   <li>Unknown job references produce a {@code NEEDS_UNDEFINED_JOB} error.</li>
   *   <li>Cross-stage dependencies produce a {@code NEEDS_CROSS_STAGE} error.</li>
   *   <li>Cycles within a stage produce a {@code NEEDS_CYCLE} error with a path formatted like
   *   {@code J1 -> J2 -> ... -> J1}.</li>
   * </ul>
   *
   * @param jobs jobs to validate; job names are expected to be unique
   * @return list of validation errors; empty if no issues are found
   * @throws IllegalStateException if duplicate job names exist (due to {@code Collectors.toMap}
   *                               duplicate keys)
   */
  public List<ValidationError> validateNeeds(List<JobView> jobs) {
    List<ValidationError> errors = new ArrayList<>();
    Map<String, JobView> jobsByName = jobs.stream()
        .collect(Collectors.toMap(JobView::name, j -> j));

    for (JobView job : jobs) {
      List<String> needs = job.needs();

      if (needs == null) {
        continue;
      }
      if (needs.isEmpty()) {
        errors.add(new ValidationError("NEEDS_EMPTY", "Job '"
            + job.name()
            + "' has needs: [] but needs must be a non-empty list if present."));
      }
      for (String need : needs) {
        JobView dependencyJob = jobsByName.get(need);
        if (dependencyJob == null) {
          errors.add(new ValidationError("NEEDS_UNDEFINED_JOB", "Job '"
              + job.name()
              + "' has needs on undefined job '"
              + need
              + "'."
          ));
          continue;
        }
        if (!dependencyJob.stage().equals(job.stage())) {
          errors.add(new ValidationError(
              "NEEDS_CROSS_STAGE",
              "Job '"
                  + job.name()
                  + "' (stage '"
                  + job.stage()
                  + "') needs job '"
                  + dependencyJob.name()
                  + "' (stage '"
                  + dependencyJob.stage()
                  + "'), but needs must stay within the same stage."
          ));
        }
      }
    }

    // Cycle Detection
    Map<String, List<JobView>> jobsByStage = jobs.stream()
        .collect(Collectors.groupingBy(JobView::stage)); // stage -> List<JobView>

    for (Map.Entry<String, List<JobView>> entry : jobsByStage.entrySet()) {
      String stage = entry.getKey();
      List<JobView> stageJobs = entry.getValue();

      // Build adjacency list for the graph
      Map<String, List<String>> graph = new HashMap<>();
      for (JobView job : stageJobs) {
        List<String> deps = job.needs();
        if (deps == null) {
          deps = List.of();
        }

        List<String> filtered = deps.stream()
            .filter(jobsByName::containsKey)
            .filter(depName -> Objects.equals(jobsByName.get(depName).stage(), stage))
            .toList();

        graph.put(job.name(), filtered);
      }

      Optional<List<String>> cycle = detectCyclePath(graph);
      if (cycle.isPresent()) {
        String path = String.join(" -> ", cycle.get());
        errors.add(new ValidationError(
            "NEEDS_CYCLE",
            "Cycle detected in stage '"
                + stage
                + "': "
                + path
        ));
      }
    }

    return errors;
  }

  /**
   * Detects a cycle in a directed graph and returns an explicit cycle path.
   *
   * <p>The graph is represented as an adjacency list: {@code node -> list of dependency nodes}.
   * If a cycle is found, the returned path begins at the first repeated node and ends by repeating
   * that node again (e.g., {@code [J1, J2, J3, J1]}).
   *
   * @param graph adjacency list of a directed graph
   * @return an {@link Optional} containing a cycle path if a cycle exists; otherwise
   *         {@link Optional#empty()}
   */

  private Optional<List<String>> detectCyclePath(Map<String, List<String>> graph) {
    Set<String> visited = new HashSet<>();
    Set<String> inStack = new HashSet<>();
    Deque<String> stack = new ArrayDeque<>();

    for (String node : graph.keySet()) {
      if (!visited.contains(node)) {
        Optional<List<String>> cycle = dfs(node, graph, visited, inStack, stack);
        if (cycle.isPresent()) {
          return cycle;
        }
      }
    }
    return Optional.empty();
  }

  private Optional<List<String>> dfs(
      String node,
      Map<String, List<String>> graph,
      Set<String> visited,
      Set<String> inStack,
      Deque<String> stack
  ) {
    visited.add(node);
    inStack.add(node);
    stack.addLast(node);

    for (String next : graph.getOrDefault(node, List.of())) {
      if (!visited.contains(next)) {
        Optional<List<String>> cycle = dfs(next, graph, visited, inStack, stack);
        if (cycle.isPresent()) {
          return cycle;
        }
      } else if (inStack.contains(next)) {
        return Optional.of(extractCycle(stack, next));
      }
    }

    stack.removeLast();
    inStack.remove(node);
    return Optional.empty();
  }

  private List<String> extractCycle(Deque<String> stack, String cycleStart) {
    List<String> path = new ArrayList<>(stack);

    int startIdx = path.indexOf(cycleStart);
    List<String> cycle = new ArrayList<>(path.subList(startIdx, path.size()));
    cycle.add(cycleStart);
    return cycle;
  }

}
