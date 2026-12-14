package example.hello.draft;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.serde.annotation.Serdeable;

import java.math.BigDecimal;
import java.util.List;

/**
 * Response body for {@code GET /orders/draft/{draftOrderId}}. Components are null when not requested via {@code include}; the
 * {@link JsonInclude} annotations omit them from the JSON instead of emitting {@code null}.
 */
@Serdeable
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DraftOrderResponse(
        String id,
        Boolean registeredCustomer,
        String orderStatus,
        String locale,
        String currency,
        String selectedStoreId,
        String zipCode,
        Contact contact,
        String itemCount,
        @Nullable List<Item> items,
        @Nullable List<FulfillmentGroup> fulfillmentGroups,
        @Nullable Totals totals) {

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Contact(String email, String phone) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(
            String id,
            String itemType,
            String productId,
            String lineCode,
            String itemNumber,
            String name,
            String imageUrl,
            String productUrl,
            Integer quantity,
            AllowableQuantity allowableQuantity,
            String fulfillmentGroupId,
            Availability availability,
            String vehicleId,
            Pricing pricing,
            List<Fee> fees) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AllowableQuantity(Integer min, Integer max, Integer incrementBy) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Availability(String status, Boolean isEstimate, String message) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Pricing(
            String priceType,
            BigDecimal listPrice,
            BigDecimal unitPrice,
            BigDecimal lineSubtotal,
            List<Adjustment> adjustments,
            BigDecimal lineTotal,
            BigDecimal feeTotal) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Adjustment(String source, String type, String id, String description, BigDecimal amount) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Fee(
            String id,
            String type,
            String code,
            String description,
            Integer quantity,
            String unitOfMeasure,
            BigDecimal unitAmount,
            BigDecimal amount,
            Boolean taxable,
            BigDecimal tax,
            Boolean refundable,
            String refundCondition) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FulfillmentGroup(
            String type,
            Store store,
            String pickupReadyBy,
            PickupContact pickupContact,
            ShippingAddress shippingAddress,
            ShippingMethod shippingMethod) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Store(String storeId, String name, Address address, String phone, String hoursMessage) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Address(String line1, String city, String region, String zipCode) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PickupContact(
            String firstName,
            String lastName,
            String email,
            String phone,
            Boolean isAlternate) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ShippingAddress(
            String firstName,
            String lastName,
            String line1,
            String city,
            String region,
            String zipCode,
            AddressValidation validation) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AddressValidation(String status) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ShippingMethod(String code) {
    }

    @Serdeable
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Totals(
            BigDecimal itemsSubtotal,
            BigDecimal discountTotal,
            BigDecimal feeTotal,
            BigDecimal shippingTotal,
            BigDecimal tipTotal,
            BigDecimal taxTotal,
            BigDecimal grandTotal) {
    }
}
