package example.hello;

import example.hello.draft.DraftOrderTestData;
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
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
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
class DraftOrderApiTest {

    private static final String VALID_AUTH = "Basic " + Base64.getEncoder().encodeToString(
            (FakeSecretSource.USERNAME + ":" + FakeSecretSource.PASSWORD).getBytes(StandardCharsets.UTF_8));

    private static final String SEED_CUSTOMER_ID = "CUST-SEED";

    private final HttpClient http = HttpClient.newHttpClient();

    @Inject
    DataSource dataSource;

    @Inject
    EmbeddedServer server;

    @Inject
    JsonMapper json;

    @BeforeEach
    void seedDraftOrder() throws Exception {
        DraftOrderTestData.load(dataSource);
    }

    @Test
    void wholeDraftWhenIncludeAbsent() throws Exception {
        Map<?, ?> body = ok("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77");

        assertEquals("7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77", body.get("id"));
        assertEquals("DRAFT", body.get("orderStatus"));
        assertTrue(body.containsKey("items"));
        assertTrue(body.containsKey("fulfillmentGroups"));
        assertTrue(body.containsKey("totals"));
    }

    @Test
    void totalsOnlyReturnsBaseFieldsAndTotals() throws Exception {
        Map<?, ?> body = ok("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77?include=totals");

        assertFalse(body.containsKey("items"));
        assertFalse(body.containsKey("fulfillmentGroups"));
        Map<?, ?> totals = (Map<?, ?>) body.get("totals");
        assertEquals(new BigDecimal("270.97"), new BigDecimal(totals.get("itemsSubtotal").toString()));
        assertFalse(totals.containsKey("grandTotal"));
        assertFalse(totals.containsKey("taxTotal"));
    }

    @Test
    void itemCountIsSumOfItemQuantitiesWhenItemsRequested() throws Exception {
        assertEquals("53", ok("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77?include=items").get("itemCount"));
    }

    @Test
    void itemCountAlwaysPresentEvenWhenItemsNotRequested() throws Exception {
        assertEquals("53", ok("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77?include=totals").get("itemCount"));
    }

    @Test
    void dottedKeyReturnsOnlyThatKey() throws Exception {
        Map<?, ?> totals = (Map<?, ?>) ok("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77?include=totals.grandTotal").get("totals");

        assertEquals(Map.of("grandTotal", new BigDecimal("310.75")).get("grandTotal"),
                new BigDecimal(totals.get("grandTotal").toString()));
        assertEquals(1, totals.size());
    }

    @Test
    void itemsWithDottedKeysOnlyReturnsRequestedFields() throws Exception {
        Map<?, ?> body = ok("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77?include=items.id,items.name");

        List<?> items = (List<?>) body.get("items");
        assertEquals(52, items.size());
        Map<?, ?> first = (Map<?, ?>) items.getFirst();
        assertEquals(Map.of("id", "5f1d9a20-3c4b-4e8f-9d21-7a6b5c4d3e2f",
                "name", "Super Start Extreme Standard Flooded Top Post Battery Group Size 90"), first);
    }

