package edu.northeastern.cs7580.cicd.cli.core;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.Files;

/**
 * Enforces path rules for pipeline configuration files.
 */
public class PathPolicy {

  /**
   * Creates a new path policy.
   */
  public PathPolicy() {
    // Default constructor.
  }

  /**
   * Parses the user input as a path and rejects absolute paths.
   *
   * @param userInput repo-relative path provided by the user
   * @return parsed {@link Path} for further validation
   * @throws IllegalArgumentException if the input is an absolute path
   */
  public Path parseAndRejectAbsolute(String userInput) {
    Path inputPath = Paths.get(userInput);
    if (inputPath.isAbsolute()) {
      throw new IllegalArgumentException("absolute paths are not allowed: " + userInput);
    }
    return inputPath;
  }

  /**
   * Resolves the input path against the repository root and rejects path traversal.
   *
   * <p>This prevents escaping the repository root via {@code ..} segments.
   *
   * @param repoRoot absolute path to the repository root directory
   * @param userPath parsed user input path (must be relative)
   * @return normalized absolute path to the target file
   * @throws IllegalArgumentException if the resolved path escapes the repository root
   */
  public Path resolveUnderRepoRoot(Path repoRoot, Path userPath) {
    Path normalizedRepoRoot = repoRoot.toAbsolutePath().normalize();
    Path resolved = normalizedRepoRoot.resolve(userPath).normalize();

    if (!resolved.startsWith(normalizedRepoRoot)) {
      throw new IllegalArgumentException("path traversal is not allowed: " + userPath);
    }
    return resolved;
  }

  /**
   * Ensures that the resolved path is located under the {@code .pipelines/} directory.
   *
   * @param repoRoot absolute path to the repository root directory
   * @param resolvedPath normalized absolute path to the target file
   * @throws IllegalArgumentException if the path is not under {@code .pipelines/}
   */
  public void enforceUnderPipelines(Path repoRoot, Path resolvedPath) {
    Path pipelinesRoot = repoRoot.resolve(".pipelines").toAbsolutePath().normalize();
    if (!resolvedPath.startsWith(pipelinesRoot)) {
      throw new IllegalArgumentException(
          "configuration files must be located under .pipelines/: " + resolvedPath);
    }
  }

  /**
   * Ensures that the resolved path exists and is a regular file.
   *
   * @param resolvedPath normalized absolute path to the target file
   * @throws IllegalArgumentException if the path does not exist or is not a regular file
   */
  public void enforceExistingRegularFile(Path resolvedPath) {
    if (!Files.exists(resolvedPath)) {
      throw new IllegalArgumentException("configuration file not found: " + resolvedPath);
    }
    if (!Files.isRegularFile(resolvedPath)) {
      throw new IllegalArgumentException("configuration path is not a file: " + resolvedPath);
    }
  }
}

