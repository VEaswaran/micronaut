package example.hello.secrets;

/**
 * Startup failure with a safe message: field, category and corrective action only, no secret values or SDK payloads.
 */
public final class SecretLoadException extends RuntimeException {

    public enum Category {
        MISSING_REFERENCE("Set the property to projects/<project>/secrets/<name>/versions/<number>."),
        INVALID_REFERENCE("Use a pinned version: projects/<project>/secrets/<name>/versions/<number> ('latest' is not allowed)."),
        CREDENTIALS_UNAVAILABLE("Run 'gcloud auth application-default login' locally, or check Workload Identity on GKE."),
        UNAUTHENTICATED("Refresh Application Default Credentials or check the workload identity binding."),
        PERMISSION_DENIED("Grant roles/secretmanager.secretAccessor on this secret to the runtime identity."),
        NOT_FOUND("Check the project, secret name and version number."),
        VERSION_DISABLED("Enable the secret version or reference an enabled version."),
        UNAVAILABLE("Secret Manager was unreachable after bounded retries; check network access and retry."),
        INTEGRITY_FAILURE("The payload checksum did not match; retry and check the secret version."),
        INVALID_VALUE("Store a payload that matches the documented format for this field."),
        UNEXPECTED("Check Secret Manager status and the runtime configuration.");

        private final String action;

        Category(String action) {
            this.action = action;
        }

        public String action() {
            return action;
        }
    }

    private final Category category;
    private final String field;

    public SecretLoadException(Category category) {
        this(category, null);
    }

    SecretLoadException(Category category, String field) {
        super((field == null ? "Secret" : field) + " could not be loaded: " + category.name() + ". " + category.action(), null, false, false);
        this.category = category;
        this.field = field;
    }

    SecretLoadException forField(String name) {
        return new SecretLoadException(category, name);
    }

    public Category category() {
        return category;
    }

    public String field() {
        return field;
    }
}
