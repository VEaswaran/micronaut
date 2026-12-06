package example.hello.clientid;

import example.hello.secrets.SecretSource;
import example.hello.secrets.StartupSecrets;
import io.micronaut.context.annotation.Context;
import io.micronaut.context.annotation.Property;
import io.micronaut.core.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Loads the expected client ID once at startup. Eager ({@link Context}) so the server never accepts traffic
 * without it; probes therefore never call Secret Manager.
 */
@Context
public final class ExpectedClientId {

    static final String PROPERTY = "hello.client-id.secret-version";

    private final byte[] value;

    ExpectedClientId(@Nullable @Property(name = PROPERTY) String secretVersion, SecretSource source) {
        this.value = StartupSecrets.load("clientId", PROPERTY, secretVersion, source, ClientIdFormat::isValid)
                .getBytes(StandardCharsets.UTF_8);
    }

    public boolean matches(String candidate) {
        return candidate != null && MessageDigest.isEqual(value, candidate.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String toString() {
        return "ExpectedClientId[REDACTED]";
    }
}
