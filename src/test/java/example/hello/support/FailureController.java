package example.hello.support;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.rules.SecurityRule;

/**
 * Test-only endpoint that fails with sensitive-looking text, to prove it never reaches responses or logs.
 */
@Controller("/test-support")
@Secured(SecurityRule.IS_AUTHENTICATED)
class FailureController {

    public static final String MARKER = "SENSITIVE-MARKER-4111111111111111";

    @Get("/failure")
    String failure() {
        throw new IllegalStateException("password=" + MARKER, new IllegalArgumentException("email=" + MARKER + "@example.com"));
    }
}
