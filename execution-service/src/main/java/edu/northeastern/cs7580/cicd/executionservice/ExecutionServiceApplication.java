package edu.northeastern.cs7580.cicd.executionservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Entry point for the Execution Service Spring Boot application.
 *
 * <p>This class bootstraps the Execution Service component of the CI/CD system.
 * The Execution Service is responsible for orchestrating pipeline execution,
 * including stage sequencing and job execution inside Docker containers.
 *
 * <p>The {@link EnableAsync} annotation enables asynchronous method execution
 * for non-blocking pipeline and job processing.
 */
@SpringBootApplication
@EnableAsync
public class ExecutionServiceApplication {

  /**
   * Starts the Execution Service application.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    SpringApplication.run(ExecutionServiceApplication.class, args);
  }

}
