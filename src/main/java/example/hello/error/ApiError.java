package example.hello.error;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.MediaType;
import io.micronaut.http.MutableHttpResponse;

public enum ApiError {
    AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "Authentication is required.",
            "Send service credentials using HTTP Basic authentication (Authorization: Basic)."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Credentials are invalid.",
            "Check the service username and password configured for this environment."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "Access denied.", "The authenticated caller is not allowed to use this resource."),
    CLIENT_ID_REQUIRED(HttpStatus.BAD_REQUEST, "Client ID is required.", "Send the X-Client-Id request header."),
    CLIENT_ID_INVALID(HttpStatus.BAD_REQUEST, "Client ID is invalid.",
            "Send exactly one X-Client-Id header containing 1-64 letters, digits, hyphens or underscores."),
    CLIENT_ID_NOT_ALLOWED(HttpStatus.FORBIDDEN, "Client ID is not allowed.", "Use a client ID registered for this environment."),
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "Request is invalid.", "Check the request and try again."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found.", "Check the request path."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed.", "Use a method listed in the Allow response header."),
    NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "Response type not available.", "Accept a media type documented for this endpoint."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type.", "Send a content type documented for this endpoint."),
    REQUEST_FAILED(HttpStatus.BAD_REQUEST, "Request could not be processed.", "Check the request and try again."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.",
            "Retry later. If the problem persists, contact support with the X-Request-Id response header value.");

    private final HttpStatus status;
    private final String message;
    private final String description;

    ApiError(HttpStatus status, String message, String description) {
        this.status = status;
        this.message = message;
        this.description = description;
    }

    public HttpStatus status() {
        return status;
    }

    public ErrorResponse body() {
        return ErrorResponse.of(name(), message, description);
    }

    public MutableHttpResponse<ErrorResponse> toResponse() {
        return HttpResponse.<ErrorResponse>status(status).contentType(MediaType.APPLICATION_JSON_TYPE).body(body());
    }

    public static ApiError forStatus(int code) {
        return switch (code) {
            case 400 -> BAD_REQUEST;
            case 401 -> AUTHENTICATION_REQUIRED;
            case 403 -> ACCESS_DENIED;
            case 404 -> NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 406 -> NOT_ACCEPTABLE;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            default -> code >= 500 ? INTERNAL_ERROR : REQUEST_FAILED;
        };
    }
}
