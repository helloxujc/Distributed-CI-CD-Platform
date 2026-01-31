package edu.northeastern.cs7580.cicd.common.exceptions;

import edu.northeastern.cs7580.cicd.pipeline.services.PositionAwareYamlParser.Position;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Data;

/**
 * Collects validation errors with their locations for a specific file.
 */
@Data
public class ValidationErrorCollector {
  private final Path filePath;
  private final List<ValidationError> errors = new ArrayList<>();

  public ValidationErrorCollector(Path filePath) {
    this.filePath = filePath;
  }

  /**
   * Adds an error with line and column information.
   */
  public void addError(int line, int column, String message) {
    errors.add(ValidationError.builder()
        .filename(filePath.toString())
        .line(line)
        .column(column)
        .message(message)
        .build());
  }

  /**
   * Adds an error with Position object.
   */
  public void addError(Position position, String message) {
    if (position != null) {
      addError(position.getLine(), position.getColumn(), message);
    } else {
      addError(0, 0, message);
    }
  }

  /**
   * Adds an error without specific location (defaults to 0:0).
   */
  public void addError(String message) {
    // For errors without specific location
    addError(0, 0, message);
  }

  /**
   * Checks if there are any collected errors.
   * @return
   */
  public boolean hasErrors() {
    return !errors.isEmpty();
  }

  /**
   * Throws ValidationException if there are any collected errors.
   */
  public void throwIfHasErrors() {
    if (hasErrors()) {
      throw new ValidationException(formatErrors());
    }
  }

  /**
   * Formats collected errors into a single string.
   * @return formatted error string
   */
  private String formatErrors() {
    return errors.stream()
        .map(e -> String.format("%s:%d:%d: ERROR, %s",
            e.getFilename(), e.getLine(), e.getColumn(), e.getMessage()))
        .collect(Collectors.joining("\n"));
  }

}
