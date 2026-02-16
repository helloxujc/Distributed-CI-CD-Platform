package edu.northeastern.cs7580.cicd.apigateway.dtos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;


class PipelineExecutionRequestTest {

  private Validator validator;
  private ObjectMapper objectMapper;

  @BeforeEach
  void setUp() {
    ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
    objectMapper = new ObjectMapper();
  }

  @Test
  void validRequest_PassesValidation() {
    PipelineExecutionRequest request = createValidRequest();

    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    assertTrue(violations.isEmpty());
  }

  @Test
  void missingPipelineName_FailsValidation() {
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineConfig("pipeline:\n  name: test")
        .gitMetadata(createValidGitMetadata())
        .build();

    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    assertEquals(1, violations.size());
    ConstraintViolation<PipelineExecutionRequest> violation = violations.iterator().next();
    assertEquals("pipelineName", violation.getPropertyPath().toString());
    assertEquals("Pipeline name is required", violation.getMessage());
  }

  @Test
  void blankPipelineName_FailsValidation() {
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("   ")
        .pipelineConfig("pipeline:\n  name: test")
        .gitMetadata(createValidGitMetadata())
        .build();

    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    assertEquals(1, violations.size());
    assertTrue(violations.stream()
        .anyMatch(v -> v.getPropertyPath().toString().equals("pipelineName")));
  }

  @Test
  void missingPipelineConfig_FailsValidation() {
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("default")
        .gitMetadata(createValidGitMetadata())
        .build();

    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    assertEquals(1, violations.size());
    ConstraintViolation<PipelineExecutionRequest> violation = violations.iterator().next();
    assertEquals("pipelineConfig", violation.getPropertyPath().toString());
    assertEquals("Pipeline config is required", violation.getMessage());
  }

  @Test
  void blankPipelineConfig_FailsValidation() {
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("default")
        .pipelineConfig("")
        .gitMetadata(createValidGitMetadata())
        .build();

    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    assertEquals(1, violations.size());
    assertTrue(violations.stream()
        .anyMatch(v -> v.getPropertyPath().toString().equals("pipelineConfig")));
  }

  @Test
  void nullGitMetadata_FailsValidation() {
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("default")
        .pipelineConfig("pipeline:\n  name: default")
        .build();

    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    assertEquals(1, violations.size());
    ConstraintViolation<PipelineExecutionRequest> violation = violations.iterator().next();
    assertEquals("gitMetadata", violation.getPropertyPath().toString());
    assertEquals("Git metadata is required", violation.getMessage());
  }

  @Test
  void invalidNestedGitMetadata_FailsValidation() {
    GitMetadata invalidMetadata = GitMetadata.builder()
        .branch("main")
        .commitHash("abc123")
        .build();

    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("default")
        .pipelineConfig("pipeline:\n  name: default")
        .gitMetadata(invalidMetadata)
        .build();

    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    assertEquals(1, violations.size());
    assertTrue(violations.stream()
        .anyMatch(v -> v.getPropertyPath().toString().equals("gitMetadata.repositoryUrl")));
  }

  @Test
  void allFieldsMissing_FailsWithMultipleViolations() {
    PipelineExecutionRequest request = PipelineExecutionRequest.builder().build();

    Set<ConstraintViolation<PipelineExecutionRequest>> violations = validator.validate(request);

    assertEquals(3, violations.size());
  }

  @Test
  void builder_CreatesValidObject() {
    PipelineExecutionRequest request = PipelineExecutionRequest.builder()
        .pipelineName("build-pipeline")
        .pipelineConfig("pipeline:\n  name: build-pipeline\nstages:\n  - build")
        .gitMetadata(createValidGitMetadata())
        .build();

    assertEquals("build-pipeline", request.getPipelineName());
    assertEquals("pipeline:\n  name: build-pipeline\nstages:\n  - build",
        request.getPipelineConfig());
    assertNotNull(request.getGitMetadata());
    assertEquals("git@github.com:user/repo.git", request.getGitMetadata().getRepositoryUrl());
  }

  @Test
  void serialization_ProducesCorrectJson() throws Exception {
    PipelineExecutionRequest request = createValidRequest();

    String json = objectMapper.writeValueAsString(request);

    assertTrue(json.contains("\"pipelineName\":\"default\""));
    assertTrue(json.contains("\"pipelineConfig\":"));
    assertTrue(json.contains("\"gitMetadata\":{"));
    assertTrue(json.contains("\"repositoryUrl\":\"git@github.com:user/repo.git\""));
  }

  @Test
  void deserialization_CreatesValidObject() throws Exception {
    String json = """
        {
          "pipelineName": "test-pipeline",
          "pipelineConfig": "pipeline:\\n  name: test",
          "gitMetadata": {
            "repositoryUrl": "git@github.com:user/repo.git",
            "branch": "main",
            "commitHash": "abc123"
          }
        }
        """;

    PipelineExecutionRequest request = objectMapper.readValue(json, PipelineExecutionRequest.class);

    assertEquals("test-pipeline", request.getPipelineName());
    assertEquals("pipeline:\n  name: test", request.getPipelineConfig());
    assertNotNull(request.getGitMetadata());
    assertEquals("git@github.com:user/repo.git", request.getGitMetadata().getRepositoryUrl());
    assertEquals("main", request.getGitMetadata().getBranch());
    assertEquals("abc123", request.getGitMetadata().getCommitHash());
  }

  @Test
  void equals_SameValues_ReturnsTrue() {
    PipelineExecutionRequest request1 = createValidRequest();
    PipelineExecutionRequest request2 = createValidRequest();

    assertEquals(request1, request2);
    assertEquals(request1.hashCode(), request2.hashCode());
  }

  @Test
  void equals_DifferentPipelineName_ReturnsFalse() {
    PipelineExecutionRequest request1 = createValidRequest();
    PipelineExecutionRequest request2 = PipelineExecutionRequest.builder()
        .pipelineName("different")
        .pipelineConfig("pipeline:\n  name: default")
        .gitMetadata(createValidGitMetadata())
        .build();

    assertNotEquals(request1, request2);
  }

  @Test
  void toString_ContainsAllFields() {
    PipelineExecutionRequest request = createValidRequest();

    String toString = request.toString();

    assertTrue(toString.contains("pipelineName=default"));
    assertTrue(toString.contains("pipelineConfig="));
    assertTrue(toString.contains("gitMetadata="));
  }

  private PipelineExecutionRequest createValidRequest() {
    return PipelineExecutionRequest.builder()
        .pipelineName("default")
        .pipelineConfig("pipeline:\n  name: default\nstages:\n  - build")
        .gitMetadata(createValidGitMetadata())
        .build();
  }

  private GitMetadata createValidGitMetadata() {
    return GitMetadata.builder()
        .repositoryUrl("git@github.com:user/repo.git")
        .branch("main")
        .commitHash("abc123def456")
        .build();
  }
}