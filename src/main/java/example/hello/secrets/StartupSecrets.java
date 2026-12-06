package example.hello.secrets;

import example.hello.logging.AppEvent;
import example.hello.logging.AppLog;

import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Loads one pinned secret version at startup, validates it in memory and logs only the field and reference.
 * Any failure aborts startup; there is no fallback value.
 */
public final class StartupSecrets {

    private static final Pattern PINNED_VERSION =
            Pattern.compile("^projects/[a-z0-9][a-z0-9-]{0,62}/secrets/[A-Za-z0-9_-]{1,255}/versions/[1-9][0-9]{0,18}$");

    private StartupSecrets() {
    }

    public static String load(String field, String property, String secretVersion, SecretSource source, Predicate<String> valid) {
        try {
            String value = read(secretVersion, source, valid);
            AppLog.info(StartupSecrets.class, AppEvent.SECRET_LOADED, "field", field, "secretVersion", secretVersion);
            return value;
        } catch (SecretLoadException e) {
            AppLog.error(StartupSecrets.class, AppEvent.SECRET_LOAD_FAILED, null,
                    "field", field, "property", property, "category", e.category().name(), "action", e.category().action());
            throw e.forField(field);
        }
    }

    private static String read(String secretVersion, SecretSource source, Predicate<String> valid) {
        if (secretVersion == null || secretVersion.isBlank()) {
            throw new SecretLoadException(SecretLoadException.Category.MISSING_REFERENCE);
        }
        if (!PINNED_VERSION.matcher(secretVersion).matches()) {
            throw new SecretLoadException(SecretLoadException.Category.INVALID_REFERENCE);
        }
        String value = stripLineTerminator(source.access(secretVersion));
        if (value == null || !valid.test(value)) {
            throw new SecretLoadException(SecretLoadException.Category.INVALID_VALUE);
        }
        return value;
    }

    /** Tolerates a single trailing newline, which shell tools commonly add when creating secrets. */
    private static String stripLineTerminator(String value) {
        if (value == null) {
            return null;
        }
        if (value.endsWith("\r\n")) {
            return value.substring(0, value.length() - 2);
        }
        return value.endsWith("\n") ? value.substring(0, value.length() - 1) : value;
    }
}
