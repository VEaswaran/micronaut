package example.hello.logging;

import java.util.Set;

/**
 * A structured log event with a fixed message and an allowlist of fields. Fields outside the allowlist are dropped.
 */
public interface LogEvent {

    String eventName();

    String message();

    Set<String> fields();
}
