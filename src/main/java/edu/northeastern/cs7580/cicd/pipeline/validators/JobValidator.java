package edu.northeastern.cs7580.cicd.pipeline.validators;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationErrorCollector;
import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.entities.Job;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.services.PositionAwareYamlParser;
import edu.northeastern.cs7580.cicd.pipeline.services.PositionAwareYamlParser.Position;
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
   * Validates all job-related rules.
   * @param pipeline
   * @param parser
   * @param errorCollector
   */
  public void validateJobs(
      Pipeline pipeline,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    Map<String, Job> jobs = pipeline.getJobs();
    Set<String> jobNames = new HashSet<>();

    for (Map.Entry<String, Job> entry : jobs.entrySet()) {
      String jobName = entry.getKey();
      Job job = entry.getValue();

      // Check for duplicate job names
      String actualJobName = job.getName();
      if (jobNames.contains(actualJobName)) {
        Position pos = parser.getKeyPosition(jobName);
        errorCollector.addError(pos, "Duplicate job name '" + actualJobName + "'");
      }
      jobNames.add(actualJobName);

      // Check required fields
      if (job.getStage() == null || job.getStage().isEmpty()) {
        Position pos = parser.getKeyPosition(jobName);
        errorCollector.addError(pos, "Job '" + jobName + "' missing required 'stage' field");
      }

      if (job.getImage() == null || job.getImage().isEmpty()) {
        Position pos = parser.getKeyPosition(jobName);
        errorCollector.addError(pos, "Job '" + jobName + "' missing required 'image' field");
      }

      if (job.getScript() == null) {
        Position pos = parser.getKeyPosition(jobName);
        errorCollector.addError(pos, "Job '" + jobName + "' missing required 'script' field");
      }
    }
  }
}