    @Test
    void unionOfBlockAndKeyReturnsBaseTotalsPlusExplicitKey() throws Exception {
        Map<?, ?> totals = (Map<?, ?>) ok("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77?include=totals.grandTotal,totals").get("totals");

        assertTrue(totals.containsKey("grandTotal"));
        assertTrue(totals.containsKey("itemsSubtotal"));
        assertFalse(totals.containsKey("taxTotal"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"bogus", "totals.bogus", "tax", "shipping", "payment", "totals,,items", "items."})
    void invalidIncludeReturns400(String include) throws Exception {
        HttpResponse<String> response = get("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77?include=" + include);

        assertEquals(400, response.statusCode(), response.body());
        assertTrue(response.body().contains("INVALID_INCLUDE"));
    }

    @Test
    void draftRequiresClientId() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77"))
                .header("Authorization", VALID_AUTH)
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("CLIENT_ID_REQUIRED"));
    }

    @Test
    void echoesValidCallerRequestId() throws Exception {
        String requestId = "7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77";

        HttpResponse<String> response = get("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77?include=totals", requestId);

        assertEquals(200, response.statusCode(), response.body());
        assertEquals(requestId, response.headers().firstValue("X-Request-Id").orElseThrow());
    }

    @Test
    void replacesCallerRequestIdThatIsNotAUuid() throws Exception {
        HttpResponse<String> response = get("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77?include=totals", "not-a-uuid");

        assertEquals(200, response.statusCode(), response.body());
        String returned = response.headers().firstValue("X-Request-Id").orElseThrow();
        assertNotEquals("not-a-uuid", returned);
        assertEquals(returned, UUID.fromString(returned).toString());
    }

    @Test
    void pathSelectsThatOrderInsteadOfTheDraftDefault() throws Exception {
        Map<?, ?> body = ok("/orders/draft/c4a2e6f8-1b3d-4e5f-9a7c-0b2d4f6a8c1e?include=totals.grandTotal", "CUST-OTHER");

        assertEquals("c4a2e6f8-1b3d-4e5f-9a7c-0b2d4f6a8c1e", body.get("id"));
        assertEquals("0", body.get("itemCount"));
        Map<?, ?> totals = (Map<?, ?>) body.get("totals");
        assertEquals(new BigDecimal("19.99"), new BigDecimal(totals.get("grandTotal").toString()));
    }

    @Test
    void unknownDraftOrderIdReturns404() throws Exception {
        HttpResponse<String> response = get("/orders/draft/" + UUID.randomUUID());

        assertEquals(404, response.statusCode(), response.body());
        assertTrue(response.body().contains("NOT_FOUND"));
    }

    @Test
    void draftOrderIdThatIsNotAUuidReturns400() throws Exception {
        HttpResponse<String> response = get("/orders/draft/not-a-uuid");

        assertEquals(400, response.statusCode(), response.body());
    }

    @Test
    void draftRequiresCustomerId() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(server.getURI().resolve("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77"))
                .header("Authorization", VALID_AUTH)
                .header("X-Client-Id", FakeSecretSource.CLIENT_ID)
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(400, response.statusCode(), response.body());
        assertTrue(response.body().contains("BAD_REQUEST"));
    }

    @Test
    void customerIdInQueryStringIsNotAccepted() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(server.getURI().resolve("/orders/draft?customerId=CUST-SEED"))
                .header("Authorization", VALID_AUTH)
                .header("X-Client-Id", FakeSecretSource.CLIENT_ID)
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(400, response.statusCode(), response.body());
        assertTrue(response.body().contains("BAD_REQUEST"));
    }

    @Test
    void draftOfAnotherCustomerReturns404() throws Exception {
        HttpResponse<String> response = get("/orders/draft/7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77", null, "CUST-OTHER");

        assertEquals(404, response.statusCode(), response.body());
        assertTrue(response.body().contains("NOT_FOUND"));
    }

    @Test
    void openDraftIsFoundByCustomerId() throws Exception {
        Map<?, ?> body = ok("/orders/draft?include=totals");

        assertEquals("7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77", body.get("id"));
        assertTrue(body.containsKey("totals"));
    }

    @Test
    void customerWithoutOpenDraftReturns404() throws Exception {
        HttpResponse<String> response = get("/orders/draft", null, "CUST-NOBODY");

        assertEquals(404, response.statusCode(), response.body());
        assertTrue(response.body().contains("NOT_FOUND"));
    }

    private Map<?, ?> ok(String path) throws IOException, InterruptedException {
        return ok(path, SEED_CUSTOMER_ID);
    }

    private Map<?, ?> ok(String path, String customerId) throws IOException, InterruptedException {
        HttpResponse<String> response = get(path, null, customerId);
        assertEquals(200, response.statusCode(), response.body());
        return json.readValue(response.body(), Map.class);
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return get(path, null, SEED_CUSTOMER_ID);
    }

    private HttpResponse<String> get(String path, String requestId) throws IOException, InterruptedException {
        return get(path, requestId, SEED_CUSTOMER_ID);
    }

    private HttpResponse<String> get(String path, String requestId, String customerId) throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                .header("Authorization", VALID_AUTH)
                .header("X-Client-Id", FakeSecretSource.CLIENT_ID);
        if (customerId != null) {
            builder.header("X-Customer-Id", customerId);
        }
        if (requestId != null) {
            builder.header("X-Request-Id", requestId);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return server.getURI().resolve(path);
    }
}
