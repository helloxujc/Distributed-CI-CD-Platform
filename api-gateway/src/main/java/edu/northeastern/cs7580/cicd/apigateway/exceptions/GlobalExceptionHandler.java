package edu.northeastern.cs7580.cicd.apigateway.exceptions;

import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * Global exception handler for API Gateway.
 *
 * <p>This handler intercepts exceptions thrown by controllers and service clients,
 * translating them into appropriate HTTP error responses. It ensures consistent
 * error formatting across all API endpoints and provides meaningful error messages
 * to CLI users.
 *
 * <p>Handles two main categories of exceptions:
 * <ul>
 *   <li>Backend service errors (WebClientResponseException) - propagates status codes
 *       from downstream services</li>
 *   <li>Unexpected internal errors (Exception) - returns HTTP 500 with error details</li>
 * </ul>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  /**
   * Handles errors from backend service calls.
   *
   * <p>When the Execution Service or Report Service returns an error response,
   * this handler propagates the status code and constructs a formatted error
   * response for the CLI.
   *
   * @param ex WebClient exception containing backend service error details
   * @return error response with status code from backend service
   */
  @ExceptionHandler(WebClientResponseException.class)
  public ResponseEntity<Map<String, Object>> handleWebClientException(
      WebClientResponseException ex) {

    log.error("Backend service error: {} - {}", ex.getStatusCode(), ex.getResponseBodyAsString());

    HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
    String reasonPhrase = status != null ? status.getReasonPhrase() : "Unknown Error";

    Map<String, Object> error = new HashMap<>();
    error.put("status", ex.getStatusCode().value());
    error.put("error", reasonPhrase);
    error.put("message", "Backend service error: " + ex.getMessage());

    return ResponseEntity.status(ex.getStatusCode()).body(error);
  }

  /**
   * Handles unexpected exceptions that are not specifically handled elsewhere.
   *
   * <p>This is the catch-all handler for any exception that occurs during
   * request processing. It returns HTTP 500 with error details to help
   * diagnose issues.
   *
   * @param ex any unhandled exception
   * @return error response with HTTP 500 status
   */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<Map<String, Object>> handleGenericException(Exception ex) {
    log.error("Unexpected error: ", ex);

    Map<String, Object> error = new HashMap<>();
    error.put("status", HttpStatus.INTERNAL_SERVER_ERROR.value());
    error.put("error", "Internal Server Error");
    error.put("message", ex.getMessage());

    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
  }
}