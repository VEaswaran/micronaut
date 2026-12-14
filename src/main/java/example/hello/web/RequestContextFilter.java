package example.hello.web;

import example.hello.logging.AppEvent;
import example.hello.logging.AppLog;
import io.micronaut.core.order.Ordered;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.MutableHttpResponse;
import io.micronaut.http.annotation.RequestFilter;
import io.micronaut.http.annotation.ResponseFilter;
import io.micronaut.http.annotation.ServerFilter;
import io.micronaut.http.filter.ServerFilterPhase;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Outermost filter: assigns the request ID, returns it to the caller and logs one completion event per request.
 */
@ServerFilter(ServerFilter.MATCH_ALL_PATTERN)
final class RequestContextFilter implements Ordered {

    private static final String PROBE_PREFIX = "/health";
    private static final Pattern UUID_FORMAT = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    @RequestFilter
    void start(HttpRequest<?> request) {
        String supplied = request.getHeaders().get(RequestContext.REQUEST_ID_HEADER);
        String requestId = supplied != null && UUID_FORMAT.matcher(supplied).matches()
                ? supplied : UUID.randomUUID().toString();
        RequestContext.start(request, requestId, System.nanoTime());
    }

    @ResponseFilter
    void complete(HttpRequest<?> request, MutableHttpResponse<?> response) {
        String requestId = RequestContext.requestId(request);
        response.header(RequestContext.REQUEST_ID_HEADER, requestId);
        int status = response.code();
        if (status < 400 && request.getPath().startsWith(PROBE_PREFIX)) {
            return;
        }
        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - RequestContext.startedNanos(request));
        AppLog.info(RequestContextFilter.class, AppEvent.REQUEST_COMPLETED,
                "requestId", requestId,
                "method", RequestContext.method(request),
                "route", RequestContext.route(request),
                "status", status,
                "durationMs", durationMs,
                "reason", RequestContext.failure(request));
    }

    @Override
    public int getOrder() {
        return ServerFilterPhase.FIRST.order();
    }
}
