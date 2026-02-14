package edu.northeastern.cs7580.cicd.cli.clients.dtos;

/**
 * Request payload for starting a pipeline execution.
 */
public class RunRequestDto {

  private String name;
  private String file;
  private String gitBranch;
  private String gitCommit;

  /** Default constructor. */
  public RunRequestDto() {}

  /**
   * Creates a new request DTO.
   *
   * @param name pipeline name (nullable)
   * @param file relative file path (nullable)
   * @param gitBranch git branch
   * @param gitCommit git commit
   */
  public RunRequestDto(String name, String file, String gitBranch, String gitCommit) {
    this.name = name;
    this.file = file;
    this.gitBranch = gitBranch;
    this.gitCommit = gitCommit;
  }

  public String getName() {
    return name;
  }

  public String getFile() {
    return file;
  }

  public String getGitBranch() {
    return gitBranch;
  }

  public String getGitCommit() {
    return gitCommit;
  }
}
