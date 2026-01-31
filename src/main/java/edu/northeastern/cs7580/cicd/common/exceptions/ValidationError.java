package edu.northeastern.cs7580.cicd.common.exceptions;

import lombok.Builder;
import lombok.Data;

/**
 * Represents a validation error with details about its location and message.
 */
@Data
@Builder
public class ValidationError {
  private String filename;
  private int line;
  private int column;
  private String message;

}
