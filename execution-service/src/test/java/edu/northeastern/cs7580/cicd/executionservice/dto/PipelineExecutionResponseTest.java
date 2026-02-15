package edu.northeastern.cs7580.cicd.executionservice.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PipelineExecutionResponseTest {

  @Test
  void testBuilder_successResponse() {
    // Arrange & Act
    PipelineExecutionResponse response = PipelineExecutionResponse.builder()
        .executionId("exec-123")
        .pipelineName("test-pipeline")
        .runNumber(42)
        .status("SUCCESS")
        .message("All jobs passed")
        .build();

    // Assert
    assertEquals("exec-123", response.getExecutionId());
    assertEquals("test-pipeline", response.getPipelineName());
    assertEquals(42, response.getRunNumber());
    assertEquals("SUCCESS", response.getStatus());
    assertEquals("All jobs passed", response.getMessage());
  }

  @Test
  void testBuilder_failureResponse() {
    // Arrange & Act
    PipelineExecutionResponse response = PipelineExecutionResponse.builder()
        .executionId("exec-456")
        .pipelineName("build-pipeline")
        .runNumber(10)
        .status("FAILED")
        .message("Pipeline failed at job 'test'")
        .build();

    // Assert
    assertEquals("exec-456", response.getExecutionId());
    assertEquals("build-pipeline", response.getPipelineName());
    assertEquals(10, response.getRunNumber());
    assertEquals("FAILED", response.getStatus());
    assertEquals("Pipeline failed at job 'test'", response.getMessage());
  }

  @Test
  void testBuilder_validationFailedResponse() {
    // Arrange & Act
    PipelineExecutionResponse response = PipelineExecutionResponse.builder()
        .executionId("exec-789")
        .pipelineName("invalid-pipeline")
        .runNumber(1)
        .status("VALIDATION_FAILED")
        .message("Circular dependency detected")
        .build();

    // Assert
    assertEquals("VALIDATION_FAILED", response.getStatus());
    assertTrue(response.getMessage().contains("Circular dependency"));
  }

  @Test
  void testNoArgsConstructor() {
    // Act
    PipelineExecutionResponse response = new PipelineExecutionResponse();

    // Assert
    assertNull(response.getExecutionId());
    assertNull(response.getPipelineName());
    assertNull(response.getRunNumber());
    assertNull(response.getStatus());
    assertNull(response.getMessage());
  }

  @Test
  void testAllArgsConstructor() {
    // Act
    PipelineExecutionResponse response = new PipelineExecutionResponse(
        "exec-999",
        "deploy-pipeline",
        5,
        "SUCCESS",
        "Deployment successful"
    );

    // Assert
    assertEquals("exec-999", response.getExecutionId());
    assertEquals("deploy-pipeline", response.getPipelineName());
    assertEquals(5, response.getRunNumber());
    assertEquals("SUCCESS", response.getStatus());
    assertEquals("Deployment successful", response.getMessage());
  }

  @Test
  void testSetters() {
    // Arrange
    PipelineExecutionResponse response = new PipelineExecutionResponse();

    // Act
    response.setExecutionId("new-exec-id");
    response.setPipelineName("new-pipeline");
    response.setRunNumber(99);
    response.setStatus("RUNNING");
    response.setMessage("In progress");

    // Assert
    assertEquals("new-exec-id", response.getExecutionId());
    assertEquals("new-pipeline", response.getPipelineName());
    assertEquals(99, response.getRunNumber());
    assertEquals("RUNNING", response.getStatus());
    assertEquals("In progress", response.getMessage());
  }

  @Test
  void testEquals_sameValues() {
    // Arrange
    PipelineExecutionResponse response1 = PipelineExecutionResponse.builder()
        .executionId("exec-123")
        .pipelineName("test")
        .runNumber(1)
        .status("SUCCESS")
        .message("Done")
        .build();

    PipelineExecutionResponse response2 = PipelineExecutionResponse.builder()
        .executionId("exec-123")
        .pipelineName("test")
        .runNumber(1)
        .status("SUCCESS")
        .message("Done")
        .build();

    // Assert
    assertEquals(response1, response2);
    assertEquals(response1.hashCode(), response2.hashCode());
  }

  @Test
  void testEquals_differentValues() {
    // Arrange
    PipelineExecutionResponse response1 = PipelineExecutionResponse.builder()
        .executionId("exec-1")
        .status("SUCCESS")
        .build();

    PipelineExecutionResponse response2 = PipelineExecutionResponse.builder()
        .executionId("exec-2")
        .status("FAILED")
        .build();

    // Assert
    assertNotEquals(response1, response2);
  }

  @Test
  void testToString() {
    // Arrange
    PipelineExecutionResponse response = PipelineExecutionResponse.builder()
        .executionId("exec-123")
        .pipelineName("test-pipeline")
        .runNumber(42)
        .status("SUCCESS")
        .message("All done")
        .build();

    // Act
    String toString = response.toString();

    // Assert
    assertTrue(toString.contains("exec-123"));
    assertTrue(toString.contains("test-pipeline"));
    assertTrue(toString.contains("42"));
    assertTrue(toString.contains("SUCCESS"));
  }

  @Test
  void testBuilder_nullRunNumber() {
    // Act
    PipelineExecutionResponse response = PipelineExecutionResponse.builder()
        .executionId("exec-123")
        .pipelineName("test")
        .runNumber(null)
        .status("SUCCESS")
        .message("Done")
        .build();

    // Assert
    assertNull(response.getRunNumber());
  }
}