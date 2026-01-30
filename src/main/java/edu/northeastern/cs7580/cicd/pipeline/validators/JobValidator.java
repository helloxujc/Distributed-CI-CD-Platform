package edu.northeastern.cs7580.cicd.pipeline.validators;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * The {@code JobValidator} class validates job-related rules and constraints
 * in CI/CD pipeline configurations. All job validation operations are performed
 * through instances of this validator.
 *
 * <p>This validator ensures that jobs meet all structural and semantic requirements
 * including unique naming, presence of required fields, valid stage assignments,
 * and correct script types. Job validation occurs after stage validation in the
 * validation pipeline.
 *
 * <p>The class {@code JobValidator} enforces the following rules:
 * <ul>
 *   <li>Job names must be unique within a pipeline</li>
 *   <li>Each job must specify a stage, image, and script</li>
 *   <li>Job stages must reference defined stages in the pipeline</li>
 *   <li>Script fields must be either String or List of Strings</li>
 * </ul>
 *
 * <p>Here are some examples of validation scenarios:
 * <blockquote><pre>
 *     JobValidator validator = new JobValidator();
 *     Pipeline pipeline = ...;
 *     Path configFile = Path.of(".pipelines/default.yaml");
 *
 *     validator.validateJobs(configFile, pipeline);
 * </pre></blockquote>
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
 *     The duplicate job name check provides defensive programming against
 *     future changes to YAML parsing, though current YAML and Map semantics
 *     prevent duplicate keys at the parsing level.
 * @see StageValidator
 * @see NeedValidator
 * @see Pipeline
 * @see Job
 * @see ValidationException
 * @since 0.1.0
 */
@Component
public class JobValidator {

  /**
   * Validates all jobs in the specified pipeline.
   *
   * <p>This method performs comprehensive validation of all jobs defined in the
   * pipeline, ensuring they meet structural and semantic requirements. Validation
   * includes checking for unique names, required fields, valid stage assignments,
   * and correct script types.
   *
   * <p>The validation process checks each job in the following order:
   * <ol>
   *   <li>Verify job name uniqueness</li>
   *   <li>Verify presence of required fields (stage, image, script)</li>
   *   <li>Verify job's stage exists in pipeline's stage list</li>
   *   <li>Verify script is either String or List type</li>
   * </ol>
   *
   * <p>If any validation rule is violated, processing halts immediately and a
   * {@link ValidationException} is thrown with a descriptive error message.
   *
   * <p>Example valid configuration:
   * <blockquote><pre>
   * compile:
   *   - stage: build
   *   - image: gradle:jdk21
   *   - script: gradle build
   * </pre></blockquote>
   *
   * <p>Example invalid configuration (missing image):
   * <blockquote><pre>
   * compile:
   *   - stage: build
   *   - script: gradle build
   * </pre></blockquote>
   * Would throw: {@code "test.yaml:0:0: ERROR, Job 'compile' missing required 'image'"}
   *
   * @param filePath the path to the configuration file being validated, used for
   *     error reporting with file location information
   * @param pipeline the pipeline containing jobs to validate
   *
   * @throws ValidationException if any job fails validation, including duplicate
   *     names, missing required fields, undefined stage references, or invalid
   *     script types
   * @see #validateRequiredField(Path, String, String, Object)
   * @see Job
   * @see Pipeline#getJobs()
   * @see Pipeline#getStagesOrDefault()
   */
  public void validateJobs(Path filePath, Pipeline pipeline) {
    Map<String, Job> jobs = pipeline.getJobs();
    Set<String> jobNames = new HashSet<>();
    List<String> stages = pipeline.getStagesOrDefault();

    for (Map.Entry<String, Job> entry : jobs.entrySet()) {
      String jobName = entry.getKey();
      Job job = entry.getValue();

      if (jobNames.contains(jobName)) {
        throw new ValidationException(
            filePath + ":0:0: ERROR, Duplicate job name '" + jobName + "'"
        );
      }
      jobNames.add(jobName);

      validateRequiredField(filePath, jobName, "stage", job.getStage());
      validateRequiredField(filePath, jobName, "image", job.getImage());
      validateRequiredField(filePath, jobName, "script", job.getScript());

      if (!stages.contains(job.getStage())) {
        throw new ValidationException(
            filePath + ":0:0: ERROR, Job '" + jobName
                + "' assigned to undefined stage '" + job.getStage() + "'"
        );
      }

      if (!(job.getScript() instanceof String || job.getScript() instanceof List)) {
        throw new ValidationException(
            filePath + ":0:0: ERROR, Job '" + jobName
                + "' script must be String or List<String>"
        );
      }
    }
  }

  /**
   * Validates that a required field is not null.
   *
   * <p>This method checks whether a required job field has a non-null value.
   * Required fields include {@code stage}, {@code image}, and {@code script}.
   * If a required field is missing (null), a {@link ValidationException} is
   * thrown with a message identifying the job and missing field.
   *
   * <p>The error message follows the IDE-friendly format, enabling quick
   * navigation to the problematic configuration. For example:
   * <blockquote><pre>
   *     ".pipelines/default.yaml:0:0: ERROR, Job 'compile' missing required 'image'"
   * </pre></blockquote>
   *
   * <p>This method is called for each required field during job validation,
   * ensuring all necessary information is present before pipeline execution.
   *
   * @param filePath the path to the configuration file being validated
   * @param jobName the name of the job being validated
   * @param fieldName the name of the required field being checked
   *     (e.g., "stage", "image", "script")
   * @param value the value of the field to validate
   *
   * @throws ValidationException if the field value is {@code null}
   * @see #validateJobs(Path, Pipeline)
   */
  private void validateRequiredField(Path filePath, String jobName,
                                     String fieldName, Object value) {
    if (value == null) {
      throw new ValidationException(
          filePath + ":0:0: ERROR, Job '" + jobName
              + "' missing required '" + fieldName + "'"
      );
    }
  }
}
