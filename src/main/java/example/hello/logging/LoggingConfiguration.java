package example.hello.logging;

import io.micronaut.context.annotation.Context;
import io.micronaut.context.annotation.Property;
import io.micronaut.context.env.Environment;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.runtime.server.event.ServerStartupEvent;
import io.micronaut.runtime.event.annotation.EventListener;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Applies profile logging settings at startup. Invalid redaction keys fail startup; the built-in keys apply regardless.
 */
@Context
final class LoggingConfiguration {

    private static final Set<String> LEVELS = Set.of("TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL", "OFF");

    private final Environment environment;

    LoggingConfiguration(@Nullable @Property(name = "app.logging.redaction.additional-keys") List<String> additionalKeys,
                         Environment environment) {
        this.environment = environment;
        AppLog.configureAdditionalKeys(additionalKeys == null ? List.of() : additionalKeys);
        String level = System.getenv("APP_LOG_LEVEL");
        if (level != null && !LEVELS.contains(level.toUpperCase(Locale.ROOT))) {
            AppLog.warn(LoggingConfiguration.class, AppEvent.LOG_CONFIGURATION_INVALID,
                    "setting", "APP_LOG_LEVEL", "action", "Use one of DEBUG, INFO, WARN or ERROR.");
        }
    }

    @EventListener
    void onStartup(ServerStartupEvent event) {
        AppLog.info(LoggingConfiguration.class, AppEvent.APPLICATION_STARTED,
                "environments", List.copyOf(environment.getActiveNames()),
                "port", event.getSource().getPort());
    }
}
