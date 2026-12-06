package example.hello.clientid;

import java.util.regex.Pattern;

public final class ClientIdFormat {

    public static final String HEADER = "X-Client-Id";
    public static final int MAX_LENGTH = 64;
    public static final String PATTERN = "^[A-Za-z0-9_-]{1,64}$";

    private static final Pattern COMPILED = Pattern.compile(PATTERN);

    private ClientIdFormat() {
    }

    public static boolean isValid(String value) {
        return value != null && COMPILED.matcher(value).matches();
    }
}
