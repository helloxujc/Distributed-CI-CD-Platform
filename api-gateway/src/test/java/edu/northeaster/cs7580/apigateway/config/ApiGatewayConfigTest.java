package edu.northeaster.cs7580.apigateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.test.context.TestPropertySource;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for Gateway Configuration
 * <p>
 * Verifies that the gateway routes are configured correctly.
 */
@SpringBootTest
@TestPropertySource(properties = {
    "services.execution.url=http://localhost:8082",
    "services.report.url=http://localhost:8083"
})
class ApiGatewayConfigTest {

  @Autowired
  private RouteLocator routeLocator;

  @Test
  void testRouteLocatorExists() {
    assertThat(routeLocator).isNotNull();
  }

  @Test
  void testRoutesAreConfigured() {
    Flux<Route> routes = routeLocator.getRoutes();

    StepVerifier.create(routes)
        .expectNextCount(3)
        .verifyComplete();
  }

  @Test
  void testExecutionRunRouteExists() {
    Flux<Route> routes = routeLocator.getRoutes();

    List<Route> routeList = routes.collectList().block();

    boolean executionRouteExists = routeList.stream()
        .anyMatch(route -> "execution_run".equals(route.getId()));

    assertThat(executionRouteExists)
        .withFailMessage("execution_run route should exist")
        .isTrue();
  }

  @Test
  void testExecutionStatusRouteExists() {
    Flux<Route> routes = routeLocator.getRoutes();

    List<Route> routeList = routes.collectList().block();

    boolean statusRouteExists = routeList.stream()
        .anyMatch(route -> "execution_status".equals(route.getId()));

    assertThat(statusRouteExists)
        .withFailMessage("execution_status route should exist")
        .isTrue();
  }

  @Test
  void testReportServiceRouteExists() {
    Flux<Route> routes = routeLocator.getRoutes();

    List<Route> routeList = routes.collectList().block();

    boolean reportRouteExists = routeList.stream()
        .anyMatch(route -> "report_service".equals(route.getId()));

    assertThat(reportRouteExists)
        .withFailMessage("report_service route should exist")
        .isTrue();
  }

  @Test
  void testAllRouteIdsAreCorrect() {
    Flux<Route> routes = routeLocator.getRoutes();

    List<String> routeIds = routes
        .map(Route::getId)
        .collectList()
        .block();

    // Verify all route IDs
    assertThat(routeIds)
        .hasSize(3)
        .contains("execution_run", "execution_status", "report_service");
  }

  @Test
  void testExecutionRunRouteUri() {
    Flux<Route> routes = routeLocator.getRoutes();

    Route executionRunRoute = routes
        .filter(route -> "execution_run".equals(route.getId()))
        .blockFirst();

    assertThat(executionRunRoute).isNotNull();
    assertThat(executionRunRoute.getUri().toString())
        .contains("localhost:8082");
  }

  @Test
  void testExecutionStatusRouteUri() {
    Flux<Route> routes = routeLocator.getRoutes();

    Route executionStatusRoute = routes
        .filter(route -> "execution_status".equals(route.getId()))
        .blockFirst();

    assertThat(executionStatusRoute).isNotNull();
    assertThat(executionStatusRoute.getUri().toString())
        .contains("localhost:8082");
  }

  @Test
  void testReportServiceRouteUri() {
    Flux<Route> routes = routeLocator.getRoutes();

    Route reportRoute = routes
        .filter(route -> "report_service".equals(route.getId()))
        .blockFirst();

    assertThat(reportRoute).isNotNull();
    assertThat(reportRoute.getUri().toString())
        .contains("localhost:8083");
  }

  @Test
  void testExecutionRunRouteHasCorrectPredicates() {
    Flux<Route> routes = routeLocator.getRoutes();

    Route executionRunRoute = routes
        .filter(route -> "execution_run".equals(route.getId()))
        .blockFirst();

    assertThat(executionRunRoute).isNotNull();

    assertThat(executionRunRoute.getPredicate()).isNotNull();

    String predicateString = executionRunRoute.getPredicate().toString();
    assertThat(predicateString)
        .contains("POST")
        .contains("/api/run");
  }

  @Test
  void testExecutionStatusRouteHasCorrectPredicates() {
    Flux<Route> routes = routeLocator.getRoutes();

    Route executionStatusRoute = routes
        .filter(route -> "execution_status".equals(route.getId()))
        .blockFirst();

    assertThat(executionStatusRoute).isNotNull();

    String predicateString = executionStatusRoute.getPredicate().toString();
    assertThat(predicateString)
        .contains("GET")
        .contains("/api/status");
  }

  @Test
  void testReportServiceRouteHasCorrectPredicates() {
    Flux<Route> routes = routeLocator.getRoutes();

    Route reportRoute = routes
        .filter(route -> "report_service".equals(route.getId()))
        .blockFirst();

    assertThat(reportRoute).isNotNull();

    String predicateString = reportRoute.getPredicate().toString();
    assertThat(predicateString)
        .contains("GET")
        .contains("/api/report");
  }

  @Test
  void testExecutionRunRouteHasFilters() {
    Flux<Route> routes = routeLocator.getRoutes();

    Route executionRunRoute = routes
        .filter(route -> "execution_run".equals(route.getId()))
        .blockFirst();

    assertThat(executionRunRoute).isNotNull();
    assertThat(executionRunRoute.getFilters()).isNotEmpty();
  }

  @Test
  void testAllRoutesHaveFilters() {
    Flux<Route> routes = routeLocator.getRoutes();

    List<Route> routeList = routes.collectList().block();

    for (Route route : routeList) {
      assertThat(route.getFilters())
          .withFailMessage("Route %s should have filters", route.getId())
          .isNotEmpty();
    }
  }
}