package example.hello.draft;

import example.hello.draft.DraftOrderResponse.AllowableQuantity;
import example.hello.draft.DraftOrderResponse.Address;
import example.hello.draft.DraftOrderResponse.Availability;
import example.hello.draft.DraftOrderResponse.Contact;
import example.hello.draft.DraftOrderResponse.Fee;
import example.hello.draft.DraftOrderResponse.FulfillmentGroup;
import example.hello.draft.DraftOrderResponse.Item;
import example.hello.draft.DraftOrderResponse.PickupContact;
import example.hello.draft.DraftOrderResponse.Pricing;
import example.hello.draft.DraftOrderResponse.ShippingAddress;
import example.hello.draft.DraftOrderResponse.ShippingMethod;
import example.hello.draft.DraftOrderResponse.Store;
import example.hello.draft.DraftOrderResponse.Totals;
import example.hello.error.ApiError;
import example.hello.error.ApiException;
import io.micronaut.context.annotation.Requires;
import io.micronaut.core.type.Argument;
import io.micronaut.json.JsonMapper;
import io.micronaut.serde.annotation.Serdeable;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import javax.sql.DataSource;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Singleton
@Requires(property = "datasources.default.url")
class JdbcDraftOrderRepository implements DraftOrderRepository {

    private static final String ORDER_SQL = """
            SELECT registered_customer, order_status, locale, currency, preferred_store_id, estimated_zip_code,
                   contact_email, contact_phone, fees_totals, shipping_charge, tax_lines_json, grand_total
            FROM orders
            WHERE order_id = ?
            """;

    private static final String ITEMS_SQL = """
            SELECT li.item_id, li.item_type, li.product_id, li.line_code, li.part_number, li.quantity,
                   li.vehicle_id, li.fulfillment_group_id, li.product_json, o.fees_totals
            FROM line_items li
            JOIN orders o ON o.order_id = li.order_id
            WHERE li.order_id = ?
            ORDER BY li.created_at, li.item_id
            """;

    private static final String GROUPS_SQL = """
            SELECT group_type, pickup_store_id, pickup_info, shipping_json
            FROM line_fulfillment_groups
            WHERE order_id = ?
            ORDER BY group_type
            """;

    private static final String ITEM_COUNT_SQL = """
            SELECT COALESCE(SUM(quantity), 0)::INT8 AS total
            FROM line_items
            WHERE order_id = ?
            """;

    private static final int MAX_WRITE_ATTEMPTS = 3;
    private static final String SERIALIZATION_FAILURE = "40001";
    private static final String UNIQUE_VIOLATION = "23505";

    private static final String CREATE_DRAFT_SQL = """
            INSERT INTO orders (order_id, customer_id, registered_customer, order_status, currency, locale,
                                fees_totals, shipping_charge, tax_lines_json, grand_total, etag)
            VALUES (?, ?, false, 'DRAFT', 'USD', 'en-US', '{}'::JSONB, 0, '{"taxTotal":0.00}'::JSONB, 0, 0)
            """;

    private static final String FIND_OPEN_DRAFT_SQL = """
            SELECT order_id FROM orders WHERE customer_id = ? AND order_number IS NULL
            """;

    private static final String FIND_OWNED_DRAFT_SQL = """
            SELECT order_id FROM orders WHERE order_id = ? AND customer_id = ? AND order_number IS NULL
            """;

    private static final String LOCK_OPEN_DRAFT_SQL = """
            SELECT order_id FROM orders WHERE customer_id = ? AND order_number IS NULL FOR UPDATE
            """;

    private static final String LOCK_OWNED_DRAFT_SQL = """
            SELECT order_id FROM orders WHERE order_id = ? AND customer_id = ? AND order_number IS NULL FOR UPDATE
            """;

    private static final String SET_LINE_QUANTITY_SQL = """
            UPDATE line_items SET quantity = ?, updated_at = now() WHERE order_id = ? AND item_id = ?
            """;

    private static final String PICKUP_GROUP_SQL = """
            SELECT fulfillment_group_id FROM line_fulfillment_groups
            WHERE order_id = ? AND group_type = 'PICKUP' AND pickup_store_id = ?
            """;

