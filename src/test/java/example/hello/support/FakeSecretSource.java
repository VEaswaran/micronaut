package example.hello.support;

import example.hello.secrets.SecretLoadException;
import example.hello.secrets.SecretManagerSecretSource;
import example.hello.secrets.SecretSource;
import io.micronaut.context.annotation.Replaces;
import io.micronaut.context.env.Environment;
import jakarta.inject.Singleton;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Test-only replacement for Secret Manager returning synthetic values keyed by secret name. Simulate failures with
 * {@code fake.secret.<name>.failure=<Category>} or override payloads with {@code fake.secret.<name>.value}.
 */
@Singleton
@Replaces(SecretManagerSecretSource.class)
public class FakeSecretSource implements SecretSource {

    /** Property value standing in for an empty payload (empty property values are not propagated). */
    public static final String EMPTY = "__EMPTY__";
    public static final String CLIENT_ID = "synthetic-client-7";
    public static final String USERNAME = "synthetic-service";
    public static final String PASSWORD = "synthetic-password-0123456789";

    public static final String CLIENT_ID_VERSION = version("hello-client-id");
    public static final String USERNAME_VERSION = version("hello-basic-username");
    public static final String PASSWORD_VERSION = version("hello-basic-password");

    private static final Map<String, String> DEFAULTS = Map.of(
            "hello-client-id", CLIENT_ID,
            "hello-basic-username", USERNAME,
            "hello-basic-password", PASSWORD);

    private final List<String> requested = new CopyOnWriteArrayList<>();
    private final Environment environment;

    FakeSecretSource(Environment environment) {
        this.environment = environment;
    }

    public static String version(String secretName) {
        return "projects/test-project/secrets/" + secretName + "/versions/1";
    }

    /** Valid references for all required secrets. */
    public static Map<String, Object> references() {
        Map<String, Object> properties = new HashMap<>();
        properties.put("hello.client-id.secret-version", CLIENT_ID_VERSION);
        properties.put("hello.basic-auth.username-secret-version", USERNAME_VERSION);
        properties.put("hello.basic-auth.password-secret-version", PASSWORD_VERSION);
        return properties;
    }

    @Override
    public String access(String secretVersion) {
        requested.add(secretVersion);
        String name = secretVersion.split("/")[3];
        String failure = environment.getProperty("fake.secret." + name + ".failure", String.class).orElse(null);
        if (failure != null) {
            throw new SecretLoadException(SecretLoadException.Category.valueOf(failure));
        }
        String value = environment.getProperty("fake.secret." + name + ".value", String.class).orElse(DEFAULTS.get(name));
        return EMPTY.equals(value) ? "" : value;
    }

    public List<String> requested() {
        return List.copyOf(requested);
    }
}
