package edu.northeastern.cs7580.cicd.pipeline.validators;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;


/**
 * The {@code StageValidator} class validates stage-related rules and constraints
 * in CI/CD pipeline configurations. All stage validation operations are performed
 * through instances of this validator.
 *
 * <p>This validator ensures that pipeline stages meet all structural requirements
 * including existence, uniqueness, and non-emptiness. Stage validation occurs
 * after basic YAML structure validation and before job validation in the
 * validation pipeline.
 *
 * <p>The class {@code StageValidator} enforces the following rules:
 * <ul>
 *   <li>At least one stage must be defined (explicit or default)</li>
 *   <li>Stage names must be unique within the pipeline</li>
 *   <li>Every defined stage must have at least one job assigned to it</li>
 * </ul>
 *
 * <p>Here are some examples of validation scenarios:
 * <blockquote><pre>
 *     StageValidator validator = new StageValidator();
 *     Pipeline pipeline = ...;
 *     Path configFile = Path.of(".pipelines/default.yaml");
 *
 *     validator.validateStages(configFile, pipeline);
 * </pre></blockquote>
 *
 * <p>Example valid stage configuration:
 * <blockquote><pre>
 * stages:
 *   - build
 *   - test
 *   - deploy
 *
 * compile:
 *   - stage: build
 *   ...
 *
 * test-job:
 *   - stage: test
 *   ...
 *
 * deploy-job:
 *   - stage: deploy
 *   ...
 * </pre></blockquote>
 *
 * <p>Example invalid configuration (duplicate stage names):
 * <blockquote><pre>
 * stages:
 *   - build
 *   - test
 *   - build
 * </pre></blockquote>
 * Would throw: {@code "test.yaml:0:0: ERROR, Duplicate stage names found"}
 *
 * <p>Example invalid configuration (empty stage):
 * <blockquote><pre>
 * stages:
 *   - build
 *   - test
 *
 * build-job:
 *   - stage: build
 *   ...
 * </pre></blockquote>
 * Would throw: {@code "test.yaml:0:0: ERROR, Stage 'test' has no jobs defined"}
 *
 * <p>Validation failures result in {@link ValidationException} being thrown
 * with detailed error messages following the format:
 * {@code filename:line:column: ERROR, message}
 *
 * <p>Unless otherwise noted, passing a {@code null} argument to methods in
 * this class will cause a {@link NullPointerException} to be thrown.
 *
 * @author Blake Yang
 * @implNote This validator is stateless and can be safely used concurrently.
 *     When stages are not explicitly defined, the validator uses default stages
 *     from {@link Pipeline#getStagesOrDefault()}, which returns
 *     {@code ["build", "test", "docs"]}. The empty stage check ensures that
 *     every stage contributes to the pipeline execution.
 * @see YamlValidator
 * @see JobValidator
 * @see Pipeline
 * @see Pipeline#getStagesOrDefault()
 * @see ValidationException
 * @since 1.0.0
 */
@Component
public class StageValidator {

  /**
   * Validates all stages in the specified pipeline.
   *
   * <p>This method performs comprehensive validation of the pipeline's stage
   * configuration, ensuring that stages meet all structural requirements.
   * Validation includes checking for existence, uniqueness, and ensuring no
   * empty stages.
   *
   * <p>The validation process checks stages in the following order:
   * <ol>
   *   <li>Verify at least one stage exists (explicit or default)</li>
   *   <li>Verify all stage names are unique</li>
   *   <li>Verify every stage has at least one job assigned to it</li>
   * </ol>
   *
   * <p>If any validation rule is violated, processing halts immediately and a
   * {@link ValidationException} is thrown with a descriptive error message.
   *
   * <p>The method uses {@link Pipeline#getStagesOrDefault()} to retrieve stages,
   * which provides default stages {@code ["build", "test", "docs"]} if none are
   * explicitly defined. This ensures pipelines can omit the {@code stages} section
   * and rely on conventional defaults.
   *
   * <p>The empty stage check counts jobs assigned to each stage. A stage with
   * zero jobs indicates either a configuration error or an unused stage declaration
   * that should be removed. For example:
   * <blockquote><pre>
   * stages:
   *   - build
   *   - test
   *   - deploy
   *
   * build-job:
   *   - stage: build
   *   ...
   *
   * test-job:
   *   - stage: test
   *   ...
   * </pre></blockquote>
   * Would throw: {@code "ERROR, Stage 'deploy' has no jobs defined"}
   *
   * <p>The duplicate stage check uses a {@link Set} to detect repeated stage
   * names. Duplicates indicate configuration errors and must be resolved:
   * <blockquote><pre>
   * stages:
   *   - build
   *   - test
   *   - build
   * </pre></blockquote>
   * Would throw: {@code "ERROR, Duplicate stage names found"}
   *
   * @param filePath the path to the configuration file being validated, used for
   *     error reporting with file location information
   * @param pipeline the pipeline containing stages to validate
   *
   * @throws ValidationException if no stages exist, if duplicate stage names are
   *     found, or if any stage has no jobs assigned to it
   * @see Pipeline#getStagesOrDefault()
   * @see Pipeline#getJobs()
   * @see Job#getStage()
   */
  public void validateStages(Path filePath, Pipeline pipeline) {
    List<String> stages = pipeline.getStagesOrDefault();

    if (stages.isEmpty()) {
      throw new ValidationException(
          filePath + ":0:0: ERROR, At least 1 stage must be defined"
      );
    }

    Set<String> uniqueStages = new HashSet<>(stages);
    if (uniqueStages.size() != stages.size()) {
      throw new ValidationException(
          filePath + ":0:0: ERROR, Duplicate stage names found"
      );
    }

    Map<String, Integer> stageJobCount = new HashMap<>();
    for (String stage : stages) {
      stageJobCount.put(stage, 0);
    }

    for (Job job : pipeline.getJobs().values()) {
      String stage = job.getStage();
      stageJobCount.put(stage, stageJobCount.getOrDefault(stage, 0) + 1);
    }

    for (Map.Entry<String, Integer> entry : stageJobCount.entrySet()) {
      if (entry.getValue() == 0) {
        throw new ValidationException(
            filePath + ":0:0: ERROR, Stage '" + entry.getKey() + "' has no jobs defined"
        );
      }
    }
  }
}