    private static final String SHIPPING_GROUP_SQL = """
            SELECT fulfillment_group_id FROM line_fulfillment_groups
            WHERE order_id = ? AND group_type = 'SHIPPING' AND shipping_json->'shippingAddress'->>'zipCode' = ?
            """;

    private static final String GROUP_INSERT_SQL = """
            INSERT INTO line_fulfillment_groups (order_id, fulfillment_group_id, group_type, pickup_store_id,
                                                 pickup_info, shipping_json)
            VALUES (?, ?, ?, ?, CAST(? AS JSONB), CAST(? AS JSONB))
            """;

    private static final String FIND_LINE_SQL = """
            SELECT item_id, quantity FROM line_items
            WHERE order_id = ? AND line_code = ? AND part_number = ?
              AND fulfillment_group_id IS NOT DISTINCT FROM CAST(? AS UUID)
              AND vehicle_id IS NOT DISTINCT FROM CAST(? AS JSONB)
              AND attributes_json IS NOT DISTINCT FROM CAST(? AS JSONB)
            """;

    private static final String INSERT_LINE_SQL = """
            INSERT INTO line_items (order_id, item_id, fulfillment_group_id, item_type, part_number, line_code,
                                    quantity, vehicle_id, attributes_json, has_fee, product_json)
            VALUES (?, ?, ?, 'PRODUCT', ?, ?, ?, CAST(? AS JSONB), CAST(? AS JSONB), 'false'::JSONB, CAST(? AS JSONB))
            """;

    private static final String INCREASE_LINE_SQL = """
            UPDATE line_items SET quantity = quantity + ?, updated_at = now()
            WHERE order_id = ? AND item_id = ?
            """;

    private static final String BUMP_ETAG_SQL = """
            UPDATE orders SET etag = COALESCE(etag, 0) + 1, updated_at = now()
            WHERE order_id = ? RETURNING etag
            """;

    private static final String SUBTOTAL_SQL = """
            SELECT COALESCE(SUM(quantity * CAST(product_json->>'unitPrice' AS DECIMAL)), 0) AS subtotal
            FROM line_items WHERE order_id = ?
            """;

    private static final String FEES_SQL = "SELECT fees_totals FROM orders WHERE order_id = ?";

    private static final String SAVE_TOTALS_SQL = """
            UPDATE orders SET fees_totals = CAST(? AS JSONB), grand_total = ? WHERE order_id = ?
            """;

    private static final FeesTotals NO_FEES = new FeesTotals(Map.of(), null, null, null, null);
    private static final TaxLines NO_TAX = new TaxLines(null);
    private static final ItemFees NO_ITEM_FEES = new ItemFees(null, null);
    private static final ProductDetails NO_PRODUCT = new ProductDetails(null, null, null, null, null, null);
    private static final PickupInfo NO_PICKUP = new PickupInfo(null, null, null, null, null, null);
    private static final ShippingInfo NO_SHIPPING = new ShippingInfo(null, null);

    @Inject
    DataSource dataSource;

    @Inject
    JsonMapper jsonMapper;

    @Override
    public Optional<OrderHeader> findOrder(UUID orderId) {
        return query(ORDER_SQL, rs -> {
            FeesTotals fees = feesOf(rs.getString("fees_totals"));
            return new OrderHeader(
                    rs.getObject("registered_customer", Boolean.class),
                    rs.getString("order_status"),
                    rs.getString("locale"),
                    rs.getString("currency"),
                    rs.getString("preferred_store_id"),
                    rs.getString("estimated_zip_code"),
                    new Contact(rs.getString("contact_email"), rs.getString("contact_phone")),
                    new Totals(
                            fees.itemsSubtotal(),
                            fees.discountTotal(),
                            fees.feeTotal(),
                            rs.getBigDecimal("shipping_charge"),
                            fees.tipTotal(),
                            taxTotal(rs.getString("tax_lines_json")),
                            rs.getBigDecimal("grand_total")));
        }, orderId).stream().findFirst();
    }

