package example.hello.error;

import example.hello.web.RequestContext;
import io.micronaut.context.annotation.Replaces;
import io.micronaut.http.HttpHeaders;
import io.micronaut.http.MediaType;
import io.micronaut.http.MutableHttpResponse;
import io.micronaut.http.server.exceptions.response.ErrorContext;
import io.micronaut.http.server.exceptions.response.ErrorResponseProcessor;
import jakarta.inject.Singleton;

/**
 * Renders every framework-generated error (401 from Micronaut Security, 404, 405, conversion failures, ...)
 * in the API error format. Headers set by the framework (WWW-Authenticate, Allow) are kept.
 * Framework exception messages are never copied into the body because they can echo request input.
 */
@Singleton
@Replaces(ErrorResponseProcessor.class)
final class ApiErrorResponseProcessor implements ErrorResponseProcessor<ErrorResponse> {

    @Override
    public MutableHttpResponse<ErrorResponse> processResponse(ErrorContext errorContext, MutableHttpResponse<?> baseResponse) {
        ApiError error = ApiError.forStatus(baseResponse.code());
        if (error == ApiError.AUTHENTICATION_REQUIRED && errorContext.getRequest().getHeaders().contains(HttpHeaders.AUTHORIZATION)) {
            error = ApiError.INVALID_CREDENTIALS;
        }
        RequestContext.markFailure(errorContext.getRequest(), error.name());
        String requestId = RequestContext.requestId(errorContext.getRequest());
        return baseResponse.contentType(MediaType.APPLICATION_JSON_TYPE).body(error.body(requestId));
    }
}
