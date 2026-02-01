package edu.northeastern.cs7580.cicd.pipeline.validators;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationErrorCollector;
import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.entities.Pipeline;
import edu.northeastern.cs7580.cicd.pipeline.entities.PipelineMetadata;
import edu.northeastern.cs7580.cicd.pipeline.services.PositionAwareYamlParser;
import edu.northeastern.cs7580.cicd.pipeline.services.PositionAwareYamlParser.Position;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * The {@code YamlValidator} class validates basic YAML structure and required
 * fields in CI/CD pipeline configuration files. All fundamental structure
 * validation operations are performed through instances of this validator.
 *
 * <p>This validator ensures that pipeline configuration files contain the
 * minimum required structure before detailed validation proceeds. It verifies
 * the presence of essential sections and validates data types for critical
 * fields using position-aware parsing to provide precise error locations.
 *
 * <p>The class {@code YamlValidator} enforces the following rules:
 * <ul>
 *   <li>The {@code pipeline} section must be present</li>
 *   <li>The {@code pipeline} section must be a map/object</li>
 *   <li>The {@code pipeline.name} field must be present and be a String</li>
 *   <li>The {@code pipeline.description} field, if present, must be a String</li>
 * </ul>
 *
 * <p>Here are some examples of validation scenarios:
 * <blockquote><pre>
 *     YamlValidator validator = new YamlValidator();
 *     Map&lt;String, Object&gt; yamlData = ...;
 *     Path configFile = Path.of(".pipelines/default.yaml");
 *     PositionAwareYamlParser parser = new PositionAwareYamlParser();
 *     ValidationErrorCollector errorCollector = new ValidationErrorCollector(configFile);
 *
 *     validator.validateBasicStructure(configFile, yamlData, parser, errorCollector);
 *     errorCollector.throwIfHasErrors();
 * </pre></blockquote>
 *
 * <p>Example valid YAML structure:
 * <blockquote><pre>
 * pipeline:
 *   name: default
 *   description: Default build pipeline
 *
 * stages:
 *   - build
 *   - test
 * </pre></blockquote>
 *
 * <p>Example invalid structure (wrong type for name):
 * <blockquote><pre>
 * pipeline:
 *   name: 123
 *   description: Pipeline description
 * </pre></blockquote>
 * Would collect error: {@code "test.yaml:2:9: ERROR, Wrong type for 'pipeline.name'.
 * Expected String, got integer"}
 *
 * <p>Validation errors are collected rather than thrown immediately, allowing
 * multiple structural issues to be reported in a single validation pass. Errors
 * are added to the provided {@link ValidationErrorCollector} with precise line
 * and column information from the {@link PositionAwareYamlParser}.
 *
 * <p>Unless otherwise noted, passing a {@code null} argument to methods in
 * this class will cause a {@link NullPointerException} to be thrown.
 *
 * @implNote This validator is stateless and can be safely used concurrently.
 *     It executes first in the validation chain, providing early detection of
 *     fundamental structural errors. Type checking uses both YAML node tags
 *     (for real file parsing) and Java instanceof checks (for unit tests) to
 *     provide accurate type validation in both contexts.
 * @see StageValidator
 * @see JobValidator
 * @see NeedValidator
 * @see Pipeline
 * @see ValidationException
 * @see ValidationErrorCollector
 * @see PositionAwareYamlParser
 */
@Component
public class YamlValidator {

  /**
   * Validates the basic structure of parsed YAML data.
   *
   * <p>This method performs fundamental structural validation on the parsed
   * YAML configuration, ensuring that required sections exist and have correct
   * types. Validation focuses on the {@code pipeline} section and its required
   * {@code name} field, along with optional {@code description} field type checking.
   *
   * <p>The validation process checks the YAML structure in the following order:
   * <ol>
   *   <li>Verify {@code pipeline} section exists</li>
   *   <li>Verify {@code pipeline} section is a map/object</li>
   *   <li>Verify {@code pipeline.name} field exists</li>
   *   <li>Verify {@code pipeline.name} is not null</li>
   *   <li>Verify {@code pipeline.name} is a String</li>
   *   <li>Verify {@code pipeline.description} is a String (if present)</li>
   * </ol>
   *
   * <p>Each validation step provides specific error messages to help users
   * identify and correct configuration problems. Error messages follow the
   * IDE-friendly format with file location and detailed descriptions.
   *
   * <p>Type validation includes special handling for null values. When
   * {@code pipeline.name} is null, a specific error message indicates "given null"
   * rather than attempting to call methods on the null object. For other type
   * mismatches, the actual class name is included in the error message.
   *
   * <p>The {@code pipeline.description} field is optional. If omitted, no
   * validation occurs. If present, it must be a String type. For example:
   * <blockquote><pre>
   * pipeline:
   *   name: my-pipeline
   * </pre></blockquote>
   * is valid (description omitted).
   *
   * <p>But:
   * <blockquote><pre>
   * pipeline:
   *   name: my-pipeline
   *   description: 123
   * </pre></blockquote>
   * Would throw: {@code "ERROR, wrong type of value given for pipeline
   * .description. Expected String, given Integer"}
   *
   * @param filePath the path to the configuration file being validated, used for
   *     error reporting with file location information
   * @param yamlData the parsed YAML data structure to validate, typically obtained
   *     from {@link org.yaml.snakeyaml.Yaml#load(java.io.InputStream)}
   * @throws ValidationException if the {@code pipeline} section is missing or not
   *     a map, if {@code pipeline.name} is missing, null,
   *     or not a String, or if {@code pipeline.description}
   *     exists but is not a String
   * @see Pipeline
   * @see PipelineMetadata
   */
  public void validateBasicStructure(
      Path filePath,
      Map<String, Object> yamlData,
      PositionAwareYamlParser parser,
      ValidationErrorCollector errorCollector) {

    // Check for pipeline section
    if (!yamlData.containsKey("pipeline")) {
      errorCollector.addError(1, 0, "Missing required 'pipeline' section");
      return;
    }

    Object pipelineObj = yamlData.get("pipeline");
    if (!(pipelineObj instanceof Map)) {
      errorCollector.addError(1, 0,
          "'pipeline' must be a map/object");
      return;
    }

    Map<String, Object> pipeline = (Map<String, Object>) pipelineObj;

    // Check pipeline.name
    if (!pipeline.containsKey("name")) {
      Position pos = parser.getKeyPosition("pipeline");
      errorCollector.addError(
          pos != null ? pos.getLine() + 1 : 2,
          2,
          "Missing required 'pipeline.name' field"
      );
    } else {
      Object nameObj = pipeline.get("name");
      String actualType = parser.getValueType("pipeline.name");

      // Handle both real parsing (actualType != null) and unit tests (actualType == null)
      if (actualType == null) {
        if (nameObj == null) {
          Position pos = parser.getValuePosition("pipeline.name");
          errorCollector.addError(pos, "'pipeline.name' cannot be null");
        } else if (!(nameObj instanceof String)) {
          Position pos = parser.getValuePosition("pipeline.name");
          errorCollector.addError(pos,
              "Wrong type for 'pipeline.name'. Expected String, got "
                  + nameObj.getClass().getSimpleName());
        } else if (((String) nameObj).trim().isEmpty()) {
          Position pos = parser.getValuePosition("pipeline.name");
          errorCollector.addError(pos, "'pipeline.name' cannot be empty");
        }
      } else {
        // Real parsing path - check YAML type tag
        if ("null".equals(actualType)) {
          Position pos = parser.getValuePosition("pipeline.name");
          errorCollector.addError(pos, "'pipeline.name' cannot be null");
        } else if (!"string".equals(actualType)) {
          Position pos = parser.getValuePosition("pipeline.name");
          errorCollector.addError(pos,
              "Wrong type for 'pipeline.name'. Expected String, got "
                  + actualType);
        } else if (nameObj instanceof String && ((String) nameObj).trim().isEmpty()) {
          Position pos = parser.getValuePosition("pipeline.name");
          errorCollector.addError(pos, "'pipeline.name' cannot be empty");
        }
      }
    }

    // Check pipeline.description (optional)
    if (pipeline.containsKey("description")) {
      Object descObj = pipeline.get("description");
      String actualType = parser.getValueType("pipeline.description");

      if (actualType == null) {
        // Unit test path
        if (descObj != null && !(descObj instanceof String)) {
          Position pos = parser.getValuePosition("pipeline.description");
          errorCollector.addError(pos,
              "Wrong type for 'pipeline.description'. Expected String, got "
                  + descObj.getClass().getSimpleName());
        }
      } else {
        // Real parsing path
        if (descObj != null && !"string".equals(actualType) && !"null".equals(actualType)) {
          Position pos = parser.getValuePosition("pipeline.description");
          errorCollector.addError(pos,
              "Wrong type for 'pipeline.description'. Expected String, got "
                  + actualType);
        }
      }
    }
  }
}
