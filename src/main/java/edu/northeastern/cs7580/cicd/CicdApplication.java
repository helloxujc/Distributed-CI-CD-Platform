package edu.northeastern.cs7580.cicd;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point for the CI/CD system application.
 *
 * <p>This Spring Boot application initializes the core runtime environment
 * for the CI/CD system. In the initial iteration, the application serves as
 * the bootstrap for CLI-based operations such as pipeline configuration
 * validation and local execution.</p>
 *
 * <p>Future iterations may extend this application to expose REST endpoints
 * and integrate with remote execution infrastructure.</p>
 */
@SpringBootApplication
public class CicdApplication {
    /**
     * Default constructor for {@code CicdApplication}.
     *
     * <p>This constructor is intentionally empty and is used by the Spring
     * Boot framework during application startup.</p>
     */
    public CicdApplication() {
        // Default constructor
    }

    /**
     * Main method used to launch the CI/CD application.
     *
     * @param args command-line arguments passed to the application
     */
    public static void main(String[] args) {
        System.out.println("Hello, CI/CD!");
        SpringApplication.run(CicdApplication.class, args);
    }

}
