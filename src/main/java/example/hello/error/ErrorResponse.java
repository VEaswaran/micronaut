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

    public static ErrorResponse of(String code, String message, String description) {
        return new ErrorResponse(List.of(new Item(code, message, description)));
    }

    @Serdeable
    @Schema(name = "ErrorItem", requiredProperties = {"code", "message", "description"})
    public record Item(
            @Schema(description = "Stable machine-readable error code.", minLength = 1, example = "CLIENT_ID_REQUIRED") String code,
            @Schema(description = "Short summary.", minLength = 1, example = "Client ID is required.") String message,
            @Schema(description = "Safe explanation or corrective action.", minLength = 1, example = "Send the X-Client-Id request header.") String description) {
    }
}
