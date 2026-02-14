package edu.northeastern.cs7580.cicd.executionservice.exception;

public class DockerException extends RuntimeException {
  public DockerException(String message) {
    super(message);
  }

  public DockerException(String message, Throwable cause) {
    super(message, cause);
  }
}
