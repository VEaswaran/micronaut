package example.hello;

import example.hello.support.FakeSecretSource;
import io.micronaut.context.annotation.Property;
import io.micronaut.json.JsonMapper;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.sql.DataSource;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MicronautTest(environments = "cockroach")
@EnabledIfEnvironmentVariable(named = "COCKROACH_JDBC_URL", matches = "jdbc:postgresql://.+")
@Property(name = "hello.client-id.secret-version", value = "projects/test-project/secrets/hello-client-id/versions/1")
@Property(name = "hello.basic-auth.username-secret-version", value = "projects/test-project/secrets/hello-basic-username/versions/1")
@Property(name = "hello.basic-auth.password-secret-version", value = "projects/test-project/secrets/hello-basic-password/versions/1")
class AddDraftItemApiTest {

    private static final String VALID_AUTH = "Basic " + Base64.getEncoder().encodeToString(
            (FakeSecretSource.USERNAME + ":" + FakeSecretSource.PASSWORD).getBytes(StandardCharsets.UTF_8));

    private static final String CUSTOMER_ID = "CUST-1001";
    private static final String OTHER_CUSTOMER_ID = "CUST-2002";

    private final HttpClient http = HttpClient.newHttpClient();

    @Inject
    DataSource dataSource;

    @Inject
    EmbeddedServer server;

    @Inject
    JsonMapper json;

    @BeforeEach
    void clearCustomerOrders() throws SQLException {
        for (String customer : List.of(CUSTOMER_ID, OTHER_CUSTOMER_ID)) {
            execute("DELETE FROM line_items WHERE order_id IN (SELECT order_id FROM orders WHERE customer_id = ?)", customer);
            execute("DELETE FROM line_fulfillment_groups WHERE order_id IN (SELECT order_id FROM orders WHERE customer_id = ?)", customer);
            execute("DELETE FROM orders WHERE customer_id = ?", customer);
        }
    }

