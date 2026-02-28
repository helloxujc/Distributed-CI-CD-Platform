package edu.northeastern.cs7580.cicd.executionservice.config;

import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus;
import io.r2dbc.postgresql.PostgresqlConnectionConfiguration;
import io.r2dbc.postgresql.PostgresqlConnectionFactory;
import io.r2dbc.postgresql.codec.EnumCodec;
import io.r2dbc.spi.ConnectionFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.r2dbc.config.AbstractR2dbcConfiguration;

@Configuration
public class R2dbcConfig extends AbstractR2dbcConfiguration {

  @Value("${spring.r2dbc.host}")
  private String host;

  @Value("${spring.r2dbc.port:5432}")
  private int port;

  @Value("${spring.r2dbc.database}")
  private String database;

  @Value("${spring.r2dbc.username}")
  private String username;

  @Value("${spring.r2dbc.password}")
  private String password;

  /**
   * Builds a {@link PostgresqlConnectionFactory} with {@link EnumCodec} registered
   * for the {@code execution_status} PostgreSQL ENUM.
   *
   * <p>The codec name {@code "execution_status"} must match the ENUM type name
   * in PostgreSQL exactly (case-sensitive).
   */
  @Override
  public ConnectionFactory connectionFactory() {
    return new PostgresqlConnectionFactory(
        PostgresqlConnectionConfiguration.builder()
            .host(host)
            .port(port)
            .database(database)
            .username(username)
            .password(password)
            .codecRegistrar(
                EnumCodec.builder()
                    .withEnum("execution_status", ExecutionStatus.class)
                    .build()
            )
            .build()
    );
  }
}