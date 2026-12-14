package example.hello.draft;

import example.hello.draft.DraftOrderRepository.Fulfillment;
import example.hello.draft.DraftOrderRepository.LineOutcome;
import example.hello.draft.DraftOrderRepository.NewLine;
import example.hello.draft.DraftOrderResponse.ShippingAddress;
import example.hello.error.ApiError;
import example.hello.error.ApiException;
import io.micronaut.core.annotation.Nullable;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Singleton
class AddItemService {

    private static final int MAX_QUANTITY = 99;
    private static final int MAX_LINE_CODE_LENGTH = 8;
    private static final int MAX_PART_NUMBER_LENGTH = 32;
    private static final int MAX_STORE_ID_LENGTH = 16;
    private static final Pattern ZIP_CODE = Pattern.compile("\\d{5}");
    private static final String PICKUP = "PICKUP";
    private static final String SHIPPING = "SHIPPING";

    @Inject
    DraftOrderRepository repository;

    @Inject
    DraftOrderService draftOrderService;

    @Inject
    MockCommerce mockCommerce;

    AddItemResult add(String customerId, AddItemRequest request, @Nullable IncludeSelection selection) {
        DraftOrderService.requireCustomerId(customerId);
        UUID draftOrderId = parseUuid(request.draftOrderId());
        UUID itemId = parseUuid(request.itemId());
        LineOutcome outcome = itemId == null
                ? repository.addLine(customerId, draftOrderId, newLine(request))
                : repository.setLineQuantity(customerId, requireDraft(draftOrderId), itemId,
                requireQuantity(request.quantity()));
        DraftOrderResponse draft = selection == null ? null : draftOrderService.draft(outcome.draftOrderId(), selection)
                .orElseThrow(() -> new IllegalStateException("Draft order missing after write"));
        return new AddItemResult(outcome.created(), outcome.itemId(), outcome.etag(), outcome.draftOrderId(), draft);
    }

    private NewLine newLine(AddItemRequest request) {
        if (!isText(request.lineCode(), MAX_LINE_CODE_LENGTH) || !isText(request.itemNumber(), MAX_PART_NUMBER_LENGTH)) {
            throw invalid();
        }
        String vehicleId = request.vehicleId() == null || request.vehicleId().isBlank() ? null : request.vehicleId();
        Map<String, String> attributes = request.attributes() == null || request.attributes().isEmpty()
                ? null : request.attributes();
        return new NewLine(request.lineCode(), request.itemNumber(), requireQuantity(request.quantity()), MAX_QUANTITY,
                fulfillment(request.fulfillment(), request.itemNumber()), vehicleId, attributes,
                mockCommerce.product(request.lineCode(), request.itemNumber()));
    }

    private static UUID requireDraft(UUID draftOrderId) {
        if (draftOrderId == null) {
            throw invalid();
        }
        return draftOrderId;
    }

    private static int requireQuantity(Integer quantity) {
        if (quantity == null || quantity < 1 || quantity > MAX_QUANTITY) {
            throw invalid();
        }
        return quantity;
    }

    private static UUID parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
    }

    private Fulfillment fulfillment(AddItemRequest.FulfillmentRequest request, String itemNumber) {
        if (request == null) {
            return null;
        }
        if (PICKUP.equals(request.type()) && isText(request.storeId(), MAX_STORE_ID_LENGTH)) {
            return new Fulfillment(PICKUP, mockCommerce.store(request.storeId()), null, null);
        }
        if (SHIPPING.equals(request.type()) && request.zipCode() != null && ZIP_CODE.matcher(request.zipCode()).matches()) {
            if (mockCommerce.isHazmat(itemNumber)) {
                throw new ApiException(ApiError.FULFILLMENT_UNAVAILABLE);
            }
            return new Fulfillment(SHIPPING, null,
                    new ShippingAddress(null, null, null, null, null, request.zipCode(), null), null);
        }
        throw invalid();
    }

    private static boolean isText(String value, int maxLength) {
        return value != null && !value.isBlank() && value.length() <= maxLength;
    }

    private static ApiException invalid() {
        return new ApiException(ApiError.BAD_REQUEST);
    }

    record AddItemResult(boolean created, UUID itemId, long etag, UUID draftOrderId, @Nullable DraftOrderResponse draft) {
    }
}
