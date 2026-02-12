package edu.northeaster.cs7580.apigateway.config;

import java.time.Duration;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

@Configuration
public class ApiGatewayConfig {
  @Value("${services.execution.url}")
  private String executionServiceUrl;

  @Value("${services.report.url}")
  private String reportServiceUrl;

  @Bean
  public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
    return builder.routes()
        // Route: POST /api/run → Execution Service
        .route("execution_run", r -> r
            .path("/api/run")
            .and()
            .method("POST")
            .filters(f -> f
                .addRequestHeader("X-Gateway-Request", "true")
                .retry(config -> config
                    .setRetries(3)
                    .setBackoff(Duration.ofMillis(100), Duration.ofMillis(1000), 2, true)))
            .uri(executionServiceUrl))

        // Route: GET /api/status/{runId} → Execution Service
        .route("execution_status", r -> r
            .path("/api/status/{runId}")
            .and()
            .method("GET")
            .filters(f -> f
                .addRequestHeader("X-Gateway-Request", "true"))
            .uri(executionServiceUrl))

        // Route: GET /api/report/** → Report Service
        .route("report_service", r -> r
            .path("/api/report/**")
            .and()
            .method("GET")
            .filters(f -> f
                .addRequestHeader("X-Gateway-Request", "true")
                .retry(config -> config
                    .setRetries(2)
                    .setBackoff(Duration.ofMillis(100), Duration.ofMillis(500), 2, true)))
            .uri(reportServiceUrl))

        .build();
  }

  /**
   * CORS Configuration
   * Allows cross-origin requests for development and testing
   */
  @Bean
  public CorsWebFilter corsWebFilter() {
    CorsConfiguration corsConfig = new CorsConfiguration();
    corsConfig.setAllowedOrigins(Arrays.asList("*"));
    corsConfig.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
    corsConfig.setAllowedHeaders(Arrays.asList("*"));
    corsConfig.setMaxAge(3600L);

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", corsConfig);

    return new CorsWebFilter(source);
  }
}
