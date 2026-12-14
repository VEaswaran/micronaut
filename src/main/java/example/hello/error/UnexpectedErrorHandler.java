package example.hello.error;

import example.hello.logging.AppEvent;
import example.hello.logging.AppLog;
import example.hello.web.RequestContext;
import io.micronaut.context.annotation.Requires;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import jakarta.inject.Singleton;

/**
 * Handles exceptions no more specific handler claims: logs them once and returns a generic 500.
 */
@Produces
@Singleton
@Requires(classes = {Exception.class, ExceptionHandler.class})
final class UnexpectedErrorHandler implements ExceptionHandler<Exception, HttpResponse<ErrorResponse>> {

    @Override
    public HttpResponse<ErrorResponse> handle(HttpRequest request, Exception exception) {
        ApiError error = ApiError.INTERNAL_ERROR;
        RequestContext.markFailure(request, error.name());
        AppLog.error(UnexpectedErrorHandler.class, AppEvent.REQUEST_FAILED, exception,
                "requestId", RequestContext.requestId(request),
                "method", RequestContext.method(request),
                "route", RequestContext.route(request),
                "reason", error.name());
        return error.toResponse(RequestContext.requestId(request));
    }
}