    @Override
    public List<Item> findItems(UUID orderId) {
        return query(ITEMS_SQL, rs -> {
            String itemId = rs.getString("item_id");
            ProductDetails product = Objects.requireNonNullElse(
                    json(rs.getString("product_json"), Argument.of(ProductDetails.class)), NO_PRODUCT);
            ItemFees fees = Objects.requireNonNullElse(itemFees(rs.getString("fees_totals"), itemId), NO_ITEM_FEES);
            return new Item(
                    itemId,
                    rs.getString("item_type"),
                    rs.getString("product_id"),
                    rs.getString("line_code"),
                    rs.getString("part_number"),
                    product.name(),
                    product.imageUrl(),
                    product.productUrl(),
                    integer(rs, "quantity"),
                    product.allowableQuantity(),
                    rs.getString("fulfillment_group_id"),
                    product.availability(),
                    json(rs.getString("vehicle_id"), Argument.of(String.class)),
                    fees.pricing(),
                    fees.fees());
        }, orderId);
    }

    @Override
    public List<FulfillmentGroup> findFulfillmentGroups(UUID orderId) {
        return query(GROUPS_SQL, rs -> {
            String storeId = rs.getString("pickup_store_id");
            PickupInfo pickup = Objects.requireNonNullElse(
                    json(rs.getString("pickup_info"), Argument.of(PickupInfo.class)), NO_PICKUP);
            ShippingInfo shipping = Objects.requireNonNullElse(
                    json(rs.getString("shipping_json"), Argument.of(ShippingInfo.class)), NO_SHIPPING);
            return new FulfillmentGroup(
                    rs.getString("group_type"),
                    storeId == null ? null
                            : new Store(storeId, pickup.name(), pickup.address(), pickup.phone(), pickup.hoursMessage()),
                    pickup.pickupReadyBy(),
                    pickup.pickupContact(),
                    shipping.shippingAddress(),
                    shipping.shippingMethod());
        }, orderId);
    }

    @Override
    public int itemCount(UUID orderId) {
        return query(ITEM_COUNT_SQL, rs -> rs.getInt("total"), orderId).getFirst();
    }

    @Override
    public Optional<UUID> findOpenDraftId(String customerId) {
        return query(FIND_OPEN_DRAFT_SQL, rs -> UUID.fromString(rs.getString("order_id")), customerId).stream().findFirst();
    }

    @Override
    public Optional<UUID> findOpenDraftId(UUID draftOrderId, String customerId) {
        return query(FIND_OWNED_DRAFT_SQL, rs -> UUID.fromString(rs.getString("order_id")), draftOrderId, customerId)
                .stream().findFirst();
    }

    @Override
    public LineOutcome addLine(String customerId, UUID draftOrderId, NewLine line) {
        return writeWithRetry(connection -> applyLine(connection, customerId, draftOrderId, line));
    }

    @Override
    public LineOutcome setLineQuantity(String customerId, UUID draftOrderId, UUID itemId, int quantity) {
        return writeWithRetry(connection -> applyQuantity(connection, customerId, draftOrderId, itemId, quantity));
    }

    private LineOutcome writeWithRetry(WriteWork work) {
        for (int attempt = 1; ; attempt++) {
            try {
                return inTransaction(work);
            } catch (SQLException e) {
                if (!isRetryable(e) || attempt == MAX_WRITE_ATTEMPTS) {
                    throw new IllegalStateException("Draft order write failed", e);
                }
            }
        }
    }

    private LineOutcome inTransaction(WriteWork work) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                LineOutcome outcome = work.apply(connection);
                connection.commit();
                return outcome;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private static boolean isRetryable(SQLException e) {
        return SERIALIZATION_FAILURE.equals(e.getSQLState()) || UNIQUE_VIOLATION.equals(e.getSQLState());
    }

    private LineOutcome applyQuantity(Connection connection, String customerId, UUID requestedDraftId, UUID itemId,
                                      int quantity) throws SQLException {
        UUID draftOrderId = lockOwnedDraft(connection, customerId, requestedDraftId);
        if (update(connection, SET_LINE_QUANTITY_SQL, quantity, draftOrderId, itemId) == 0) {
            throw new ApiException(ApiError.NOT_FOUND);
        }
        long etag = rows(connection, BUMP_ETAG_SQL, rs -> rs.getLong("etag"), draftOrderId).getFirst();
        recalculateTotals(connection, draftOrderId);
        return new LineOutcome(false, draftOrderId, itemId, etag);
    }

