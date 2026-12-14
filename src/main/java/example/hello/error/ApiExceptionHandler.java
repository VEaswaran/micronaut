package example.hello.error;

import example.hello.web.RequestContext;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import jakarta.inject.Singleton;

/**
 * Maps an {@link ApiException} to its declared status and the standard error body.
 */
@Produces
@Singleton
final class ApiExceptionHandler implements ExceptionHandler<ApiException, HttpResponse<ErrorResponse>> {

    @Override
    public HttpResponse<ErrorResponse> handle(HttpRequest request, ApiException exception) {
        RequestContext.markFailure(request, exception.error().name());
        return exception.error().toResponse(RequestContext.requestId(request));
    }
}
