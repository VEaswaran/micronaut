package example.hello.auth;

import example.hello.secrets.SecretSource;
import example.hello.secrets.StartupSecrets;
import io.micronaut.context.annotation.Context;
import io.micronaut.context.annotation.Property;
import io.micronaut.core.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Pattern;

/**
 * Service-to-service Basic credentials, loaded once at startup from Secret Manager. Only SHA-256 digests are
 * kept in memory, and comparison is constant time over both fields so timing reveals neither which field
 * failed nor the expected length.
 */
@Context
public final class ServiceCredentials {

    static final String USERNAME_PROPERTY = "hello.basic-auth.username-secret-version";
    static final String PASSWORD_PROPERTY = "hello.basic-auth.password-secret-version";
    static final int MIN_PASSWORD_LENGTH = 16;
    static final int MAX_PASSWORD_LENGTH = 256;
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");

    private final byte[] usernameDigest;
    private final byte[] passwordDigest;

    ServiceCredentials(@Nullable @Property(name = USERNAME_PROPERTY) String usernameVersion,
                       @Nullable @Property(name = PASSWORD_PROPERTY) String passwordVersion,
                       SecretSource source) {
        this.usernameDigest = digest(StartupSecrets.load("basicAuthUsername", USERNAME_PROPERTY, usernameVersion, source,
                value -> USERNAME.matcher(value).matches()));
        this.passwordDigest = digest(StartupSecrets.load("basicAuthPassword", PASSWORD_PROPERTY, passwordVersion, source,
                ServiceCredentials::isAcceptablePassword));
    }

    static boolean isAcceptablePassword(String value) {
        return value.length() >= MIN_PASSWORD_LENGTH && value.length() <= MAX_PASSWORD_LENGTH
                && value.chars().noneMatch(Character::isISOControl);
    }

    public boolean matches(String username, String password) {
        boolean user = MessageDigest.isEqual(usernameDigest, digest(username == null ? "" : username));
        boolean pass = MessageDigest.isEqual(passwordDigest, digest(password == null ? "" : password));
        return user & pass;
    }

    private static byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    @Override
    public String toString() {
        return "ServiceCredentials[REDACTED]";
    }
}
