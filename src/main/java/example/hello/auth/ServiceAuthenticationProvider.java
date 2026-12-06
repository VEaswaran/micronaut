package example.hello.auth;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpRequest;
import io.micronaut.security.authentication.AuthenticationFailureReason;
import io.micronaut.security.authentication.AuthenticationRequest;
import io.micronaut.security.authentication.AuthenticationResponse;
import io.micronaut.security.authentication.provider.HttpRequestAuthenticationProvider;
import jakarta.inject.Singleton;

import java.util.List;

/**
 * Validates HTTP Basic credentials (decoded by Micronaut Security) against the service credentials.
 * The authenticated principal is a fixed name so the username never travels further than this check.
 */
@Singleton
final class ServiceAuthenticationProvider<B> implements HttpRequestAuthenticationProvider<B> {

    static final String PRINCIPAL = "service";
    static final String ROLE = "SERVICE";

    private final ServiceCredentials credentials;

    ServiceAuthenticationProvider(ServiceCredentials credentials) {
        this.credentials = credentials;
    }

    @Override
    public AuthenticationResponse authenticate(@Nullable HttpRequest<B> request, AuthenticationRequest<String, String> authenticationRequest) {
        return credentials.matches(authenticationRequest.getIdentity(), authenticationRequest.getSecret())
                ? AuthenticationResponse.success(PRINCIPAL, List.of(ROLE))
                : AuthenticationResponse.failure(AuthenticationFailureReason.CREDENTIALS_DO_NOT_MATCH);
    }
}
