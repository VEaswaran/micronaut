package example.hello.error;

/**
 * Business or validation failure with a known {@link ApiError}. Rendered by {@link ApiExceptionHandler}.
 */
public final class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ApiError error;

    public ApiException(ApiError error) {
        super(error.name());
        this.error = error;
    }

    public ApiError error() {
        return error;
    }
}
