package example.hello.draft;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/**
 * Registry of the blocks a caller may request with {@code include}. Only these names and child keys are accepted;
 * anything else is rejected before any data is loaded.
 */
enum DraftBlock {
    ITEMS("items", Set.of("id", "itemType", "productId", "lineCode", "itemNumber", "name", "imageUrl", "productUrl",
            "quantity", "allowableQuantity", "fulfillmentGroupId", "availability", "vehicleId", "pricing", "fees")),
    FULFILLMENT_GROUPS("fulfillmentGroups", Set.of("type", "store", "pickupReadyBy", "pickupContact",
            "shippingAddress", "shippingMethod")),
    TOTALS("totals", Set.of("itemsSubtotal", "discountTotal", "feeTotal", "shippingTotal", "tipTotal", "taxTotal",
            "grandTotal"));

    private final String wireName;
    private final Set<String> childKeys;

    DraftBlock(String wireName, Set<String> childKeys) {
        this.wireName = wireName;
        this.childKeys = childKeys;
    }

    String wireName() {
        return wireName;
    }

    Set<String> childKeys() {
        return childKeys;
    }

    static Optional<DraftBlock> fromWireName(String name) {
        return Arrays.stream(values()).filter(block -> block.wireName.equals(name)).findFirst();
    }
}
