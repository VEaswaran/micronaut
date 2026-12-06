package example.hello.secrets;

/**
 * Reads the payload of a pinned Secret Manager version.
 */
public interface SecretSource {

    String access(String secretVersion) throws SecretLoadException;
}
