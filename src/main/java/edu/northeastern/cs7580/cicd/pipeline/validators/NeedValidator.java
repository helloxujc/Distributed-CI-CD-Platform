package edu.northeastern.cs7580.cicd.pipeline.validators;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * The {@code NeedValidator} class validates job dependency rules and constraints
 * in CI/CD pipeline configurations. All job dependency validation operations are
 * performed through instances of this validator.
 *
 * <p>This validator ensures that job dependencies ({@code needs} declarations)
 * are correctly specified and reference valid jobs within the same stage.
 * Dependency validation occurs after job validation in the validation pipeline,
 * ensuring that all referenced jobs exist before checking relationships.
 *
 * <p>The class {@code NeedValidator} enforces the following rules:
 * <ul>
 *   <li>If a {@code needs} list is specified, it must not be empty</li>
 *   <li>All jobs referenced in {@code needs} must exist in the pipeline</li>
 *   <li>All jobs referenced in {@code needs} must be in the same stage</li>
 *   <li>Dependencies must not form cycles within a stage</li>
 * </ul>
 *
 * <p>Here are some examples of validation scenarios:
 * <blockquote><pre>
 *     NeedValidator validator = new NeedValidator();
 *     Pipeline pipeline = ...;
 *     Path configFile = Path.of(".pipelines/default.yaml");
 *
 *     validator.validateNeeds(configFile, pipeline);
 * </pre></blockquote>
 *
 * <p>Example valid dependency configuration:
 * <blockquote><pre>
 * unit-tests:
 *   - stage: test
 *   - image: gradle:jdk21
 *   - script: gradle test
 *
 * integration-tests:
 *   - stage: test
 *   - image: gradle:jdk21
 *   - script: gradle integrationTest
 *   - needs: [unit-tests]
 * </pre></blockquote>
 *
 * <p>Example invalid dependency (circular):
 * <blockquote><pre>
 * job1:
 *   - stage: test
 *   - image: alpine:latest
 *   - script: echo "test"
 *   - needs: [job3]
 *
 * job2:
 *   - stage: test
 *   - image: alpine:latest
 *   - script: echo "test"
 *   - needs: [job1]
 *
 * job3:
 *   - stage: test
 *   - image: alpine:latest
 *   - script: echo "test"
 *   - needs: [job2]
 * </pre></blockquote>
 * Would throw: {@code "test.yaml:0:0: ERROR, Circular dependency detected
 * in stage 'test': job1 -> job3 -> job2 -> job1"}
 *
 * <p>Validation failures result in {@link ValidationException} being thrown
 * with detailed error messages following the format:
 * {@code filename:line:column: ERROR, message}
 *
 * <p>Unless otherwise noted, passing a {@code null} argument to methods in
 * this class will cause a {@link NullPointerException} to be thrown.
 *
 * @author Lelin Zheng, Blake Yang
 * @implNote This validator is stateless and can be safely used concurrently.
 *     Jobs without dependencies ({@code needs} is {@code null}) are skipped
 *     during validation. The same-stage constraint ensures that dependencies
 *     only control execution order within a stage, not across stage boundaries.
 *     Cycle detection uses depth-first search with path tracking to identify
 *     and report the complete cycle path when circular dependencies exist.
 * @see JobValidator
 * @see StageValidator
 * @see Pipeline
 * @see Job
 * @see Job#getNeeds()
 * @see ValidationException
 * @since 0.1.0
 */
@Component
public class NeedValidator {

  /**
   * Validates job dependencies in the specified pipeline.
   *
   * <p>This method performs comprehensive validation of all job dependency
   * declarations, ensuring that {@code needs} lists are properly formed and
   * reference valid jobs within the same stage. Additionally, it detects
   * circular dependencies within each stage. Jobs without dependencies
   * are skipped during validation.
   *
   * <p>The validation process checks each job's dependencies in the following order:
   * <ol>
   *   <li>Skip jobs with {@code null} needs (no dependencies)</li>
   *   <li>Verify needs list is not empty</li>
   *   <li>Verify each referenced job exists in the pipeline</li>
   *   <li>Verify each referenced job is in the same stage</li>
   *   <li>Detect circular dependencies within each stage</li>
   * </ol>
   *
   * <p>The same-stage constraint is enforced because stages execute sequentially.
   * All jobs in stage N complete before any job in stage N+1 begins, making
   * cross-stage dependencies unnecessary and semantically invalid. Within a stage,
   * the {@code needs} declaration controls execution order.
   *
   * <p>Circular dependency detection is performed per-stage using depth-first
   * search. If a cycle is found, the complete cycle path is included in the
   * error message to aid debugging. For example:
   * <blockquote><pre>
   * "Circular dependency detected in stage 'test': job1 -> job2 -> job3 -> job1"
   * </pre></blockquote>
   *
   * <p>Example valid dependency within same stage:
   * <blockquote><pre>
   * checkstyle:
   *   - stage: analyze
   *   - image: gradle:jdk21
   *   - script: gradle checkstyle
   *
   * spotbugs:
   *   - stage: analyze
   *   - image: gradle:jdk21
   *   - script: gradle spotbugs
   *   - needs: [checkstyle]
   * </pre></blockquote>
   *
   * <p>Example invalid dependency (cross-stage):
   * <blockquote><pre>
   * build:
   *   - stage: build
   *   - script: gradle build
   *
   * test:
   *   - stage: test
   *   - script: gradle test
   *   - needs: [build]
   * </pre></blockquote>
   * Would throw: {@code "ERROR, Job 'test' needs 'build' from different stage"}
   *
   * @param filePath the path to the configuration file being validated, used for
   *     error reporting with file location information
   * @param pipeline the pipeline containing jobs with potential dependencies
   *
   * @throws ValidationException if any dependency rule is violated, including
   *     empty needs lists, references to non-existent jobs, cross-stage
   *     dependencies, or circular dependencies
   * @see Job#getNeeds()
   * @see Pipeline#getJobs()
   * @see #detectCycles(Path, String, List, Map)
   */
  public void validateNeeds(Path filePath, Pipeline pipeline) {
    Map<String, Job> jobs = pipeline.getJobs();

    Map<String, List<String>> stageJobs = new HashMap<>();
    for (Job job : jobs.values()) {
      stageJobs.computeIfAbsent(job.getStage(), k -> new ArrayList<>())
          .add(job.getName());
    }

    for (Job job : jobs.values()) {
      if (job.getNeeds() == null) {
        continue;
      }

      List<String> needs = job.getNeeds();

      if (needs.isEmpty()) {
        throw new ValidationException(
            filePath + ":0:0: ERROR, Job '" + job.getName()
                + "' needs must be non-empty list"
        );
      }

      for (String neededJobName : needs) {
        if (!jobs.containsKey(neededJobName)) {
          throw new ValidationException(
              filePath + ":0:0: ERROR, Job '" + job.getName()
                  + "' needs undefined job '" + neededJobName + "'"
          );
        }

        Job neededJob = jobs.get(neededJobName);
        if (!neededJob.getStage().equals(job.getStage())) {
          throw new ValidationException(
              filePath + ":0:0: ERROR, Job '" + job.getName()
                  + "' needs '" + neededJobName + "' from different stage"
          );
        }
      }
    }

    for (Map.Entry<String, List<String>> entry : stageJobs.entrySet()) {
      String stage = entry.getKey();
      List<String> jobsInStage = entry.getValue();
      detectCycles(filePath, stage, jobsInStage, jobs);
    }
  }

  private void detectCycles(
      Path filePath,
      String stage,
      List<String> jobNames,
      Map<String, Job> allJobs
  ) {
    Map<String, List<String>> graph = new HashMap<>();
    for (String jobName : jobNames) {
      Job job = allJobs.get(jobName);
      List<String> dependencies = job.getNeeds() != null ? job.getNeeds() : List.of();
      graph.put(jobName, dependencies);
    }

    Optional<List<String>> cycle = detectCyclePath(graph);
    if (cycle.isPresent()) {
      String path = String.join(" -> ", cycle.get());
      throw new ValidationException(
          filePath + ":0:0: ERROR, Circular dependency detected in stage '" + stage + "': " + path
      );
    }
  }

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

  private Optional<List<String>> dfs(String node, Map<String, List<String>> graph,
                                     Set<String> visited, Set<String> inStack,
                                     Deque<String> stack) {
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
