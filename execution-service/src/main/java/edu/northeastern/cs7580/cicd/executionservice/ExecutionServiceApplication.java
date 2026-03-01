package edu.northeastern.cs7580.cicd.executionservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.r2dbc.autoconfigure.R2dbcAutoConfiguration;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication(exclude = R2dbcAutoConfiguration.class)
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
