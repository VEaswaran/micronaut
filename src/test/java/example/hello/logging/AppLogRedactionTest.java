package example.hello.logging;

import example.hello.support.LogCapture;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Uses synthetic markers only: no real customer, card or credential data.
 */
class AppLogRedactionTest {

    private static final String PAN = "4111111111111111";
    private static final String CVV = "737";
    private static final String MARKER = "SYNTHETIC-PII-MARKER";
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static final LogEvent DIAGNOSTIC = new LogEvent() {
        public String eventName() {
            return "test.diagnostic";
        }

        public String message() {
            return "Diagnostic.";
        }

        public Set<String> fields() {
            return Set.of("requestId", "status", "details", "password", "note");
        }
    };

    @AfterEach
    void resetPolicy() {
        AppLog.configureAdditionalKeys(List.of());
    }

    @Test
    void protectedKeysAreMaskedAtAnyDepthIncludingAliasesAndLists() {
        Map<String, Object> details = Map.of(
                "Email_Address", MARKER + "@example.com",
                "E-Mail", MARKER,
                "card", Map.of("cardNumber", PAN, "CVV", CVV, "track_2", MARKER),
                "payments", List.of(Map.of("PAN", PAN), Map.of("pin_block", MARKER)),
                "session", Map.of("access-token", MARKER, "Set-Cookie", MARKER),
                "safe", "kept");

        String line = render(LogRedactor.defaults(), "requestId", "r-1", "status", 403, "details", details, "password", MARKER);

        assertFalse(line.contains(PAN));
        assertFalse(line.contains(MARKER));
        assertFalse(line.contains("\"" + CVV + "\""));
        assertTrue(line.contains("\"password\":\"[REDACTED]\""));
        assertTrue(line.contains("\"safe\":\"kept\""));
        assertTrue(line.contains("\"requestId\":\"r-1\""));
        assertTrue(line.contains("\"status\":403"));
    }

    @Test
    void configuredKeysAreMaskedWithSeparatorAndCaseVariants() {
        LogRedactor policy = LogRedactor.withAdditionalKeys(List.of("loyaltyNumber", "customer_ref"));
        Map<String, Object> details = Map.of("LOYALTY-NUMBER", MARKER, "nested", List.of(Map.of("CustomerRef", MARKER)));

        String line = render(policy, "details", details);

        assertFalse(line.contains(MARKER));
        assertEquals(2, line.split("\\[REDACTED]", -1).length - 1);
    }

    @Test
    void emptyConfigurationCannotDisableDefaults() {
        AppLog.configureAdditionalKeys(List.of());
        assertTrue(LogRedactor.withAdditionalKeys(List.of()).isProtected("Client-Secret"));
        assertFalse(render(LogRedactor.withAdditionalKeys(List.of()), "details", Map.of("client_secret", MARKER)).contains(MARKER));
    }

    @Test
    void invalidConfigurationIsRejectedAndDefaultsRemainActive() {
        AppLog.configureAdditionalKeys(List.of("loyaltyNumber"));
        assertThrows(IllegalArgumentException.class, () -> AppLog.configureAdditionalKeys(List.of("not a key!")));
        assertThrows(IllegalArgumentException.class, () -> AppLog.configureAdditionalKeys(java.util.Arrays.asList("ok", null)));

        try (LogCapture logs = LogCapture.start()) {
            AppLog.info(AppLogRedactionTest.class, DIAGNOSTIC, "details", Map.of("password", MARKER, "loyaltyNumber", MARKER));
            assertFalse(logs.text().contains(MARKER));
        }
    }

    @Test
    void unknownFieldsAreDroppedAndCounted() {
        String line = render(LogRedactor.defaults(), "requestId", "r-1", "customerName", MARKER, "rawBody", MARKER);

        assertFalse(line.contains(MARKER));
        assertFalse(line.contains("customerName"));
        assertTrue(line.contains("\"droppedFields\":2"));
    }

    @Test
    void newlineInjectionCannotSplitTheLine() {
        String line = render(LogRedactor.defaults(), "note", "ok\r\n{\"severity\":\"ERROR\",\"event\":\"forged\"}\u2028x");

        assertFalse(line.contains("\n"));
        assertFalse(line.contains("\r"));
        assertFalse(line.contains("\u2028"));
        assertFalse(line.contains("\"event\":\"forged\""));
    }

    @Test
    void longAndUnsupportedValuesAreBounded() {
        Object arbitrary = new Object() {
            @Override
            public String toString() {
                return MARKER;
            }
        };
        String line = render(LogRedactor.defaults(), "note", "x".repeat(1000), "details", Map.of("object", arbitrary));

        assertTrue(line.contains(LogRedactor.TRUNCATED));
        assertTrue(line.contains(LogRedactor.UNSUPPORTED));
        assertFalse(line.contains(MARKER));
        assertTrue(line.length() < 600);
    }

    @Test
    void exceptionsKeepClassesAndFramesButNoMessages() {
        Exception error = new IllegalStateException("cvv=" + CVV + " " + MARKER, new RuntimeException(MARKER));
        error.addSuppressed(new RuntimeException(MARKER));

        String line = AppLog.render(Level.ERROR, AppLogRedactionTest.class, DIAGNOSTIC, error, NOW, LogRedactor.defaults());

        assertFalse(line.contains(MARKER));
        assertTrue(line.contains(IllegalStateException.class.getName()));
        assertTrue(line.contains("\"causes\":[\"java.lang.RuntimeException\"]"));
        assertTrue(line.contains("\"severity\":\"ERROR\""));
        assertTrue(line.contains(AppLogRedactionTest.class.getName() + ".exceptionsKeepClassesAndFramesButNoMessages:"));
    }

    @Test
    void frameworkLogsOmitExceptionMessagesAndMdc() throws Exception {
        try (LogCapture logs = LogCapture.start()) {
            org.apache.logging.log4j.ThreadContext.put("email", MARKER);
            LogManager.getLogger("io.micronaut.synthetic").error("Framework failure", new IllegalStateException(MARKER));
            org.apache.logging.log4j.ThreadContext.clearAll();

            String line = logs.awaitLine(l -> l.contains("io.micronaut.synthetic"));
            assertTrue(line.contains("\"severity\":\"ERROR\","));
            assertTrue(line.contains("\"event\":\"framework.log\""));
            assertTrue(line.contains("\"frames\":[{\"class\""));
            assertTrue(line.contains(IllegalStateException.class.getName()));
            assertFalse(logs.text().contains(MARKER));
        }
    }

    @Test
    void severityUsesCloudLoggingNames() {
        assertTrue(AppLog.render(Level.WARN, AppLogRedactionTest.class, DIAGNOSTIC, null, NOW, LogRedactor.defaults()).contains("\"severity\":\"WARNING\""));
        assertTrue(AppLog.render(Level.DEBUG, AppLogRedactionTest.class, DIAGNOSTIC, null, NOW, LogRedactor.defaults()).contains("\"severity\":\"DEBUG\""));
    }

    private static String render(LogRedactor policy, Object... keyValues) {
        return AppLog.render(Level.INFO, AppLogRedactionTest.class, DIAGNOSTIC, null, NOW, policy, keyValues);
    }
}
