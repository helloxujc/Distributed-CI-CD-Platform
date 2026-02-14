package edu.northeastern.cs7580.cicd.cli.clients.dtos;

/**
 * Response payload returned after starting a pipeline execution.
 */
public class RunResponseDto {

  private long runId;
  private String status;
  private String message;

  /** Default constructor for deserialization. */
  public RunResponseDto() {}

  public long getRunId() {
    return runId;
  }

  public String getStatus() {
    return status;
  }

  public String getMessage() {
    return message;
  }
}