    @Test
    void newLineReturns201WithLocationEtagAndNoBody() throws Exception {
        HttpResponse<String> response = post(line("100", 2), null);

        assertEquals(201, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Location").orElseThrow().startsWith("/orders/draft/items/"));
        assertEquals("\"1\"", response.headers().firstValue("ETag").orElseThrow());
        assertTrue(response.body().isEmpty());
    }

    @Test
    void addingTheSameLineIncreasesQuantityWith204AndNewEtag() throws Exception {
        post(line("100", 2), null);
        HttpResponse<String> response = post(line("100", 3), null);

        assertEquals(204, response.statusCode(), response.body());
        assertEquals("\"2\"", response.headers().firstValue("ETag").orElseThrow());
        assertTrue(response.body().isEmpty());
        assertEquals(5, quantityOfFirstItem());
    }

    @Test
    void newLineWithIncludeReturns201WithRequestedBlocks() throws Exception {
        HttpResponse<String> response = post(line("100", 2), "items,totals");

        assertEquals(201, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Location").isPresent());
        assertEquals("\"1\"", response.headers().firstValue("ETag").orElseThrow());
        Map<?, ?> body = json.readValue(response.body(), Map.class);
        assertEquals(2, quantityOf((Map<?, ?>) ((List<?>) body.get("items")).getFirst()));
        assertTrue(body.containsKey("totals"));
    }

    @Test
    void existingLineWithIncludeReturns200WithRequestedBlocks() throws Exception {
        post(line("100", 2), null);
        HttpResponse<String> response = post(line("100", 1), "items");

        assertEquals(200, response.statusCode(), response.body());
        assertEquals("\"2\"", response.headers().firstValue("ETag").orElseThrow());
        Map<?, ?> body = json.readValue(response.body(), Map.class);
        assertEquals(3, quantityOf((Map<?, ?>) ((List<?>) body.get("items")).getFirst()));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 100})
    void quantityOutsideOneToNinetyNineReturns400(int quantity) throws Exception {
        HttpResponse<String> response = post(line("100", quantity), null);

        assertError(response, 400, "BAD_REQUEST");
    }

    @Test
    void lineCodeIsRequiredAndWithinStorageLimit() throws Exception {
        assertError(post(json.writeValueAsString(Map.of("lineCode", "", "itemNumber", "100", "quantity", 1)), null),
                400, "BAD_REQUEST");
        assertError(post(json.writeValueAsString(Map.of("lineCode", "ABCDEFGHI", "itemNumber", "100", "quantity", 1)), null),
                400, "BAD_REQUEST");
    }

    @Test
    void combinedQuantityOver99Returns422AndLeavesLineUnchanged() throws Exception {
        post(line("100", 60), null);
        assertError(post(line("100", 60), null), 422, "QUANTITY_LIMIT_EXCEEDED");

        HttpResponse<String> response = post(line("100", 39), null);

        assertEquals(204, response.statusCode(), response.body());
        assertEquals("\"2\"", response.headers().firstValue("ETag").orElseThrow());
        assertEquals(99, quantityOfFirstItem());
    }

    @Test
    void hazmatItemForShippingReturns422() throws Exception {
        HttpResponse<String> response = post(line("983314", 1, shipping("60601")), null);

        assertError(response, 422, "FULFILLMENT_UNAVAILABLE");
    }

    @Test
    void hazmatItemForPickupIsAllowed() throws Exception {
        HttpResponse<String> response = post(line("983314", 1, pickup("1234")), null);

        assertEquals(201, response.statusCode(), response.body());
    }

    @Test
    void pickupWithoutStoreIdReturns400() throws Exception {
        assertError(post(line("100", 1, Map.of("fulfillment", Map.of("type", "PICKUP"))), null), 400, "BAD_REQUEST");
    }

    @Test
    void shippingWithInvalidZipReturns400() throws Exception {
        assertError(post(line("100", 1, shipping("6060")), null), 400, "BAD_REQUEST");
    }

    @Test
    void unknownFulfillmentTypeReturns400() throws Exception {
        assertError(post(line("100", 1, Map.of("fulfillment", Map.of("type", "TAX"))), null), 400, "BAD_REQUEST");
    }

    @Test
    void pickupAndShippingForSameProductCreateSeparateLines() throws Exception {
        assertEquals(201, post(line("100", 1, pickup("1234")), null).statusCode());
        assertEquals(201, post(line("100", 1, shipping("60601")), null).statusCode());

        assertEquals(2, ((List<?>) draft("items").get("items")).size());
    }

    @Test
    void sameProductWithSameFulfillmentIncreasesExistingLine() throws Exception {
        assertEquals(201, post(line("100", 1, pickup("1234")), null).statusCode());
        assertEquals(204, post(line("100", 1, pickup("1234")), null).statusCode());

        assertEquals(2, quantityOfFirstItem());
    }

    @Test
    void differentVehicleCreatesSeparateLine() throws Exception {
        assertEquals(201, post(line("100", 1, Map.of("vehicleId", "VIN-A")), null).statusCode());
        assertEquals(201, post(line("100", 1, Map.of("vehicleId", "VIN-B")), null).statusCode());
        assertEquals(204, post(line("100", 1, Map.of("vehicleId", "VIN-A")), null).statusCode());

        assertEquals(2, ((List<?>) draft("items").get("items")).size());
    }

    @Test
    void differentAttributesCreateSeparateLine() throws Exception {
        assertEquals(201, post(line("100", 1, Map.of("attributes", Map.of("color", "red"))), null).statusCode());
        assertEquals(201, post(line("100", 1, Map.of("attributes", Map.of("color", "blue"))), null).statusCode());

        assertEquals(2, ((List<?>) draft("items").get("items")).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"tax", "shipping", "payment"})
    void unsupportedIncludeBlocksReturn400(String block) throws Exception {
        HttpResponse<String> response = post(line("100", 1), block);

        assertError(response, 400, "INVALID_INCLUDE");
    }

    @Test
    void missingCustomerIdReturns400() throws Exception {
        assertError(post(line("100", 1), null, null), 400, "BAD_REQUEST");
    }

    @Test
    void differentCustomersGetSeparateDrafts() throws Exception {
        assertEquals(201, post(line("100", 1), null).statusCode());
        assertEquals(201, post(line("100", 1), null, OTHER_CUSTOMER_ID).statusCode());

        assertNotEquals(draftIdOf(CUSTOMER_ID), draftIdOf(OTHER_CUSTOMER_ID));
    }

    @Test
    void placedOrderIsNotReusedAsDraft() throws Exception {
        assertEquals(201, post(line("100", 1), null).statusCode());
        UUID placedOrder = draftId();
        execute("UPDATE orders SET order_number = 'ORD-1001' WHERE order_id = ?", placedOrder);

        HttpResponse<String> response = post(line("100", 1), null);

        assertEquals(201, response.statusCode(), response.body());
        assertNotEquals(placedOrder, draftId());
    }

    @Test
    void responseNamesTheDraftInHeader() throws Exception {
        HttpResponse<String> created = post(line("100", 2), null);
        assertEquals(draftId().toString(), created.headers().firstValue("X-Draft-Order-Id").orElseThrow());

        HttpResponse<String> increased = post(line("100", 1), null);
        assertEquals(draftId().toString(), increased.headers().firstValue("X-Draft-Order-Id").orElseThrow());
    }

    @Test
    void draftOrderIdAddsToThatDraft() throws Exception {
        post(line("100", 2), null);
        UUID draftOrderId = draftId();

        HttpResponse<String> response = post(line("100", 1, Map.of("draftOrderId", draftOrderId.toString())), null);

        assertEquals(204, response.statusCode(), response.body());
        assertEquals(3, quantityOfFirstItem());
    }

    @Test
    void draftOrderIdOfAnotherCustomerReturns404() throws Exception {
        post(line("100", 2), null);
        String body = json.writeValueAsString(Map.of("draftOrderId", draftId().toString(),
                "lineCode", "AB", "itemNumber", "100", "quantity", 1));

        assertError(post(body, null, OTHER_CUSTOMER_ID), 404, "NOT_FOUND");
    }

    @Test
    void draftOrderIdThatIsNotOpenReturns404() throws Exception {
        post(line("100", 2), null);
        UUID placed = draftId();
        execute("UPDATE orders SET order_number = 'ORD-1002' WHERE order_id = ?", placed);

        assertError(post(line("100", 1, Map.of("draftOrderId", placed.toString())), null), 404, "NOT_FOUND");
    }

    @Test
    void setLineQuantityUpdatesTheNamedLine() throws Exception {
        String location = post(line("100", 2), null).headers().firstValue("Location").orElseThrow();
        String itemId = location.substring(location.lastIndexOf('/') + 1);

        HttpResponse<String> response = post(json.writeValueAsString(Map.of(
                "draftOrderId", draftId().toString(), "itemId", itemId, "quantity", 5)), null);

        assertEquals(204, response.statusCode(), response.body());
        assertEquals("\"2\"", response.headers().firstValue("ETag").orElseThrow());
        assertEquals(5, quantityOfFirstItem());
    }

    @Test
    void setLineQuantityForUnknownItemReturns404() throws Exception {
        post(line("100", 2), null);

        assertError(post(json.writeValueAsString(Map.of("draftOrderId", draftId().toString(),
                "itemId", UUID.randomUUID().toString(), "quantity", 5)), null), 404, "NOT_FOUND");
    }

    @Test
    void setLineQuantityOver99Returns400AndLeavesLineUnchanged() throws Exception {
        String location = post(line("100", 2), null).headers().firstValue("Location").orElseThrow();
        String itemId = location.substring(location.lastIndexOf('/') + 1);

        assertError(post(json.writeValueAsString(Map.of("draftOrderId", draftId().toString(),
                "itemId", itemId, "quantity", 100)), null), 400, "BAD_REQUEST");

        assertEquals(2, quantityOfFirstItem());
    }

    @Test
    void itemIdWithoutDraftOrderIdReturns400() throws Exception {
        assertError(post(json.writeValueAsString(Map.of("itemId", UUID.randomUUID().toString(), "quantity", 5)), null), 400, "BAD_REQUEST");
    }

    @Test
    void openDraftIsFoundByCustomerId() throws Exception {
        post(line("100", 2), null);

        HttpResponse<String> response = get("/orders/draft?include=items", CUSTOMER_ID);

        assertEquals(200, response.statusCode(), response.body());
        assertEquals(draftId().toString(), json.readValue(response.body(), Map.class).get("id"));
    }

    @Test
    void customerWithoutOpenDraftReturns404() throws Exception {
        assertError(get("/orders/draft", OTHER_CUSTOMER_ID), 404, "NOT_FOUND");
    }

    @Test
    void openDraftLookupRequiresCustomerId() throws Exception {
        assertError(get("/orders/draft"), 400, "BAD_REQUEST");
    }

    private void assertError(HttpResponse<String> response, int status, String code) throws IOException {
        assertEquals(status, response.statusCode(), response.body());
        Map<?, ?> error = (Map<?, ?>) ((List<?>) json.readValue(response.body(), Map.class).get("error")).getFirst();
        assertEquals(code, error.get("errorCode"));
        assertFalse(((String) error.get("correlationId")).isBlank());
    }

    private int quantityOfFirstItem() throws Exception {
        return quantityOf((Map<?, ?>) ((List<?>) draft("items").get("items")).getFirst());
    }

    private static int quantityOf(Map<?, ?> item) {
        return ((Number) item.get("quantity")).intValue();
    }

    private Map<?, ?> draft(String include) throws Exception {
        HttpResponse<String> response = get("/orders/draft/" + draftId() + "?include=" + include, CUSTOMER_ID);
        assertEquals(200, response.statusCode(), response.body());
        return json.readValue(response.body(), Map.class);
    }

    private UUID draftId() throws SQLException {
        return draftIdOf(CUSTOMER_ID);
    }

    private UUID draftIdOf(String customerId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT order_id FROM orders WHERE customer_id = ? AND order_number IS NULL")) {
            statement.setString(1, customerId);
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next(), "no open draft for " + customerId);
                UUID draftOrderId = UUID.fromString(rows.getString("order_id"));
                assertFalse(rows.next(), "more than one open draft for " + customerId);
                return draftOrderId;
            }
        }
    }

    private void execute(String sql, Object... parameters) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }
            statement.executeUpdate();
        }
    }

    private String line(String itemNumber, int quantity) throws IOException {
        return line(itemNumber, quantity, Map.of());
    }

    private String line(String itemNumber, int quantity, Map<String, Object> extra) throws IOException {
        Map<String, Object> body = new HashMap<>(Map.of("lineCode", "AB", "itemNumber", itemNumber, "quantity", quantity));
        body.putAll(extra);
        return json.writeValueAsString(body);
    }

    private static Map<String, Object> pickup(String storeId) {
        return Map.of("fulfillment", Map.of("type", "PICKUP", "storeId", storeId));
    }

    private static Map<String, Object> shipping(String zipCode) {
        return Map.of("fulfillment", Map.of("type", "SHIPPING", "zipCode", zipCode));
    }

    private HttpResponse<String> post(String body, String include) throws IOException, InterruptedException {
        return post(body, include, CUSTOMER_ID);
    }

    private HttpResponse<String> post(String body, String include, String customerId) throws IOException, InterruptedException {
        String path = "/orders/draft/items" + (include == null ? "" : "?include=" + include);
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Authorization", VALID_AUTH)
                .header("X-Client-Id", FakeSecretSource.CLIENT_ID)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (customerId != null) {
            request.header("X-Customer-Id", customerId);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return get(path, null);
    }

    private HttpResponse<String> get(String path, String customerId) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Authorization", VALID_AUTH)
                .header("X-Client-Id", FakeSecretSource.CLIENT_ID);
        if (customerId != null) {
            request.header("X-Customer-Id", customerId);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return server.getURI().resolve(path);
    }
}