    private LineOutcome applyLine(Connection connection, String customerId, UUID requestedDraftId, NewLine line)
            throws SQLException {
        UUID draftOrderId = draftFor(connection, customerId, requestedDraftId);
        UUID groupId = line.fulfillment() == null ? null : fulfillmentGroupId(connection, draftOrderId, line.fulfillment());
        String vehicle = jsonOrNull(line.vehicleId());
        String attributes = jsonOrNull(line.attributes());
        Optional<LineRef> current = rows(connection, FIND_LINE_SQL,
                rs -> new LineRef(UUID.fromString(rs.getString("item_id")), rs.getInt("quantity")),
                draftOrderId, line.lineCode(), line.itemNumber(), groupId, vehicle, attributes).stream().findFirst();
        UUID itemId;
        if (current.isPresent()) {
            itemId = current.get().itemId();
            if (current.get().quantity() + line.quantity() > line.maxQuantity()) {
                throw new ApiException(ApiError.QUANTITY_LIMIT_EXCEEDED);
            }
            update(connection, INCREASE_LINE_SQL, line.quantity(), draftOrderId, itemId);
        } else {
            itemId = UUID.randomUUID();
            update(connection, INSERT_LINE_SQL, draftOrderId, itemId, groupId, line.itemNumber(), line.lineCode(),
                    line.quantity(), vehicle, attributes, toJson(line.product()));
        }
        long etag = rows(connection, BUMP_ETAG_SQL, rs -> rs.getLong("etag"), draftOrderId).getFirst();
        recalculateTotals(connection, draftOrderId);
        return new LineOutcome(current.isEmpty(), draftOrderId, itemId, etag);
    }

    private UUID draftFor(Connection connection, String customerId, UUID requestedDraftId) throws SQLException {
        if (requestedDraftId != null) {
            return lockOwnedDraft(connection, customerId, requestedDraftId);
        }
        List<UUID> open = rows(connection, LOCK_OPEN_DRAFT_SQL, rs -> UUID.fromString(rs.getString("order_id")), customerId);
        if (!open.isEmpty()) {
            return open.getFirst();
        }
        UUID draftOrderId = UUID.randomUUID();
        update(connection, CREATE_DRAFT_SQL, draftOrderId, customerId);
        return draftOrderId;
    }

    private UUID lockOwnedDraft(Connection connection, String customerId, UUID draftOrderId) throws SQLException {
        return rows(connection, LOCK_OWNED_DRAFT_SQL, rs -> UUID.fromString(rs.getString("order_id")), draftOrderId, customerId)
                .stream().findFirst().orElseThrow(() -> new ApiException(ApiError.NOT_FOUND));
    }

