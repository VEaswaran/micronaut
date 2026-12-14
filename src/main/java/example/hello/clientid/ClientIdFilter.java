package example.hello.clientid;

import example.hello.error.ApiError;
import example.hello.logging.AppEvent;
import example.hello.logging.AppLog;
import example.hello.web.RequestContext;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.core.order.Ordered;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.RequestFilter;
import io.micronaut.http.annotation.ServerFilter;
import io.micronaut.http.filter.ServerFilterPhase;

import java.util.List;

/**
 * Requires exactly one registered X-Client-Id on business endpoints. Health probes are not matched.
 * The submitted value is never logged.
 */
@ServerFilter({"/hello", "/hello/**", "/orders", "/orders/**"})
final class ClientIdFilter implements Ordered {

    private final ExpectedClientId expectedClientId;

    ClientIdFilter(ExpectedClientId expectedClientId) {
        this.expectedClientId = expectedClientId;
    }

    @RequestFilter
    @Nullable
    HttpResponse<?> validate(HttpRequest<?> request) {
        ApiError rejection = check(request.getHeaders().getAll(ClientIdFormat.HEADER));
        String requestId = RequestContext.requestId(request);
        if (rejection == null) {
            AppLog.debug(ClientIdFilter.class, AppEvent.CLIENT_ID_ACCEPTED, "requestId", requestId);
            return null;
        }
        RequestContext.markFailure(request, rejection.name());
        AppLog.debug(ClientIdFilter.class, AppEvent.CLIENT_ID_REJECTED, "requestId", requestId, "reason", rejection.name());
        return rejection.toResponse(requestId);
    }

    private ApiError check(List<String> values) {
        if (values.isEmpty() || (values.size() == 1 && values.getFirst().isBlank())) {
            return ApiError.CLIENT_ID_REQUIRED;
        }
        if (values.size() > 1 || !ClientIdFormat.isValid(values.getFirst())) {
            return ApiError.CLIENT_ID_INVALID;
        }
        return expectedClientId.matches(values.getFirst()) ? null : ApiError.CLIENT_ID_NOT_ALLOWED;
    }

    @Override
    public int getOrder() {
        // After Micronaut Security: unauthenticated callers get 401 before the client ID is examined.
        return ServerFilterPhase.SECURITY.after();
    }
}
