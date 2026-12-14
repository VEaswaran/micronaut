package example.hello.draft;

import io.micronaut.serde.annotation.Serdeable;

import java.util.Map;

/**
 * Body of {@code POST /orders/draft/items}. Field limits are enforced by {@code AddItemService}.
 */
@Serdeable
public record AddItemRequest(String draftOrderId, String itemId, String lineCode, String itemNumber, Integer quantity,
                             FulfillmentRequest fulfillment, String vehicleId, Map<String, String> attributes) {

    @Serdeable
    public record FulfillmentRequest(String type, String storeId, String zipCode) {
    }
}
