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
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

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