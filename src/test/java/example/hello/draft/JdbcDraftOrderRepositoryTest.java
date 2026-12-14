package example.hello.draft;

import example.hello.draft.DraftOrderRepository.OrderHeader;
import example.hello.support.FakeSecretSource;
import io.micronaut.context.ApplicationContext;
import io.micronaut.context.env.Environment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opt-in check of the seeded draft order against a running local CockroachDB. Skipped unless COCKROACH_JDBC_URL is set,
 * e.g. {@code jdbc:postgresql://127.0.0.1:26257/order?sslmode=disable}.
 */
@EnabledIfEnvironmentVariable(named = "COCKROACH_JDBC_URL", matches = "jdbc:postgresql://.+")
class JdbcDraftOrderRepositoryTest {

    private static final UUID DRAFT_ORDER_ID = UUID.fromString("7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77");

    @Test
    void readsSeededDraftOrderFromCockroach() throws Exception {
        try (ApplicationContext context = ApplicationContext.run(FakeSecretSource.references(), "cockroach", Environment.TEST)) {
            DraftOrderTestData.load(context.getBean(DataSource.class));
            DraftOrderRepository repository = context.getBean(DraftOrderRepository.class);

            OrderHeader order = repository.findOrder(DRAFT_ORDER_ID).orElseThrow();
            assertEquals("DRAFT", order.orderStatus());
            assertEquals(new BigDecimal("310.75"), order.totals().grandTotal());
            assertEquals(53, repository.itemCount(DRAFT_ORDER_ID));

            var items = repository.findItems(DRAFT_ORDER_ID);
            assertEquals(52, items.size());
            assertEquals("5f1d9a20-3c4b-4e8f-9d21-7a6b5c4d3e2f", items.getFirst().id());
            assertEquals("3682-29397-476", items.getFirst().vehicleId());
            assertEquals(2, items.getFirst().pricing().adjustments().size());
            assertEquals(2, items.getFirst().fees().size());
            assertNull(items.getLast().fees());

            var groups = repository.findFulfillmentGroups(DRAFT_ORDER_ID);
            assertEquals(4, groups.size());
            assertTrue(groups.stream().anyMatch(group -> "PICKUP".equals(group.type()) && group.store() != null));
            assertTrue(groups.stream().anyMatch(group -> "SHIPPING".equals(group.type()) && group.shippingMethod() != null));
        }
    }
}
