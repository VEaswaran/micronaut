package example.hello;

import example.hello.support.FakeSecretSource;
import io.micronaut.context.ApplicationContext;
import io.micronaut.context.env.Environment;
import io.micronaut.json.JsonMapper;
import io.micronaut.runtime.server.EmbeddedServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import javax.sql.DataSource;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opt-in check against a running local CockroachDB. Skipped unless COCKROACH_JDBC_URL is set, e.g.
 * {@code jdbc:postgresql://127.0.0.1:26257/order?sslmode=disable}.
 */
@EnabledIfEnvironmentVariable(named = "COCKROACH_JDBC_URL", matches = "jdbc:postgresql://.+")
class CockroachConnectionTest {

    @Test
    void connectsRunsFlywayAndKeepsReadinessIndependentOfTheDatabase() throws Exception {
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, FakeSecretSource.references(), "cockroach", Environment.TEST)) {
            DataSource dataSource = server.getApplicationContext().getBean(DataSource.class);
            try (Connection connection = dataSource.getConnection()) {
                try (ResultSet result = connection.createStatement().executeQuery("SELECT version()")) {
                    assertTrue(result.next());
                    assertTrue(result.getString(1).startsWith("CockroachDB"), "Expected a CockroachDB server");
                }
                try (ResultSet tables = connection.getMetaData().getTables(null, null, "flyway_schema_history", null)) {
                    assertTrue(tables.next(), "Flyway should have created its schema history table");
                }
            }

            HttpResponse<String> readiness = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(server.getURI().resolve("/health/readiness")).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, readiness.statusCode());
            JsonMapper json = server.getApplicationContext().getBean(JsonMapper.class);
            assertEquals(Map.of("status", "UP"), json.readValue(readiness.body(), Map.class));
        }
    }
}
