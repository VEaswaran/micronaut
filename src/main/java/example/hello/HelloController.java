package example.hello;

import example.hello.clientid.ClientIdFormat;
import example.hello.error.ErrorResponse;
import example.hello.web.RequestContext;
import io.micronaut.context.annotation.Property;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Header;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.rules.SecurityRule;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@Controller("/hello")
@Secured(SecurityRule.IS_AUTHENTICATED)
class HelloController {

    private static final String UUID_FORMAT = "uuid";

    private final String message;

    HelloController(@Property(name = "hello.message") String message) {
        this.message = message;
    }

    /**
     * The client ID is validated by {@code ClientIdFilter} before this method runs; it is bound here only so the
     * OpenAPI contract documents the required header.
     */
    @Get(produces = MediaType.TEXT_PLAIN)
    @Operation(operationId = "getHello", summary = "Return the configured greeting.",
            security = @SecurityRequirement(name = Application.BASIC_AUTH), responses = {
            @ApiResponse(responseCode = "200", description = "Configured greeting.",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER,
                            description = "Server-generated request ID for log correlation.", schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.TEXT_PLAIN, schema = @Schema(type = "string"))),
            @ApiResponse(responseCode = "400", description = "X-Client-Id is missing, blank, repeated or malformed (CLIENT_ID_REQUIRED, CLIENT_ID_INVALID).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Service credentials missing or invalid (AUTHENTICATION_REQUIRED, INVALID_CREDENTIALS). Checked before X-Client-Id.",
                    headers = {
                            @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                            @io.swagger.v3.oas.annotations.headers.Header(name = "WWW-Authenticate", description = "Basic challenge.", schema = @Schema(type = "string"))},
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "X-Client-Id is well formed but not registered (CLIENT_ID_NOT_ALLOWED).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class)))
    })
    String hello(@Header(ClientIdFormat.HEADER)
                 @Parameter(description = "Caller identifier registered for this environment. Identification only, not authentication.",
                         schema = @Schema(type = "string", pattern = ClientIdFormat.PATTERN, minLength = 1, maxLength = ClientIdFormat.MAX_LENGTH))
                 String clientId) {
        return message;
    }
}
