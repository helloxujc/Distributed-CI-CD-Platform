package edu.northeastern.cs7580.cicd.pipeline.validators;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.northeastern.cs7580.cicd.common.exceptions.ValidationException;
import edu.northeastern.cs7580.cicd.pipeline.validators.YamlValidator;

class YamlValidatorTest {

  private YamlValidator validator;

  private Path testPath;

  @BeforeEach
  void setUp() {
    validator = new YamlValidator();
    testPath = Path.of("test.yaml");
  }

  @Test
  void shouldPassWithValidBasicStructure() {
    Map<String, Object> yamlData = createValidYamlData("test-pipeline", "Test description");

    assertThatCode(() -> validator.validateBasicStructure(testPath, yamlData))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldPassWithValidStructureWithoutDescription() {
    Map<String, Object> pipelineSection = new HashMap<>();
    pipelineSection.put("name", "test-pipeline");

    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("pipeline", pipelineSection);

    assertThatCode(() -> validator.validateBasicStructure(testPath, yamlData))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldFailWhenMissingPipelineSection() {
    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("stages", java.util.List.of("build", "test"));

    assertThatThrownBy(() -> validator.validateBasicStructure(testPath, yamlData))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Missing required 'pipeline' section");
  }

  @Test
  void shouldFailWhenPipelineIsNotMap() {
    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("pipeline", "not a map");

    assertThatThrownBy(() -> validator.validateBasicStructure(testPath, yamlData))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("'pipeline' must be a map/object");
  }

  @Test
  void shouldFailWhenPipelineIsNull() {
    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("pipeline", null);

    assertThatThrownBy(() -> validator.validateBasicStructure(testPath, yamlData))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("'pipeline' must be a map/object");
  }

  @Test
  void shouldFailWhenMissingPipelineName() {
    Map<String, Object> pipelineSection = new HashMap<>();
    pipelineSection.put("description", "Missing name");

    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("pipeline", pipelineSection);

    assertThatThrownBy(() -> validator.validateBasicStructure(testPath, yamlData))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Missing required 'pipeline.name'");
  }

  @Test
  void shouldFailWhenPipelineNameIsNotString() {
    Map<String, Object> pipelineSection = new HashMap<>();
    pipelineSection.put("name", 123);

    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("pipeline", pipelineSection);

    assertThatThrownBy(() -> validator.validateBasicStructure(testPath, yamlData))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("wrong type of value given for pipeline.name")
        .hasMessageContaining("Expected String, given Integer");
  }

  @Test
  void shouldFailWhenPipelineNameIsNull() {
    Map<String, Object> pipelineSection = new HashMap<>();
    pipelineSection.put("name", null);

    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("pipeline", pipelineSection);

    assertThatThrownBy(() -> validator.validateBasicStructure(testPath, yamlData))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("wrong type");
  }

  @Test
  void shouldFailWhenDescriptionIsNotString() {
    Map<String, Object> pipelineSection = new HashMap<>();
    pipelineSection.put("name", "test-pipeline");
    pipelineSection.put("description", 456);

    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("pipeline", pipelineSection);

    assertThatThrownBy(() -> validator.validateBasicStructure(testPath, yamlData))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("wrong type of value given for pipeline.description")
        .hasMessageContaining("Expected String, given Integer");
  }

  @Test
  void shouldFailWhenDescriptionIsBoolean() {
    Map<String, Object> pipelineSection = new HashMap<>();
    pipelineSection.put("name", "test-pipeline");
    pipelineSection.put("description", true);

    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("pipeline", pipelineSection);

    assertThatThrownBy(() -> validator.validateBasicStructure(testPath, yamlData))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Expected String, given Boolean");
  }

  @Test
  void shouldPassWithEmptyDescription() {
    Map<String, Object> yamlData = createValidYamlData("test-pipeline", "");

    assertThatCode(() -> validator.validateBasicStructure(testPath, yamlData))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldIncludeFilePathInErrorMessage() {
    Path customPath = Path.of("custom/path/pipeline.yaml");
    Map<String, Object> yamlData = new HashMap<>();

    assertThatThrownBy(() -> validator.validateBasicStructure(customPath, yamlData))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("custom/path/pipeline.yaml");
  }

  @Test
  void shouldHandleComplexPipelineNames() {
    Map<String, Object> yamlData = createValidYamlData(
        "my-complex-pipeline-name-123",
        "Complex description"
    );

    assertThatCode(() -> validator.validateBasicStructure(testPath, yamlData))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldHandleLongDescriptions() {
    String longDescription = "This is a very long description ".repeat(10);
    Map<String, Object> yamlData = createValidYamlData("test-pipeline", longDescription);

    assertThatCode(() -> validator.validateBasicStructure(testPath, yamlData))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldHandleSpecialCharactersInName() {
    Map<String, Object> yamlData = createValidYamlData(
        "test-pipeline_123",
        "Description with special chars: @#$%"
    );

    assertThatCode(() -> validator.validateBasicStructure(testPath, yamlData))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldValidateWithAdditionalYamlFields() {
    Map<String, Object> pipelineSection = new HashMap<>();
    pipelineSection.put("name", "test-pipeline");
    pipelineSection.put("description", "Test description");

    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("pipeline", pipelineSection);
    yamlData.put("stages", java.util.List.of("build", "test"));
    yamlData.put("some-job", java.util.List.of("stage: build"));

    assertThatCode(() -> validator.validateBasicStructure(testPath, yamlData))
        .doesNotThrowAnyException();
  }

  private Map<String, Object> createValidYamlData(String name, String description) {
    Map<String, Object> pipelineSection = new HashMap<>();
    pipelineSection.put("name", name);
    if (description != null) {
      pipelineSection.put("description", description);
    }

    Map<String, Object> yamlData = new HashMap<>();
    yamlData.put("pipeline", pipelineSection);
    return yamlData;
  }
}
