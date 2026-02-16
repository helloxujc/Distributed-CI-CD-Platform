package edu.northeastern.cs7580.cicd.apigateway.dtos;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Git repository metadata for pipeline execution.
 *
 * <p>Contains information about the Git repository, branch, and commit
 * that the pipeline should execute against.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GitMetadata {

  /**
   * Git repository URL (e.g., git@github.com:user/repo.git).
   */
  @NotBlank(message = "Repository URL is required")
  private String repositoryUrl;

  /**
   * Git branch name (e.g., main, develop, feature-branch).
   */
  @NotBlank(message = "Branch name is required")
  private String branch;

  /**
   * Git commit hash (full SHA-1, e.g., abc123def456...).
   */
  @NotBlank(message = "Commit hash is required")
  private String commitHash;
}
