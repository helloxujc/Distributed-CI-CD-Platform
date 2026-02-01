package edu.northeastern.cs7580.cicd.cli.core;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Detects whether a given directory represents the root of a Git repository.
 *
 * <p>This class encapsulates the logic used by the CLI to determine whether it
 * is being executed from the correct location. A directory is considered a Git
 * repository root if it contains a {@code .git/} directory.
 *
 * <p>The {@code RepoRootDetector} performs a lightweight filesystem check and
 * does not invoke Git commands or depend on any Git tooling being installed.
 * It is intended solely as a structural validation step prior to executing
 * repository-scoped CLI operations.
 *
 * <p>This check is typically performed before any configuration file parsing
 * or path resolution to ensure that subsequent operations are evaluated
 * relative to a valid repository root.
 *
 * <p>Unless otherwise noted, passing a {@code null} argument will result in
 * a {@code false} return value rather than an exception.
 *
 * @implNote This class is stateless and side-effect free. It exists to isolate
 *     repository-root detection logic so that CLI commands remain simple and
 *     the behavior can be unit-tested independently of command execution.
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