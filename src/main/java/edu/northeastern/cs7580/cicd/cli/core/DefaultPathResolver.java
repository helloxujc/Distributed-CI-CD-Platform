package edu.northeastern.cs7580.cicd.cli.core;

/**
 * Resolves the default pipeline configuration path when no explicit path is given.
 */
public class DefaultPathResolver {

  private static final String DEFAULT_PATH = ".pipelines/pipeline.yaml";

  /**
   * Creates a new default path resolver.
   */
  public DefaultPathResolver() {
    // Default constructor.
  }

  /**
   * Resolves the path to verify.
   *
   * @param userProvidedPath repo-relative path provided by the user; may be null or blank
   * @return repo-relative path to verify
   */
  public String resolve(String userProvidedPath) {
    if (userProvidedPath == null || userProvidedPath.trim().isEmpty()) {
      return DEFAULT_PATH;
    }
    return userProvidedPath.trim();
  }
}
