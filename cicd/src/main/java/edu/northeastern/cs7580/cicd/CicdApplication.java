package edu.northeastern.cs7580.cicd;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 *
 */
@SpringBootApplication
public class CicdApplication {
    public static void main(String[] args) {
        System.out.println("Hello, CI/CD!");
        SpringApplication.run(CicdApplication.class, args);
    }

}
