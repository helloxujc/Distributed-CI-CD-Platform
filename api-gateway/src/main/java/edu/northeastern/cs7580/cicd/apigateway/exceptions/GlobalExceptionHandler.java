package edu.northeastern.cs7580.cicd.apigateway.exceptions;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /**
   * Handles errors from backend service calls.
   *
   * <p>When the Execution Service returns an error response, this handler
   * attempts to parse and forward the original response body as-is, preserving
   * structured error details such as validation error messages. This allows
   * error information (e.g. pipeline validation failures) to propagate intact
   * to the CLI.
   *
   * <p>If the response body is not valid JSON, falls back to a generic error
   * response containing the raw body as the message.
   *
   * @param ex WebClient exception containing backend service error details
   * @return original response body forwarded with the same status code, or a
   *     generic error response if the body could not be parsed
   */
  @ExceptionHandler(WebClientResponseException.class)
  public ResponseEntity<Map<String, Object>> handleWebClientException(
      WebClientResponseException ex) {

    log.error("Backend service error: {} - {}", ex.getStatusCode(), ex.getResponseBodyAsString());

    try {
      Map<String, Object> originalBody = objectMapper.readValue(
          ex.getResponseBodyAsString(),
          new TypeReference<Map<String, Object>>() {}
      );
      return ResponseEntity.status(ex.getStatusCode()).body(originalBody);
    } catch (JsonProcessingException e) {
      // Body wasn't JSON, fall back to generic error
    }

    Map<String, Object> error = new HashMap<>();
    error.put("status", ex.getStatusCode().value());
    error.put("message", ex.getResponseBodyAsString());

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