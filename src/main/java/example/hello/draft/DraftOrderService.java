package example.hello.draft;

import example.hello.draft.DraftOrderRepository.OrderHeader;
import example.hello.draft.DraftOrderResponse.FulfillmentGroup;
import example.hello.draft.DraftOrderResponse.Item;
import example.hello.draft.DraftOrderResponse.Totals;
import example.hello.error.ApiError;
import example.hello.error.ApiException;
import io.micronaut.core.annotation.Nullable;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Builds the draft order from the database. Each field is produced only when the {@link IncludeSelection} asks for it,
 * so unrequested values are never returned.
 */
@Singleton
class DraftOrderService {

    static final int MAX_CUSTOMER_ID_LENGTH = 128;

    @Inject
    DraftOrderRepository repository;

    static String requireCustomerId(@Nullable String customerId) {
        if (customerId == null || customerId.isBlank() || customerId.length() > MAX_CUSTOMER_ID_LENGTH) {
            throw new ApiException(ApiError.BAD_REQUEST);
        }
        return customerId;
    }

    Optional<DraftOrderResponse> openDraft(String customerId, IncludeSelection selection) {
        return repository.findOpenDraftId(requireCustomerId(customerId)).flatMap(id -> draft(id, selection));
    }

    Optional<DraftOrderResponse> openDraft(String customerId, UUID draftOrderId, IncludeSelection selection) {
        return repository.findOpenDraftId(draftOrderId, requireCustomerId(customerId)).flatMap(id -> draft(id, selection));
    }

    Optional<DraftOrderResponse> draft(UUID draftOrderId, IncludeSelection selection) {
        return repository.findOrder(draftOrderId).map(order -> build(draftOrderId, order, selection));
    }

    private DraftOrderResponse build(UUID draftOrderId, OrderHeader order, IncludeSelection selection) {
        return new DraftOrderResponse(
                draftOrderId.toString(),
                order.registeredCustomer(),
                order.orderStatus(),
                order.locale(),
                order.currency(),
                order.selectedStoreId(),
                order.zipCode(),
                order.contact(),
                String.valueOf(repository.itemCount(draftOrderId)),
                selection.isRequested(DraftBlock.ITEMS) ? items(draftOrderId, new Pick(selection, DraftBlock.ITEMS)) : null,
                selection.isRequested(DraftBlock.FULFILLMENT_GROUPS)
                        ? fulfillmentGroups(draftOrderId, new Pick(selection, DraftBlock.FULFILLMENT_GROUPS)) : null,
                selection.isRequested(DraftBlock.TOTALS)
                        ? totals(order.totals(), new Pick(selection, DraftBlock.TOTALS)) : null);
    }

    private List<Item> items(UUID draftOrderId, Pick p) {
        return repository.findItems(draftOrderId).stream()
                .map(item -> new Item(
                        pick(p, "id", item::id),
                        pick(p, "itemType", item::itemType),
                        pick(p, "productId", item::productId),
                        pick(p, "lineCode", item::lineCode),
                        pick(p, "itemNumber", item::itemNumber),
                        pick(p, "name", item::name),
                        pick(p, "imageUrl", item::imageUrl),
                        pick(p, "productUrl", item::productUrl),
                        pick(p, "quantity", item::quantity),
                        pick(p, "allowableQuantity", item::allowableQuantity),
                        pick(p, "fulfillmentGroupId", item::fulfillmentGroupId),
                        pick(p, "availability", item::availability),
                        pick(p, "vehicleId", item::vehicleId),
                        pick(p, "pricing", item::pricing),
                        pick(p, "fees", item::fees)))
                .toList();
    }

    private List<FulfillmentGroup> fulfillmentGroups(UUID draftOrderId, Pick p) {
        return repository.findFulfillmentGroups(draftOrderId).stream()
                .map(group -> new FulfillmentGroup(
                        pick(p, "type", group::type),
                        pick(p, "store", group::store),
                        pick(p, "pickupReadyBy", group::pickupReadyBy),
                        pick(p, "pickupContact", group::pickupContact),
                        pick(p, "shippingAddress", group::shippingAddress),
                        pick(p, "shippingMethod", group::shippingMethod)))
                .toList();
    }

    private static Totals totals(Totals source, Pick p) {
        return new Totals(
                pick(p, "itemsSubtotal", source::itemsSubtotal),
                pick(p, "discountTotal", source::discountTotal),
                pick(p, "feeTotal", source::feeTotal),
                pick(p, "shippingTotal", source::shippingTotal),
                pick(p, "tipTotal", source::tipTotal),
                pick(p, "taxTotal", source::taxTotal),
                pick(p, "grandTotal", source::grandTotal));
    }

    private static <T> @Nullable T pick(Pick p, String key, Supplier<T> value) {
        return p.has(key) ? value.get() : null;
    }

    /** Base totals returned for a bare {@code totals} block; other keys require dotted selection. */
    private static final Set<String> BASE_TOTAL_KEYS = Set.of("itemsSubtotal", "discountTotal", "feeTotal", "tipTotal");

    /** Pairs a block with the selection so each field can be checked for inclusion. */
    private record Pick(IncludeSelection selection, DraftBlock block) {
        boolean has(String key) {
            if (selection.childKeys(block).contains(key)) {
                return true;
            }
            if (!selection.isWhole(block)) {
                return false;
            }
            return block != DraftBlock.TOTALS || BASE_TOTAL_KEYS.contains(key);
        }
    }
}
