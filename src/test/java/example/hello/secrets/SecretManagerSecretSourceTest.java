package example.hello.secrets;

import com.google.api.gax.rpc.StatusCode;
import com.google.cloud.secretmanager.v1.AccessSecretVersionResponse;
import com.google.cloud.secretmanager.v1.SecretPayload;
import com.google.protobuf.ByteString;
import example.hello.secrets.SecretLoadException.Category;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32C;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SecretManagerSecretSourceTest {

    private static final String SYNTHETIC = "synthetic-client-7";

    @Test
    void decodesPayloadWithMatchingChecksum() {
        assertEquals(SYNTHETIC, SecretManagerSecretSource.decode(response(SYNTHETIC, crc(SYNTHETIC))));
    }

    @Test
    void rejectsChecksumMismatchWithoutExposingTheValue() {
        SecretLoadException error = assertThrows(SecretLoadException.class,
                () -> SecretManagerSecretSource.decode(response(SYNTHETIC, crc(SYNTHETIC) + 1)));

        assertEquals(Category.INTEGRITY_FAILURE, error.category());
        assertFalse(error.getMessage().contains(SYNTHETIC));
    }

    @Test
    void mapsStatusCodesToActionableCategories() {
        assertEquals(Category.PERMISSION_DENIED, SecretManagerSecretSource.categoryFor(StatusCode.Code.PERMISSION_DENIED, null));
        assertEquals(Category.UNAUTHENTICATED, SecretManagerSecretSource.categoryFor(StatusCode.Code.UNAUTHENTICATED, null));
        assertEquals(Category.NOT_FOUND, SecretManagerSecretSource.categoryFor(StatusCode.Code.NOT_FOUND, null));
        assertEquals(Category.UNAVAILABLE, SecretManagerSecretSource.categoryFor(StatusCode.Code.UNAVAILABLE, null));
        assertEquals(Category.UNAVAILABLE, SecretManagerSecretSource.categoryFor(StatusCode.Code.DEADLINE_EXCEEDED, null));
        assertEquals(Category.VERSION_DISABLED,
                SecretManagerSecretSource.categoryFor(StatusCode.Code.FAILED_PRECONDITION, "Secret Version is in DISABLED state."));
        assertEquals(Category.UNEXPECTED, SecretManagerSecretSource.categoryFor(StatusCode.Code.INTERNAL, null));
    }

    private static AccessSecretVersionResponse response(String value, long checksum) {
        return AccessSecretVersionResponse.newBuilder()
                .setPayload(SecretPayload.newBuilder().setData(ByteString.copyFromUtf8(value)).setDataCrc32C(checksum))
                .build();
    }

    private static long crc(String value) {
        CRC32C crc = new CRC32C();
        crc.update(value.getBytes(StandardCharsets.UTF_8));
        return crc.getValue();
    }
}
