package example.hello.logging;

import java.util.Set;

public enum AppEvent implements LogEvent {
    APPLICATION_STARTED("application.started", "Application started.", "environments", "port"),
    SECRET_LOADED("secret.loaded", "Secret loaded from Secret Manager.", "field", "secretVersion"),
    SECRET_LOAD_FAILED("secret.load_failed", "Secret could not be loaded; startup aborted.", "field", "property", "category", "action"),
    CLIENT_ID_ACCEPTED("client_id.accepted", "Client ID accepted.", "requestId"),
    CLIENT_ID_REJECTED("client_id.rejected", "Client ID rejected.", "requestId", "reason"),
    REQUEST_COMPLETED("http.request.completed", "HTTP request completed.",
            "requestId", "method", "route", "status", "durationMs", "reason"),
    REQUEST_FAILED("http.request.failed", "Unexpected error while handling request.", "requestId", "method", "route", "reason"),
    LOG_CONFIGURATION_INVALID("logging.configuration_invalid", "Logging configuration is invalid.", "setting", "action");

    private final String eventName;
    private final String message;
    private final Set<String> fields;

    AppEvent(String eventName, String message, String... fields) {
        this.eventName = eventName;
        this.message = message;
        this.fields = Set.of(fields);
    }

    @Override
    public String eventName() {
        return eventName;
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public Set<String> fields() {
        return fields;
    }
}
