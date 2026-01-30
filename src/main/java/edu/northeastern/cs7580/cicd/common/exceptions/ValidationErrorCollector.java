package edu.northeastern.cs7580.cicd.common.exceptions;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class ValidationErrorCollector {
  private final Path filePath;
  private final List<ValidationError> errors = new ArrayList<>();

  public ValidationErrorCollector(Path filePath) {
    this.filePath = filePath;
  }

  public void addError(int line, int column, String message) {
    errors.add(ValidationError.builder()
        .filename(filePath.toString())
        .line(line)
        .column(column)
        .message(message)
        .build());
  }

  public void addError(String message) {
    // For errors without specific location
    addError(0, 0, message);
  }

  public boolean hasErrors() {
    return !errors.isEmpty();
  }

  public void throwIfHasErrors() {
    if (hasErrors()) {
      throw new ValidationException(formatErrors());
    }
  }

  private String formatErrors() {
    return errors.stream()
        .map(e -> String.format("%s:%d:%d: ERROR, %s",
            e.getFilename(), e.getLine(), e.getColumn(), e.getMessage()))
        .collect(Collectors.joining("\n"));
  }

}
