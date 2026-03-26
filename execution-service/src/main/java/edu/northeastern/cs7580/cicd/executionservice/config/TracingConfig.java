package edu.northeastern.cs7580.cicd.executionservice.config;

import io.micrometer.tracing.Tracer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides a no-op {@link Tracer} fallback when no real tracer is auto-configured.
 *
 * <p>This bean is only created when {@code micrometer-tracing-bridge-otel} has not
 * already registered a {@link Tracer} — for example, in integration test contexts
 * that run without a live OTel Collector.</p>
 */
@Configuration
public class TracingConfig {

  /**
   * Returns {@link Tracer#NOOP} when no other {@link Tracer} bean is present.
   *
   * @return no-op tracer that discards all spans
   */
  @Bean
  @ConditionalOnMissingBean(Tracer.class)
  public Tracer noopTracer() {
    return Tracer.NOOP;
  }
}
