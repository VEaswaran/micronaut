package example.hello;

import example.hello.support.FakeSecretSource;
import example.hello.support.LogCapture;
import io.micronaut.context.annotation.Property;
import io.micronaut.json.JsonMapper;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MicronautTest
@Property(name = "hello.client-id.secret-version", value = "projects/test-project/secrets/hello-client-id/versions/1")
@Property(name = "hello.basic-auth.username-secret-version", value = "projects/test-project/secrets/hello-basic-username/versions/1")
@Property(name = "hello.basic-auth.password-secret-version", value = "projects/test-project/secrets/hello-basic-password/versions/1")
class HelloApiTest {

    private static final String VALID_AUTH = basic(FakeSecretSource.USERNAME, FakeSecretSource.PASSWORD);
    private static final String UNKNOWN_ID = "unknown-client-MARKER";
    private static final String MALFORMED_ID = "bad id MARKER!";

    private final HttpClient http = HttpClient.newHttpClient();
    private LogCapture logs;

    @Inject
    EmbeddedServer server;

    @Inject
    JsonMapper json;

    @Inject
    FakeSecretSource source;

    @BeforeEach
    void captureLogs() {
        logs = LogCapture.start();
    }

    @AfterEach
    void stopCapture() {
        logs.close();
        Configurator.setLevel("example.hello.events", Level.INFO);
    }

