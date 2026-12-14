package example.hello.error;

import io.micronaut.serde.annotation.Serdeable;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Serdeable
@Schema(name = "ErrorResponse", requiredProperties = "error")
public record ErrorResponse(
        @ArraySchema(minItems = 1, schema = @Schema(implementation = Item.class))
        List<Item> error) {

    public static ErrorResponse of(String code, String summary, String detail, String correlationId) {
        return new ErrorResponse(List.of(new Item(code, summary, detail, correlationId)));
    }

    @Serdeable
    @Schema(name = "ErrorItem", requiredProperties = {"errorCode", "errorDesc", "errorMessage", "correlationId"})
    public record Item(
            @Schema(description = "Stable machine-readable error code.", minLength = 1, example = "CLIENT_ID_REQUIRED") String errorCode,
            @Schema(description = "Short summary.", minLength = 1, example = "Client ID is required.") String errorDesc,
            @Schema(description = "Safe explanation or corrective action.", minLength = 1, example = "Send the X-Client-Id request header.") String errorMessage,
            @Schema(description = "Request ID for log correlation; equals the X-Request-Id response header.", minLength = 1) String correlationId) {
    }
}
