package example.hello.draft;

import example.hello.draft.DraftOrderRepository.Product;
import example.hello.draft.DraftOrderResponse.AllowableQuantity;
import example.hello.draft.DraftOrderResponse.Availability;
import example.hello.draft.DraftOrderResponse.Store;
import jakarta.inject.Singleton;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Mock catalog, pricing, inventory and store data for the add-item flow. Values are derived from the request so
 * repeated calls agree; no external service is called.
 */
@Singleton
final class MockCommerce {

    private static final Set<String> HAZMAT_ITEM_NUMBERS = Set.of("983314");

    Product product(String lineCode, String itemNumber) {
        int hash = Math.floorMod((lineCode + "|" + itemNumber).hashCode(), 20_000);
        BigDecimal unitPrice = BigDecimal.valueOf(1_000L + hash, 2);
        return new Product("Mock " + lineCode + " " + itemNumber, null, null,
                new AllowableQuantity(1, 99, 1), new Availability("AVAILABLE", false, "Available"), unitPrice);
    }

    boolean isHazmat(String itemNumber) {
        return HAZMAT_ITEM_NUMBERS.contains(itemNumber);
    }

    Store store(String storeId) {
        return new Store(storeId, "Store " + storeId, null, null, "Opens at 7:30 AM");
    }
}
