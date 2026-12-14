package example.hello.draft;

import example.hello.draft.DraftOrderResponse.AllowableQuantity;
import example.hello.draft.DraftOrderResponse.Availability;
import example.hello.draft.DraftOrderResponse.Contact;
import example.hello.draft.DraftOrderResponse.FulfillmentGroup;
import example.hello.draft.DraftOrderResponse.Item;
import example.hello.draft.DraftOrderResponse.ShippingAddress;
import example.hello.draft.DraftOrderResponse.ShippingMethod;
import example.hello.draft.DraftOrderResponse.Store;
import example.hello.draft.DraftOrderResponse.Totals;
import io.micronaut.serde.annotation.Serdeable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

interface DraftOrderRepository {

    Optional<OrderHeader> findOrder(UUID orderId);

    List<Item> findItems(UUID orderId);

    List<FulfillmentGroup> findFulfillmentGroups(UUID orderId);

    int itemCount(UUID orderId);

    Optional<UUID> findOpenDraftId(String customerId);

    Optional<UUID> findOpenDraftId(UUID draftOrderId, String customerId);

    LineOutcome addLine(String customerId, UUID draftOrderId, NewLine line);

    LineOutcome setLineQuantity(String customerId, UUID draftOrderId, UUID itemId, int quantity);

    record OrderHeader(Boolean registeredCustomer, String orderStatus, String locale, String currency,
                       String selectedStoreId, String zipCode, Contact contact, Totals totals) {
    }

    record NewLine(String lineCode, String itemNumber, int quantity, int maxQuantity, Fulfillment fulfillment,
                   String vehicleId, Map<String, String> attributes, Product product) {
    }

    record Fulfillment(String type, Store store, ShippingAddress shippingAddress, ShippingMethod shippingMethod) {
    }

    @Serdeable
    record Product(String name, String imageUrl, String productUrl, AllowableQuantity allowableQuantity,
                   Availability availability, BigDecimal unitPrice) {
    }

    record LineOutcome(boolean created, UUID draftOrderId, UUID itemId, long etag) {
    }
}
