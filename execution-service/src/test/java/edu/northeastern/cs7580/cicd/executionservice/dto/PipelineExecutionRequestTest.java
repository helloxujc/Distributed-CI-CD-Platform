package edu.northeastern.cs7580.cicd.executionservice.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PipelineExecutionRequestTest {

  private static Validator validator;

  @BeforeAll
  static void setUp() {
    ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @Test
  void testBuilder_validRequest() {
    // Arrange
    GitMetadata gitMetadata = createValidGitMetadata();
    String yamlConfig = "pipeline:\n  name: test\n  stage:\n    - name: build";

    // Act
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("default")
        .pipelineConfig(yamlConfig)
        .gitMetadata(gitMetadata)
        .build();

    // Assert
    assertEquals("default", request.getPipelineName());
    assertEquals(yamlConfig, request.getPipelineConfig());
    assertEquals(gitMetadata, request.getGitMetadata());
  }

  @Test
  void testValidation_allFieldsValid() {
    // Arrange
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("test-pipeline")
        .pipelineConfig("pipeline:\n  name: test")
        .gitMetadata(createValidGitMetadata())
        .build();

    // Act
    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    // Assert
    assertTrue(violations.isEmpty());
  }

  @Test
  void testValidation_pipelineNameNull() {
    // Arrange
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName(null)
        .pipelineConfig("pipeline:\n  name: test")
        .gitMetadata(createValidGitMetadata())
        .build();

    // Act
    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    // Assert
    assertEquals(1, violations.size());
    assertEquals("Pipeline name is required", violations.iterator().next().getMessage());
  }

  @Test
  void testValidation_pipelineNameBlank() {
    // Arrange
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("   ")
        .pipelineConfig("pipeline:\n  name: test")
        .gitMetadata(createValidGitMetadata())
        .build();

    // Act
    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    // Assert
    assertEquals(1, violations.size());
    assertEquals("Pipeline name is required", violations.iterator().next().getMessage());
  }

  @Test
  void testValidation_pipelineConfigNull() {
    // Arrange
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("test")
        .pipelineConfig(null)
        .gitMetadata(createValidGitMetadata())
        .build();

    // Act
    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    // Assert
    assertEquals(1, violations.size());
    assertEquals("Pipeline config is required", violations.iterator().next().getMessage());
  }

  @Test
  void testValidation_pipelineConfigEmpty() {
    // Arrange
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("test")
        .pipelineConfig("")
        .gitMetadata(createValidGitMetadata())
        .build();

    // Act
    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    // Assert
    assertEquals(1, violations.size());
    assertEquals("Pipeline config is required", violations.iterator().next().getMessage());
  }

  @Test
  void testValidation_gitMetadataNull() {
    // Arrange
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("test")
        .pipelineConfig("pipeline:\n  name: test")
        .gitMetadata(null)
        .build();

    // Act
    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    // Assert
    assertEquals(1, violations.size());
    assertEquals("Git metadata is required", violations.iterator().next().getMessage());
  }

  @Test
  void testValidation_nestedGitMetadataInvalid() {
    // Arrange - git metadata with invalid fields
    GitMetadata invalidGitMetadata = GitMetadata.builder()
        .repositoryUrl("")
        .branch("")
        .commitHash("")
        .build();

    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("test")
        .pipelineConfig("pipeline:\n  name: test")
        .gitMetadata(invalidGitMetadata)
        .build();

    // Act
    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    // Assert - should have 3 violations from nested GitMetadata
    assertEquals(3, violations.size());
  }

  @Test
  void testValidation_multipleInvalidFields() {
    // Arrange
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("")
        .pipelineConfig("")
        .gitMetadata(null)
        .build();

    // Act
    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    // Assert
    assertEquals(3, violations.size());
  }

  @Test
  void testNoArgsConstructor() {
    // Act
    PipelineExecutionRequest request = new PipelineExecutionRequest();

    // Assert
    assertNull(request.getPipelineName());
    assertNull(request.getPipelineConfig());
    assertNull(request.getGitMetadata());
  }

  @Test
  void testAllArgsConstructor() {
    // Arrange
    GitMetadata gitMetadata = createValidGitMetadata();
    String config = "pipeline:\n  name: test";

    // Act
    PipelineExecutionRequest request = new PipelineExecutionRequest(
        "test-pipeline",
        config,
        gitMetadata
    );

    // Assert
    assertEquals("test-pipeline", request.getPipelineName());
    assertEquals(config, request.getPipelineConfig());
    assertEquals(gitMetadata, request.getGitMetadata());
  }

  @Test
  void testSetters() {
    // Arrange
    PipelineExecutionRequest request = new PipelineExecutionRequest();
    GitMetadata gitMetadata = createValidGitMetadata();

    // Act
    request.setPipelineName("new-pipeline");
    request.setPipelineConfig("new config");
    request.setGitMetadata(gitMetadata);

    // Assert
    assertEquals("new-pipeline", request.getPipelineName());
    assertEquals("new config", request.getPipelineConfig());
    assertEquals(gitMetadata, request.getGitMetadata());
  }

  @Test
  void testEquals_sameValues() {
    // Arrange
    GitMetadata gitMetadata = createValidGitMetadata();

    PipelineExecutionRequest request1 = PipelineExecutionRequest.builder()
        .pipelineName("test")
        .pipelineConfig("config")
        .gitMetadata(gitMetadata)
        .build();

    PipelineExecutionRequest request2 = PipelineExecutionRequest.builder()
        .pipelineName("test")
        .pipelineConfig("config")
        .gitMetadata(gitMetadata)
        .build();

    // Assert
    assertEquals(request1, request2);
    assertEquals(request1.hashCode(), request2.hashCode());
  }

  @Test
  void testToString() {
    // Arrange
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("test-pipeline")
        .pipelineConfig("config")
        .gitMetadata(createValidGitMetadata())
        .build();

    // Act
    String toString = request.toString();

    // Assert
    assertTrue(toString.contains("test-pipeline"));
    assertTrue(toString.contains("config"));
  }

  // Helper method
  private GitMetadata createValidGitMetadata() {
    return GitMetadata.builder()
        .repositoryUrl("https://github.com/user/repo.git")
        .branch("main")
        .commitHash("abc123")
        .build();
  }
}