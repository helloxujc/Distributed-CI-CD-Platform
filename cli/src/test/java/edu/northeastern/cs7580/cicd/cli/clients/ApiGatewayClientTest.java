package edu.northeastern.cs7580.cicd.cli.clients;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunRequestDto;
import edu.northeastern.cs7580.cicd.cli.clients.dtos.RunResponseDto;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApiGatewayClientTest {

  private HttpServer server;
  private String baseUrl;

  @BeforeEach
  void setUp() throws Exception {
    server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    baseUrl = "http://localhost:" + server.getAddress().getPort();
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void executePipeline_success_parsesResponse() throws Exception {
    server.createContext("/api/v1/pipelines/execute", exchange -> {
      assertEquals("POST", exchange.getRequestMethod());
      String body = readUtf8(exchange.getRequestBody());
      // Basic request assertions (keep it simple and stable).
      // We just ensure the JSON contains expected fields.
      if (!body.contains("\"gitBranch\":\"main\"") || !body.contains("\"gitCommit\":\"latest\"")) {
        write(exchange, 400, "{\"message\":\"bad request\"}");
        return;
      }
      write(exchange, 200, "{\"runId\":123,\"status\":\"RUNNING\",\"message\":\"ok\"}");
    });
    server.start();

    ApiGatewayClient client = new ApiGatewayClient(baseUrl);
    RunRequestDto req = new RunRequestDto("default", null, "main", "latest");

    RunResponseDto resp = client.executePipeline(req);

    assertEquals(123L, resp.getRunId());
    assertEquals("RUNNING", resp.getStatus());
    assertEquals("ok", resp.getMessage());
  }

  @Test
  void executePipeline_non2xx_throws() throws Exception {
    server.createContext("/api/v1/pipelines/execute", exchange -> write(exchange, 500, "boom"));
    server.start();

    ApiGatewayClient client = new ApiGatewayClient(baseUrl);
    RunRequestDto req = new RunRequestDto("default", null, "main", "latest");

    RuntimeException ex = assertThrows(RuntimeException.class, () -> client.executePipeline(req));
    assertEquals(true, ex.getMessage().contains("HTTP 500"));
  }

  private static String readUtf8(InputStream in) throws IOException {
    byte[] bytes = in.readAllBytes();
    return new String(bytes, StandardCharsets.UTF_8);
  }

  private static void write(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
