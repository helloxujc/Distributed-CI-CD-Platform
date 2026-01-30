package edu.northeastern.cs7580.cicd.common.exceptions;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ValidationError {
  private String filename;
  private int line;
  private int column;
  private String message;

}
