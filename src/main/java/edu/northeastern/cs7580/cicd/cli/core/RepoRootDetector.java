package edu.northeastern.cs7580.cicd.cli.core;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Detects whether the current working directory is the root of a Git repository.
 */
public class RepoRootDetector {

  /**
   * Creates a new repository root detector.
   */
  public RepoRootDetector() {
    // Default constructor.
  }

  /**
   * Returns true if the given directory contains a {@code .git/} folder.
   *
   * @param cwd current working directory
   * @return true if cwd appears to be a Git repository root
   */
  public boolean isRepoRoot(Path cwd) {
    if (cwd == null) {
      return false;
    }
    return Files.isDirectory(cwd.resolve(".git"));
  }
}