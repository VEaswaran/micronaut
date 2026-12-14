package example.hello.draft;

import example.hello.error.ApiError;
import example.hello.error.ErrorResponse;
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
 * Maps a malformed {@code include} query parameter to a 400 {@link ApiError#INVALID_INCLUDE} response.
 */
@Produces
@Singleton
@Requires(classes = {IncludeSelection.InvalidIncludeException.class, ExceptionHandler.class})
final class InvalidIncludeHandler
        implements ExceptionHandler<IncludeSelection.InvalidIncludeException, HttpResponse<ErrorResponse>> {

    @Override
    public HttpResponse<ErrorResponse> handle(HttpRequest request, IncludeSelection.InvalidIncludeException exception) {
        ApiError error = ApiError.INVALID_INCLUDE;
        RequestContext.markFailure(request, error.name());
        AppLog.error(InvalidIncludeHandler.class, AppEvent.REQUEST_FAILED, exception,
                "requestId", RequestContext.requestId(request),
                "method", RequestContext.method(request),
                "route", RequestContext.route(request),
                "reason", error.name());
        return error.toResponse(RequestContext.requestId(request));
    }
}
