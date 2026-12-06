package example.hello.secrets;

import com.google.api.gax.retrying.RetrySettings;
import com.google.api.gax.rpc.ApiException;
import com.google.api.gax.rpc.StatusCode;
import com.google.cloud.secretmanager.v1.AccessSecretVersionResponse;
import com.google.cloud.secretmanager.v1.SecretManagerServiceClient;
import com.google.cloud.secretmanager.v1.SecretManagerServiceSettings;
import example.hello.secrets.SecretLoadException.Category;
import jakarta.inject.Singleton;

import java.io.IOException;
import java.time.Duration;
import java.util.zip.CRC32C;

/**
 * Reads a pinned secret version with Application Default Credentials (gcloud ADC locally, Workload Identity on GKE).
 * SDK exceptions are reduced to a category so raw payloads and messages never reach logs.
 */
@Singleton
public class SecretManagerSecretSource implements SecretSource {

    private static final Duration TOTAL_TIMEOUT = Duration.ofSeconds(30);
    private static final int MAX_ATTEMPTS = 5;

    @Override
    public String access(String secretVersion) {
        try (SecretManagerServiceClient client = SecretManagerServiceClient.create(settings())) {
            return decode(client.accessSecretVersion(secretVersion));
        } catch (ApiException e) {
            throw new SecretLoadException(categoryFor(e.getStatusCode().getCode(), e.getMessage()));
        } catch (IOException e) {
            throw new SecretLoadException(Category.CREDENTIALS_UNAVAILABLE);
        } catch (SecretLoadException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new SecretLoadException(hasCause(e, IOException.class) ? Category.CREDENTIALS_UNAVAILABLE : Category.UNEXPECTED);
        }
    }

    private static SecretManagerServiceSettings settings() throws IOException {
        SecretManagerServiceSettings.Builder builder = SecretManagerServiceSettings.newBuilder();
        RetrySettings retry = builder.accessSecretVersionSettings().getRetrySettings().toBuilder()
                .setTotalTimeoutDuration(TOTAL_TIMEOUT)
                .setMaxAttempts(MAX_ATTEMPTS)
                .build();
        builder.accessSecretVersionSettings().setRetrySettings(retry);
        return builder.build();
    }

    static String decode(AccessSecretVersionResponse response) {
        byte[] data = response.getPayload().getData().toByteArray();
        if (response.getPayload().hasDataCrc32C()) {
            CRC32C crc = new CRC32C();
            crc.update(data);
            if (crc.getValue() != response.getPayload().getDataCrc32C()) {
                throw new SecretLoadException(Category.INTEGRITY_FAILURE);
            }
        }
        return response.getPayload().getData().toStringUtf8();
    }

    static Category categoryFor(StatusCode.Code code, String message) {
        return switch (code) {
            case PERMISSION_DENIED -> Category.PERMISSION_DENIED;
            case UNAUTHENTICATED -> Category.UNAUTHENTICATED;
            case NOT_FOUND -> Category.NOT_FOUND;
            case FAILED_PRECONDITION -> message != null && message.contains("DISABLED") ? Category.VERSION_DISABLED : Category.UNEXPECTED;
            case INVALID_ARGUMENT -> Category.INVALID_REFERENCE;
            case UNAVAILABLE, DEADLINE_EXCEEDED, RESOURCE_EXHAUSTED -> Category.UNAVAILABLE;
            default -> Category.UNEXPECTED;
        };
    }

    private static boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
