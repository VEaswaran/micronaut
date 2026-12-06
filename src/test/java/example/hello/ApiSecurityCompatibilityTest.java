package example.hello;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Part of the breaking-change gate. openapi-diff reports newly required authentication on an existing operation
 * as compatible, but it breaks every existing caller, so this check fails when an accepted operation gains or
 * changes a security requirement. The accepted baseline path comes from -PopenapiBaseline (see build.gradle).
 */
class ApiSecurityCompatibilityTest {

    private static final Set<String> METHODS = Set.of("get", "put", "post", "delete", "patch", "head", "options");

    @Test
    void existingOperationsKeepTheirSecurityRequirements() throws IOException {
        Map<String, Object> accepted = read(Files.newInputStream(Path.of(System.getProperty("openapi.baseline"))));
        Map<String, Object> candidate = read(Objects.requireNonNull(
                getClass().getResourceAsStream("/META-INF/swagger/hello-1.0.yml"), "generated OpenAPI document"));

        List<String> problems = new ArrayList<>();
        Map<String, Map<String, Object>> acceptedPaths = map(accepted.get("paths"));
        Map<String, Map<String, Object>> candidatePaths = map(candidate.get("paths"));
        acceptedPaths.forEach((path, operations) -> operations.forEach((method, operation) -> {
            Object current = candidatePaths.getOrDefault(path, Map.of()).get(method);
            if (!METHODS.contains(method) || current == null) {
                return;
            }
            Set<String> before = schemes(map(operation), accepted);
            Set<String> after = schemes(map(current), candidate);
            if (!before.equals(after)) {
                problems.add(method.toUpperCase() + " " + path + " security changed from " + before + " to " + after);
            }
        }));

        assertTrue(problems.isEmpty(), "Breaking security change for existing callers: " + problems
                + ". Agree a versioning/migration plan before updating api/baseline/openapi.yml.");
    }

    private static Set<String> schemes(Map<String, Object> operation, Map<String, Object> document) {
        Object security = operation.containsKey("security") ? operation.get("security") : document.get("security");
        Set<String> names = new TreeSet<>();
        if (security instanceof List<?> requirements) {
            for (Object requirement : requirements) {
                names.add(new TreeSet<>(map(requirement).keySet()).toString());
            }
        }
        return names;
    }

    private static Map<String, Object> read(InputStream input) throws IOException {
        try (input) {
            return new Yaml().load(input);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> Map<String, T> map(Object value) {
        return value instanceof Map<?, ?> m ? (Map<String, T>) m : Map.of();
    }
}
