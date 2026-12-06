package example.hello;

import example.hello.secrets.SecretLoadException;
import example.hello.secrets.SecretLoadException.Category;
import example.hello.support.FakeSecretSource;
import example.hello.support.LogCapture;
import io.micronaut.context.ApplicationContext;
import io.micronaut.context.env.Environment;
import io.micronaut.runtime.server.EmbeddedServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Startup must fail, without exposing values, whenever a required secret cannot be loaded. There is no fallback.
 */
class StartupSecretsTest {

    private static final String VALUE_MARKER = "VALUEMARKER";

    @ParameterizedTest
    @CsvSource({
            "hello.client-id.secret-version,           clientId",
            "hello.basic-auth.username-secret-version, basicAuthUsername",
            "hello.basic-auth.password-secret-version, basicAuthPassword",
    })
    void missingReferenceFailsAndNamesTheField(String property, String field) {
        Map<String, Object> properties = FakeSecretSource.references();
        properties.remove(property);

        SecretLoadException error = assertStartupFails(properties, Category.MISSING_REFERENCE);

        assertEquals(field, error.field());
    }

    @Test
    void unpinnedOrMalformedReferenceIsRejected() {
        for (String reference : List.of(
                "projects/test-project/secrets/hello-basic-password/versions/latest",
                "projects/test-project/secrets/hello-basic-password",
                "hello-basic-password")) {
            Map<String, Object> properties = FakeSecretSource.references();
            properties.put("hello.basic-auth.password-secret-version", reference);
            assertStartupFails(properties, Category.INVALID_REFERENCE);
        }
    }

    @ParameterizedTest
    @EnumSource(value = Category.class, names = {"PERMISSION_DENIED", "NOT_FOUND", "UNAVAILABLE", "CREDENTIALS_UNAVAILABLE"})
    void secretManagerFailuresAbortStartup(Category category) {
        for (String secret : List.of("hello-client-id", "hello-basic-username", "hello-basic-password")) {
            assertStartupFails(with("fake.secret." + secret + ".failure", category.name()), category);
        }
    }

    @Test
    void invalidValuesAreRejectedWithoutBeingLogged() {
        Map<String, List<String>> invalid = Map.of(
                "hello-client-id", List.of(FakeSecretSource.EMPTY, "has space " + VALUE_MARKER, VALUE_MARKER + "," + VALUE_MARKER, "x".repeat(65)),
                "hello-basic-username", List.of(FakeSecretSource.EMPTY, "user:" + VALUE_MARKER, "space " + VALUE_MARKER),
                "hello-basic-password", List.of(FakeSecretSource.EMPTY, "s-" + VALUE_MARKER, "tab\t" + VALUE_MARKER + "-padding", "p".repeat(257)));
        invalid.forEach((secret, values) -> {
            for (String value : values) {
                try (LogCapture logs = LogCapture.start()) {
                    SecretLoadException error = assertStartupFails(with("fake.secret." + secret + ".value", value), Category.INVALID_VALUE);
                    assertFalse(error.getMessage().contains(VALUE_MARKER));
                    assertFalse(logs.text().contains(VALUE_MARKER));
                }
            }
        });
    }

    @Test
    void validSecretsStartAndOnlyRequiredSecretsAreRequested() throws InterruptedException {
        try (LogCapture logs = LogCapture.start();
             EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, FakeSecretSource.references(), Environment.TEST)) {
            FakeSecretSource source = server.getApplicationContext().getBean(FakeSecretSource.class);
            assertEquals(Set.of(FakeSecretSource.CLIENT_ID_VERSION, FakeSecretSource.USERNAME_VERSION, FakeSecretSource.PASSWORD_VERSION),
                    Set.copyOf(source.requested()));
            for (String field : List.of("clientId", "basicAuthUsername", "basicAuthPassword")) {
                logs.awaitLine(l -> l.contains("\"secret.loaded\"") && l.contains("\"field\":\"" + field + "\""));
            }
            String text = logs.text();
            assertFalse(text.contains(FakeSecretSource.CLIENT_ID));
            assertFalse(text.contains(FakeSecretSource.USERNAME));
            assertFalse(text.contains(FakeSecretSource.PASSWORD));
            logs.awaitLine(l -> l.contains("\"application.started\""));
        }
    }

    @Test
    void trailingNewlineFromShellToolsIsTolerated() {
        Map<String, Object> properties = with("fake.secret.hello-basic-password.value", FakeSecretSource.PASSWORD + "\n");
        properties.put("fake.secret.hello-client-id.value", FakeSecretSource.CLIENT_ID + "\r\n");
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, properties, Environment.TEST)) {
            assertTrue(server.isRunning());
        }
    }

    private static Map<String, Object> with(String key, Object value) {
        Map<String, Object> properties = new HashMap<>(FakeSecretSource.references());
        properties.put(key, value);
        return properties;
    }

    private static SecretLoadException assertStartupFails(Map<String, Object> properties, Category expected) {
        try (LogCapture logs = LogCapture.start()) {
            RuntimeException failure = assertThrows(RuntimeException.class,
                    () -> ApplicationContext.run(EmbeddedServer.class, properties, Environment.TEST).close());
            SecretLoadException cause = findCause(failure);
            assertNotNull(cause, "Expected SecretLoadException in cause chain");
            assertEquals(expected, cause.category());
            String event = logs.awaitLine(l -> l.contains("\"secret.load_failed\""));
            assertTrue(event.contains("\"category\":\"" + expected.name() + "\""));
            assertTrue(event.contains("\"severity\":\"ERROR\""));
            assertTrue(event.contains("\"property\":\"hello."));
            return cause;
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    private static SecretLoadException findCause(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SecretLoadException e) {
                return e;
            }
        }
        return null;
    }
}