    private UUID fulfillmentGroupId(Connection connection, UUID draftOrderId, Fulfillment fulfillment) throws SQLException {
        boolean pickup = "PICKUP".equals(fulfillment.type());
        String key = pickup ? fulfillment.store().storeId() : fulfillment.shippingAddress().zipCode();
        List<UUID> existing = rows(connection, pickup ? PICKUP_GROUP_SQL : SHIPPING_GROUP_SQL,
                rs -> UUID.fromString(rs.getString("fulfillment_group_id")), draftOrderId, key);
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }
        UUID groupId = UUID.randomUUID();
        update(connection, GROUP_INSERT_SQL, draftOrderId, groupId, fulfillment.type(),
                pickup ? key : null,
                pickup ? toJson(pickupInfo(fulfillment.store())) : null,
                pickup ? null : toJson(new ShippingInfo(fulfillment.shippingAddress(), fulfillment.shippingMethod())));
        return groupId;
    }

    private void recalculateTotals(Connection connection, UUID draftOrderId) throws SQLException {
        BigDecimal subtotal = rows(connection, SUBTOTAL_SQL, rs -> rs.getBigDecimal("subtotal"), draftOrderId).getFirst();
        FeesTotals current = feesOf(rows(connection, FEES_SQL, rs -> rs.getString("fees_totals"), draftOrderId).getFirst());
        BigDecimal grandTotal = subtotal.subtract(orZero(current.discountTotal()))
                .add(orZero(current.feeTotal()))
                .add(orZero(current.tipTotal()));
        FeesTotals updated = new FeesTotals(current.items(), subtotal, current.discountTotal(), current.feeTotal(),
                current.tipTotal());
        update(connection, SAVE_TOTALS_SQL, toJson(updated), grandTotal, draftOrderId);
    }

    private static PickupInfo pickupInfo(Store store) {
        return new PickupInfo(store.name(), store.address(), store.phone(), store.hoursMessage(), null, null);
    }

    private static BigDecimal orZero(BigDecimal value) {
        return Objects.requireNonNullElse(value, BigDecimal.ZERO);
    }

    private FeesTotals feesOf(String feesJson) {
        return Objects.requireNonNullElse(json(feesJson, Argument.of(FeesTotals.class)), NO_FEES);
    }

    private ItemFees itemFees(String feesJson, String itemId) {
        return Objects.requireNonNullElse(feesOf(feesJson).items(), Map.<String, ItemFees>of()).get(itemId);
    }

    private BigDecimal taxTotal(String taxLinesJson) {
        return Objects.requireNonNullElse(json(taxLinesJson, Argument.of(TaxLines.class)), NO_TAX).taxTotal();
    }

    private static Integer integer(ResultSet rs, String column) throws SQLException {
        Long value = rs.getObject(column, Long.class);
        return value == null ? null : Math.toIntExact(value);
    }

    private String toJson(Object value) {
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (IOException e) {
            throw new IllegalStateException("Could not write draft order JSON", e);
        }
    }

    private String jsonOrNull(Object value) {
        return value == null ? null : toJson(value);
    }

    private static int update(Connection connection, String sql, Object... parameters) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, parameters);
            return statement.executeUpdate();
        }
    }

    private static <T> List<T> rows(Connection connection, String sql, RowMapper<T> mapper, Object... parameters)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, parameters);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<T> results = new ArrayList<>();
                while (resultSet.next()) {
                    results.add(mapper.map(resultSet));
                }
                return results;
            }
        }
    }

    private static void bind(PreparedStatement statement, Object... parameters) throws SQLException {
        for (int i = 0; i < parameters.length; i++) {
            statement.setObject(i + 1, parameters[i]);
        }
    }

    private <T> T json(String text, Argument<T> type) {
        if (text == null) {
            return null;
        }
        try {
            return jsonMapper.readValue(text, type);
        } catch (IOException e) {
            throw new IllegalStateException("Invalid draft order JSON: " + text, e);
        }
    }

    private <T> List<T> query(String sql, RowMapper<T> mapper, Object... parameters) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }
            try (ResultSet rows = statement.executeQuery()) {
                List<T> results = new ArrayList<>();
                while (rows.next()) {
                    results.add(mapper.map(rows));
                }
                return results;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Draft order query failed", e);
        }
    }

    @Serdeable
    record FeesTotals(Map<String, ItemFees> items, BigDecimal itemsSubtotal, BigDecimal discountTotal,
                      BigDecimal feeTotal, BigDecimal tipTotal) {
    }

    @Serdeable
    record ItemFees(Pricing pricing, List<Fee> fees) {
    }

    @Serdeable
    record ProductDetails(String name, String imageUrl, String productUrl, AllowableQuantity allowableQuantity,
                          Availability availability, BigDecimal unitPrice) {
    }

    @Serdeable
    record PickupInfo(String name, Address address, String phone, String hoursMessage, String pickupReadyBy,
                      PickupContact pickupContact) {
    }

    @Serdeable
    record ShippingInfo(ShippingAddress shippingAddress, ShippingMethod shippingMethod) {
    }

    @Serdeable
    record TaxLines(BigDecimal taxTotal) {
    }

    private record LineRef(UUID itemId, int quantity) {
    }

    @FunctionalInterface
    private interface WriteWork {
        LineOutcome apply(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    private interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }
}
