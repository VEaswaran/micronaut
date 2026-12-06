package example.hello.web;

import io.micronaut.http.HttpRequest;
import io.micronaut.web.router.RouteAttributes;
import io.micronaut.web.router.UriRouteMatch;

import java.util.regex.Pattern;

/**
 * Per-request values shared by filters and error handlers. Only bounded, non-sensitive values are exposed.
 */
public final class RequestContext {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String UNMATCHED_ROUTE = "UNMATCHED";

    private static final String REQUEST_ID = "hello.request-id";
    private static final String STARTED_NANOS = "hello.started-nanos";
    private static final String FAILURE = "hello.failure";
    private static final Pattern METHOD = Pattern.compile("[A-Z]{1,10}");

    private RequestContext() {
    }

    static void start(HttpRequest<?> request, String requestId, long startedNanos) {
        request.setAttribute(REQUEST_ID, requestId);
        request.setAttribute(STARTED_NANOS, startedNanos);
    }

    public static String requestId(HttpRequest<?> request) {
        return request.getAttribute(REQUEST_ID, String.class).orElse(null);
    }

    static long startedNanos(HttpRequest<?> request) {
        return request.getAttribute(STARTED_NANOS, Long.class).orElse(System.nanoTime());
    }

    public static void markFailure(HttpRequest<?> request, String code) {
        request.setAttribute(FAILURE, code);
    }

    static String failure(HttpRequest<?> request) {
        return request.getAttribute(FAILURE, String.class).orElse(null);
    }

    public static String method(HttpRequest<?> request) {
        String method = request.getMethodName();
        return method != null && METHOD.matcher(method).matches() ? method : "OTHER";
    }

    /** The matched route template, never the raw path, so path parameters and query strings stay out of logs. */
    public static String route(HttpRequest<?> request) {
        return RouteAttributes.getRouteMatch(request)
                .filter(UriRouteMatch.class::isInstance)
                .map(match -> ((UriRouteMatch<?, ?>) match).getRouteInfo().getUriMatchTemplate().toPathString())
                .orElse(UNMATCHED_ROUTE);
    }
}