    @Test
    void validCredentialsAndClientIdReturnGreeting() throws Exception {
        HttpResponse<String> response = get("/hello", FakeSecretSource.CLIENT_ID);

        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/plain"));
        assertEquals("Hello, world!", response.body());
        UUID.fromString(requestId(response));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "        | 400 | CLIENT_ID_REQUIRED",
            "'   '   | 400 | CLIENT_ID_REQUIRED",
            "bad id MARKER! | 400 | CLIENT_ID_INVALID",
            "a,b     | 400 | CLIENT_ID_INVALID",
            "unknown-client-MARKER | 403 | CLIENT_ID_NOT_ALLOWED",
    })
    void rejectedClientIdsReturnErrorArray(String clientId, int status, String code) throws Exception {
        assertError(get("/hello", clientId), status, code);
    }

    @Test
    void oversizedClientIdIsInvalid() throws Exception {
        assertError(get("/hello", "a".repeat(65)), 400, "CLIENT_ID_INVALID");
    }

    @Test
    void repeatedClientIdHeaderIsInvalid() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/hello"))
                .header("Authorization", VALID_AUTH)
                .header("X-Client-Id", FakeSecretSource.CLIENT_ID)
                .header("X-Client-Id", FakeSecretSource.CLIENT_ID)
                .build();

        assertError(http.send(request, HttpResponse.BodyHandlers.ofString()), 400, "CLIENT_ID_INVALID");
    }

    @Test
    void missingClientIdMatchesDocumentedExample() throws Exception {
        HttpResponse<String> response = get("/hello", null);

        assertEquals(400, response.statusCode());
        Map<?, ?> error = (Map<?, ?>) ((List<?>) ((Map<?, ?>) json.readValue(response.body(), Map.class)).get("error")).getFirst();
        assertEquals("CLIENT_ID_REQUIRED", error.get("errorCode"));
        assertEquals("Client ID is required.", error.get("errorDesc"));
        assertEquals("Send the X-Client-Id request header.", error.get("errorMessage"));
        assertEquals(requestId(response), error.get("correlationId"));
    }

    @Test
    void missingCredentialsReturn401WithBasicChallengeBeforeClientIdIsChecked() throws Exception {
        for (String clientId : Arrays.asList(null, FakeSecretSource.CLIENT_ID, UNKNOWN_ID, MALFORMED_ID)) {
            HttpResponse<String> response = send("/hello", clientId, null);

            assertError(response, 401, "AUTHENTICATION_REQUIRED");
            assertTrue(response.headers().firstValue("WWW-Authenticate").orElseThrow().startsWith("Basic"));
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', emptyValue = "", value = {
            "synthetic-service | wrong-password-MARKER-000",
            "wrong-user-MARKER | synthetic-password-0123456789",
            "SYNTHETIC-SERVICE | synthetic-password-0123456789",
            "''                | ''",
    })
    void invalidCredentialsReturn401(String username, String password) throws Exception {
        HttpResponse<String> response = send("/hello", FakeSecretSource.CLIENT_ID, basic(username, password));

        assertError(response, 401, "INVALID_CREDENTIALS");
        assertTrue(response.headers().firstValue("WWW-Authenticate").orElseThrow().startsWith("Basic"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Basic not-base64-MARKER!", "Bearer some-token-MARKER", "Basic"})
    void malformedOrForeignAuthorizationReturns401(String authorization) throws Exception {
        assertError(send("/hello", FakeSecretSource.CLIENT_ID, authorization), 401, "INVALID_CREDENTIALS");
    }

    @Test
    void validCredentialsStillRequireARegisteredClientId() throws Exception {
        assertError(get("/hello", null), 400, "CLIENT_ID_REQUIRED");
        assertError(get("/hello", UNKNOWN_ID), 403, "CLIENT_ID_NOT_ALLOWED");
    }

    @Test
    void credentialsAndAuthorizationHeaderNeverReachLogs() throws Exception {
        HttpResponse<String> rejected = send("/hello", FakeSecretSource.CLIENT_ID,
                basic(FakeSecretSource.USERNAME, "wrong-password-MARKER-000"));
        HttpResponse<String> accepted = get("/hello", FakeSecretSource.CLIENT_ID);

        String line = logs.awaitLine(l -> l.contains(requestId(rejected)) && l.contains("\"http.request.completed\""));
        assertTrue(line.contains("\"status\":401"));
        assertTrue(line.contains("\"reason\":\"INVALID_CREDENTIALS\""));
        logs.awaitLine(l -> l.contains(requestId(accepted)) && l.contains("\"http.request.completed\""));
        String text = logs.text();
        assertFalse(text.contains(FakeSecretSource.USERNAME));
        assertFalse(text.contains(FakeSecretSource.PASSWORD));
        assertFalse(text.contains(VALID_AUTH.substring("Basic ".length())));
        assertFalse(text.contains("MARKER"));
    }

    @Test
    void routesWithoutAnExplicitRuleRequireAuthentication() throws Exception {
        assertError(send("/test-support/failure", null, null), 401, "AUTHENTICATION_REQUIRED");
    }

    @Test
    void rejectionIsTraceableByRequestIdWithoutLoggingTheSubmittedId() throws Exception {
        HttpResponse<String> response = get("/hello", UNKNOWN_ID);
        String requestId = requestId(response);

        String line = logs.awaitLine(l -> l.contains("\"http.request.completed\"") && l.contains(requestId));
        Map<?, ?> event = json.readValue(line, Map.class);
        assertEquals("INFO", event.get("severity"));
        assertEquals("/hello", event.get("route"));
        assertEquals(403, event.get("status"));
        assertEquals("CLIENT_ID_NOT_ALLOWED", event.get("reason"));
        assertFalse(logs.text().contains(UNKNOWN_ID));
        assertFalse(logs.text().contains("MARKER"));
    }

    @Test
    void probesNeedNoCredentialsOrClientIdExposeNoDetailsAndAreNotLogged() throws Exception {
        for (String path : List.of("/health", "/health/liveness", "/health/readiness")) {
            HttpResponse<String> response = send(path, null, null);
            assertEquals(200, response.statusCode(), path);
            assertEquals(Map.of("status", "UP"), json.readValue(response.body(), Map.class), path);
        }
        get("/hello", FakeSecretSource.CLIENT_ID);
        logs.awaitLine(l -> l.contains("\"route\":\"/hello\""));
        assertTrue(logs.lines().stream().noneMatch(l -> l.contains("/health")));
    }

    @Test
    void otherManagementEndpointsAreDisabled() throws Exception {
        for (String path : List.of("/info", "/env", "/beans", "/loggers")) {
            assertError(get(path, null), 404, "NOT_FOUND");
        }
    }

    @Test
    void unknownPathKeepsNotFoundSemanticsAndLogsNoRawPathOrQuery() throws Exception {
        HttpResponse<String> response = send("/nope/MARKER?email=MARKER@example.com", null, null);

        assertError(response, 404, "NOT_FOUND");
        String line = logs.awaitLine(l -> l.contains(requestId(response)));
        assertTrue(line.contains("\"route\":\"UNMATCHED\""));
        assertFalse(logs.text().contains("MARKER"));
    }

    @Test
    void wrongMethodKeepsAllowHeader() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/hello"))
                .header("Authorization", VALID_AUTH)
                .header("X-Client-Id", FakeSecretSource.CLIENT_ID)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertError(response, 405, "METHOD_NOT_ALLOWED");
        assertTrue(response.headers().firstValue("Allow").orElseThrow().contains("GET"));
    }

    @Test
    void unexpectedFailureIsGenericAndLoggedOnceWithoutMessages() throws Exception {
        HttpResponse<String> response = get("/test-support/failure", null);

        assertError(response, 500, "INTERNAL_ERROR");
        assertFalse(response.body().contains("IllegalStateException"));
        String requestId = requestId(response);
        logs.awaitLine(l -> l.contains("\"http.request.completed\"") && l.contains(requestId));
        List<String> failures = logs.lines().stream().filter(l -> l.contains("\"http.request.failed\"")).toList();
        assertEquals(1, failures.size());
        Map<?, ?> failure = json.readValue(failures.getFirst(), Map.class);
        assertEquals("ERROR", failure.get("severity"));
        assertEquals(requestId, failure.get("requestId"));
        Map<?, ?> exception = (Map<?, ?>) failure.get("exception");
        assertEquals(IllegalStateException.class.getName(), exception.get("class"));
        assertEquals(List.of(IllegalArgumentException.class.getName()), exception.get("causes"));
        assertFalse(logs.text().contains("MARKER"));
        assertEquals(1, logs.lines().stream().filter(l -> l.contains("\"frames\"")).count());
    }

    @Test
    void debugEventsAreOffByDefaultAndAvailableWhenEnabled() throws Exception {
        get("/hello", FakeSecretSource.CLIENT_ID);
        logs.awaitLine(l -> l.contains("\"route\":\"/hello\""));
        assertTrue(logs.lines().stream().noneMatch(l -> l.contains("\"severity\":\"DEBUG\"")));

        Configurator.setLevel("example.hello.events", Level.DEBUG);
        HttpResponse<String> response = get("/hello", UNKNOWN_ID);

        String debug = logs.awaitLine(l -> l.contains("\"client_id.rejected\""));
        assertTrue(debug.contains("\"severity\":\"DEBUG\""));
        assertTrue(debug.contains(requestId(response)));
        logs.awaitLine(l -> l.contains("\"http.request.completed\"") && l.contains(requestId(response)));
        assertFalse(logs.text().contains(UNKNOWN_ID));
        assertTrue(logs.lines().stream().noneMatch(l -> l.contains("\"severity\":\"DEBUG\"") && l.contains("framework.log")));
    }

    @Test
    void everyCapturedLineIsSingleLineJson() throws Exception {
        get("/hello", MALFORMED_ID);
        send("/hello", FakeSecretSource.CLIENT_ID, basic("x", "y"));
        get("/test-support/failure", null);
        logs.awaitLine(l -> l.contains("\"http.request.failed\""));
        for (String line : logs.lines()) {
            Map<?, ?> event = json.readValue(line, Map.class);
            assertNotNull(event.get("severity"), line);
            assertNotNull(event.get("event"), line);
        }
    }

    @Test
    void secretsAreReadOnceAtStartupNotPerRequest() throws Exception {
        for (int i = 0; i < 3; i++) {
            get("/hello", FakeSecretSource.CLIENT_ID);
        }
        assertEquals(3, source.requested().size());
        assertEquals(Set.of(FakeSecretSource.CLIENT_ID_VERSION, FakeSecretSource.USERNAME_VERSION, FakeSecretSource.PASSWORD_VERSION),
                Set.copyOf(source.requested()));
    }

    private void assertError(HttpResponse<String> response, int status, String code) throws IOException {
        assertEquals(status, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
        Map<?, ?> body = json.readValue(response.body(), Map.class);
        List<?> errors = (List<?>) body.get("error");
        assertEquals(1, errors.size());
        Map<?, ?> error = (Map<?, ?>) errors.getFirst();
        assertEquals(code, error.get("errorCode"));
        assertFalse(((String) error.get("errorDesc")).isBlank());
        assertFalse(((String) error.get("errorMessage")).isBlank());
        assertFalse(response.body().contains("MARKER"));
        UUID.fromString(requestId(response));
        assertEquals(requestId(response), error.get("correlationId"));
    }

    /** Request with valid service credentials. */
    private HttpResponse<String> get(String path, String clientId) throws IOException, InterruptedException {
        return send(path, clientId, VALID_AUTH);
    }

    private HttpResponse<String> send(String path, String clientId, String authorization) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        if (clientId != null) {
            request.header("X-Client-Id", clientId);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    static String basic(String username, String password) {
        return "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    private static String requestId(HttpResponse<String> response) {
        return response.headers().firstValue("X-Request-Id").orElseThrow();
    }

    private URI uri(String path) {
        return server.getURI().resolve(path);
    }
}
