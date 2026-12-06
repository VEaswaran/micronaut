package example.hello.logging;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single entry point for application log events. Each event is filtered against its field allowlist,
 * redacted and serialized here, before any Log4j appender sees it. Exception messages are never written:
 * only exception classes and bounded stack frames.
 */
public final class AppLog {

    public static final String LOGGER_NAME = "example.hello.events";
    static final int MAX_FRAMES = 15;
    static final int MAX_CAUSES = 5;

    private static final Logger LOGGER = LogManager.getLogger(LOGGER_NAME);
    private static volatile LogRedactor redactor = LogRedactor.defaults();
    private static volatile Clock clock = Clock.systemUTC();

    private AppLog() {
    }

    /** Adds configured keys to the built-in protected keys. Invalid input leaves the current policy in place. */
    public static void configureAdditionalKeys(Collection<String> additionalKeys) {
        redactor = LogRedactor.withAdditionalKeys(additionalKeys);
    }

    public static void debug(Class<?> source, LogEvent event, Object... keyValues) {
        log(Level.DEBUG, source, event, null, keyValues);
    }

    public static void info(Class<?> source, LogEvent event, Object... keyValues) {
        log(Level.INFO, source, event, null, keyValues);
    }

    public static void warn(Class<?> source, LogEvent event, Object... keyValues) {
        log(Level.WARN, source, event, null, keyValues);
    }

    public static void error(Class<?> source, LogEvent event, Throwable error, Object... keyValues) {
        log(Level.ERROR, source, event, error, keyValues);
    }

    private static void log(Level level, Class<?> source, LogEvent event, Throwable error, Object... keyValues) {
        if (LOGGER.isEnabled(level)) {
            LOGGER.log(level, render(level, source, event, error, Instant.now(clock), redactor, keyValues));
        }
    }

    static String render(Level level, Class<?> source, LogEvent event, Throwable error, Instant timestamp,
                         LogRedactor policy, Object... keyValues) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("timestamp", timestamp.toString());
        line.put("severity", severity(level));
        line.put("logger", source.getName());
        line.put("event", event.eventName());
        line.put("message", event.message());
        int dropped = 0;
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            String key = String.valueOf(keyValues[i]);
            Object value = keyValues[i + 1];
            if (!event.fields().contains(key) || line.containsKey(key)) {
                dropped++;
            } else if (value != null) {
                line.put(key, policy.sanitize(key, value));
            }
        }
        if (dropped > 0) {
            line.put("droppedFields", dropped);
        }
        if (error != null) {
            line.put("exception", describe(error));
        }
        return JsonLine.write(line);
    }

    private static Map<String, Object> describe(Throwable error) {
        Map<String, Object> exception = new LinkedHashMap<>();
        exception.put("class", error.getClass().getName());
        List<String> frames = new ArrayList<>();
        StackTraceElement[] trace = error.getStackTrace();
        for (int i = 0; i < Math.min(trace.length, MAX_FRAMES); i++) {
            StackTraceElement frame = trace[i];
            frames.add(frame.getClassName() + "." + frame.getMethodName() + ":" + frame.getLineNumber());
        }
        if (trace.length > MAX_FRAMES) {
            frames.add("... " + (trace.length - MAX_FRAMES) + " more");
        }
        exception.put("frames", frames);
        List<String> causes = new ArrayList<>();
        for (Throwable cause = error.getCause(); cause != null && cause != error && causes.size() < MAX_CAUSES; cause = cause.getCause()) {
            causes.add(cause.getClass().getName());
        }
        if (!causes.isEmpty()) {
            exception.put("causes", causes);
        }
        return exception;
    }

    private static String severity(Level level) {
        if (level.isMoreSpecificThan(Level.ERROR)) {
            return "ERROR";
        }
        if (level.isMoreSpecificThan(Level.WARN)) {
            return "WARNING";
        }
        return level.isMoreSpecificThan(Level.INFO) ? "INFO" : "DEBUG";
    }
}
