package example.hello.draft;

import example.hello.Application;
import example.hello.clientid.ClientIdFormat;
import example.hello.error.ErrorResponse;
import example.hello.web.RequestContext;
import io.micronaut.core.annotation.Nullable;
import jakarta.inject.Inject;
import io.micronaut.http.HttpHeaders;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.MediaType;
import io.micronaut.http.MutableHttpResponse;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Header;
import io.micronaut.http.annotation.PathVariable;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.http.exceptions.HttpStatusException;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.rules.SecurityRule;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

import java.util.UUID;

@Controller("/orders")
@Secured(SecurityRule.IS_AUTHENTICATED)
class DraftOrderController {

    private static final String UUID_FORMAT = "uuid";
    private static final String DRAFT_ORDER_ID_HEADER = "X-Draft-Order-Id";
    private static final String CUSTOMER_ID_HEADER = "X-Customer-Id";

    @Inject
    DraftOrderService draftOrderService;

    @Inject
    AddItemService addItemService;

    /**
     * The client ID is validated by {@code ClientIdFilter} before this method runs; it is bound here only so the
     * OpenAPI contract documents the required header.
     */
    @Get(value = "/draft/{draftOrderId}", produces = MediaType.APPLICATION_JSON)
    @Operation(operationId = "getDraftOrder", summary = "Return the draft order, optionally limited to selected blocks.",
            security = @SecurityRequirement(name = Application.BASIC_AUTH), responses = {
            @ApiResponse(responseCode = "200", description = "Draft order fields plus the requested blocks.",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER,
                            description = "Server-generated request ID for log correlation.", schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = "object"))),
            @ApiResponse(responseCode = "400", description = "X-Client-Id is invalid (CLIENT_ID_REQUIRED, CLIENT_ID_INVALID), customerId is missing or invalid (BAD_REQUEST), draftOrderId is not a UUID, or include contains an unknown block or key (INVALID_INCLUDE).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Service credentials missing or invalid (AUTHENTICATION_REQUIRED, INVALID_CREDENTIALS).",
                    headers = {
                            @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                            @io.swagger.v3.oas.annotations.headers.Header(name = "WWW-Authenticate", description = "Basic challenge.", schema = @Schema(type = "string"))},
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No open draft order exists with draftOrderId for customerId (NOT_FOUND).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "X-Client-Id is well formed but not registered (CLIENT_ID_NOT_ALLOWED).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class)))
    })
    DraftOrderResponse getDraftOrder(@Header(ClientIdFormat.HEADER)
                                      @Parameter(description = "Caller identifier registered for this environment. Identification only, not authentication.",
                                              schema = @Schema(type = "string", pattern = ClientIdFormat.PATTERN, minLength = 1, maxLength = ClientIdFormat.MAX_LENGTH))
                                      String clientId,
                                      @PathVariable
                                      @Parameter(description = "Draft order ID (UUID).", schema = @Schema(type = "string", format = UUID_FORMAT))
                                      UUID draftOrderId,
                                      @Header(CUSTOMER_ID_HEADER) @Nullable
                                      @Parameter(description = "Customer ID that owns the draft order. Sent in the X-Customer-Id header.", required = true,
                                              schema = @Schema(type = "string", maxLength = DraftOrderService.MAX_CUSTOMER_ID_LENGTH))
                                      String customerId,
                                      @QueryValue @Nullable
                                      @Parameter(description = "Comma-separated blocks (items, fulfillmentGroups, totals) or dotted keys (for example totals.taxTotal). Absent returns the whole draft. The draft's own fields are always returned.",
                                              schema = @Schema(type = "string"))
                                      String include) {
        return draftOrderService.openDraft(customerId, draftOrderId, IncludeSelection.parse(include))
                .orElseThrow(() -> new HttpStatusException(HttpStatus.NOT_FOUND, "Draft order not found."));
    }

    @Get(value = "/draft", produces = MediaType.APPLICATION_JSON)
    @Operation(operationId = "getOpenDraftOrder",
            summary = "Return the customer's open draft order, optionally limited to selected blocks.",
            security = @SecurityRequirement(name = Application.BASIC_AUTH), responses = {
            @ApiResponse(responseCode = "200", description = "The customer's open draft order with the requested blocks.",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = "object"))),
            @ApiResponse(responseCode = "400", description = "X-Client-Id is invalid, customerId is missing or invalid (BAD_REQUEST), or include is invalid (INVALID_INCLUDE).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "The customer has no open draft order (NOT_FOUND).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class)))
    })
    DraftOrderResponse getOpenDraftOrder(@Header(ClientIdFormat.HEADER)
                                         @Parameter(description = "Caller identifier registered for this environment. Identification only, not authentication.",
                                                 schema = @Schema(type = "string", pattern = ClientIdFormat.PATTERN, minLength = 1, maxLength = ClientIdFormat.MAX_LENGTH))
                                         String clientId,
                                         @Header(CUSTOMER_ID_HEADER) @Nullable
                                         @Parameter(description = "Customer ID that owns the draft order. Sent in the X-Customer-Id header.", required = true,
                                                 schema = @Schema(type = "string", maxLength = DraftOrderService.MAX_CUSTOMER_ID_LENGTH))
                                         String customerId,
                                         @QueryValue @Nullable
                                         @Parameter(description = "Comma-separated blocks (items, fulfillmentGroups, totals) or dotted keys (for example totals.taxTotal). Absent returns the whole draft. The draft's own fields are always returned.",
                                                 schema = @Schema(type = "string"))
                                         String include) {
        return draftOrderService.openDraft(customerId, IncludeSelection.parse(include))
                .orElseThrow(() -> new HttpStatusException(HttpStatus.NOT_FOUND, "Draft order not found."));
    }

    @Post(value = "/draft/items", consumes = MediaType.APPLICATION_JSON, produces = MediaType.APPLICATION_JSON)
    @Operation(operationId = "addItemToDraftOrder",
            summary = "Add a product to the customer's open draft order, or increase the matching line. With itemId, set that line's quantity.",
            security = @SecurityRequirement(name = Application.BASIC_AUTH), responses = {
            @ApiResponse(responseCode = "201", description = "New line created. Location names the line. Body only when include is sent.",
                    headers = {
                            @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                            @io.swagger.v3.oas.annotations.headers.Header(name = HttpHeaders.ETAG, schema = @Schema(type = "string")),
                            @io.swagger.v3.oas.annotations.headers.Header(name = HttpHeaders.LOCATION, schema = @Schema(type = "string")),
                            @io.swagger.v3.oas.annotations.headers.Header(name = DRAFT_ORDER_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT))},
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = "object"))),
            @ApiResponse(responseCode = "200", description = "Quantity added to an existing line. Body with the requested blocks; returned only when include is sent.",
                    headers = {
                            @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                            @io.swagger.v3.oas.annotations.headers.Header(name = HttpHeaders.ETAG, schema = @Schema(type = "string")),
                            @io.swagger.v3.oas.annotations.headers.Header(name = DRAFT_ORDER_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT))},
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = "object"))),
            @ApiResponse(responseCode = "204", description = "Quantity added to an existing line; no body because include was absent.",
                    headers = {
                            @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                            @io.swagger.v3.oas.annotations.headers.Header(name = HttpHeaders.ETAG, schema = @Schema(type = "string")),
                            @io.swagger.v3.oas.annotations.headers.Header(name = DRAFT_ORDER_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT))}),
            @ApiResponse(responseCode = "400", description = "X-Client-Id is invalid, X-Customer-Id is missing or invalid, the body fails validation (BAD_REQUEST), or include contains an unknown block or key (INVALID_INCLUDE).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Service credentials missing or invalid (AUTHENTICATION_REQUIRED, INVALID_CREDENTIALS).",
                    headers = {
                            @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                            @io.swagger.v3.oas.annotations.headers.Header(name = "WWW-Authenticate", description = "Basic challenge.", schema = @Schema(type = "string"))},
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "X-Client-Id is well formed but not registered (CLIENT_ID_NOT_ALLOWED).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "draftOrderId is not an open draft of customerId, or itemId is not a line in that draft (NOT_FOUND).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "422", description = "Quantity would exceed 99 on the line (QUANTITY_LIMIT_EXCEEDED), or the item cannot be shipped (FULFILLMENT_UNAVAILABLE).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR).",
                    headers = @io.swagger.v3.oas.annotations.headers.Header(name = RequestContext.REQUEST_ID_HEADER, schema = @Schema(type = "string", format = UUID_FORMAT)),
                    content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ErrorResponse.class)))
    })
    HttpResponse<?> addItemToDraftOrder(@Header(ClientIdFormat.HEADER)
                                        @Parameter(description = "Caller identifier registered for this environment. Identification only, not authentication.",
                                                schema = @Schema(type = "string", pattern = ClientIdFormat.PATTERN, minLength = 1, maxLength = ClientIdFormat.MAX_LENGTH))
                                        String clientId,
                                        @Header(CUSTOMER_ID_HEADER) @Nullable
                                        @Parameter(description = "Customer ID that owns the draft. Sent in the X-Customer-Id header.", required = true,
                                                schema = @Schema(type = "string", maxLength = DraftOrderService.MAX_CUSTOMER_ID_LENGTH))
                                        String customerId,
                                        @Body AddItemRequest request,
                                        @QueryValue @Nullable
                                        @Parameter(description = "Comma-separated blocks (items, fulfillmentGroups, totals) or dotted keys. Absent returns no body; present returns the draft with the requested blocks.",
                                                schema = @Schema(type = "string"))
                                        String include) {
        IncludeSelection selection = include == null || include.isBlank() ? null : IncludeSelection.parse(include);
        AddItemService.AddItemResult result = addItemService.add(customerId, request, selection);
        MutableHttpResponse<Object> response = result.created() ? HttpResponse.status(HttpStatus.CREATED)
                : result.draft() == null ? HttpResponse.noContent() : HttpResponse.ok();
        if (result.created()) {
            response.header(HttpHeaders.LOCATION, "/orders/draft/items/" + result.itemId());
        }
        response.header(HttpHeaders.ETAG, "\"" + result.etag() + "\"");
        response.header(DRAFT_ORDER_ID_HEADER, result.draftOrderId().toString());
        return result.draft() == null ? response : response.body(result.draft());
    }
}
