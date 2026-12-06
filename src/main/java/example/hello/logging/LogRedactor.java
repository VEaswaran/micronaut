package example.hello.logging;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Masks protected keys anywhere in a field tree and bounds every value. Built-in keys cannot be removed;
 * configuration can only add keys.
 */
public final class LogRedactor {

    public static final String REDACTED = "[REDACTED]";
    static final String UNSUPPORTED = "[UNSUPPORTED]";
    static final String TRUNCATED = "[TRUNCATED]";
    static final int MAX_STRING_LENGTH = 256;
    static final int MAX_ITEMS = 50;
    static final int MAX_DEPTH = 5;

    private static final Pattern KEY = Pattern.compile("^[A-Za-z][A-Za-z0-9_-]{0,63}$");

    static final Set<String> DEFAULT_KEYS = Set.of(
            // credentials and tokens
            "password", "passwd", "pwd", "passphrase", "secret", "clientsecret", "clientid", "xclientid",
            "username", "credential", "credentials", "token", "accesstoken", "refreshtoken", "idtoken", "bearer",
            "authorization", "proxyauthorization", "cookie", "setcookie", "session", "sessionid", "apikey", "xapikey",
            "privatekey", "otp", "recoverycode",
            // payment card data
            "pan", "cardnumber", "card", "creditcard", "creditcardnumber", "ccnumber", "accountnumber", "iban",
            "cvv", "cvv2", "cvc", "cvc2", "cid", "csc", "securitycode", "pin", "pinblock",
            "track", "trackdata", "track1", "track2", "magstripe", "expiry", "expirydate", "expirationdate", "exp",
            "cardholder", "cardholdername",
            // personal data
            "email", "emailaddress", "phone", "phonenumber", "mobile", "ssn", "socialsecuritynumber", "taxid",
            "nationalid", "passport", "passportnumber", "driverslicense", "dateofbirth", "dob", "birthdate",
            "address", "streetaddress", "firstname", "lastname", "fullname", "ipaddress", "clientip");

    private final Set<String> protectedKeys;

    private LogRedactor(Set<String> protectedKeys) {
        this.protectedKeys = Set.copyOf(protectedKeys);
    }

    public static LogRedactor defaults() {
        return new LogRedactor(DEFAULT_KEYS);
    }

    /**
     * @throws IllegalArgumentException if a key is not a plain field name; defaults stay in force either way.
     */
    public static LogRedactor withAdditionalKeys(Collection<String> additionalKeys) {
        Set<String> keys = new HashSet<>(DEFAULT_KEYS);
        for (String key : additionalKeys) {
            if (key == null || !KEY.matcher(key).matches()) {
                throw new IllegalArgumentException("app.logging.redaction.additional-keys entries must be field names matching " + KEY.pattern());
            }
            keys.add(normalize(key));
        }
        return new LogRedactor(keys);
    }

    static String normalize(String key) {
        return key.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
    }

    public boolean isProtected(String key) {
        return protectedKeys.contains(normalize(key));
    }

    Object sanitize(String key, Object value) {
        return isProtected(key) ? REDACTED : sanitize(value, 0);
    }

    private Object sanitize(Object value, int depth) {
        if (value == null || value instanceof Boolean || value instanceof Integer || value instanceof Long
                || value instanceof Short || value instanceof Byte) {
            return value;
        }
        if (value instanceof Number number) {
            return Double.isFinite(number.doubleValue()) ? number : number.toString();
        }
        if (value instanceof CharSequence text) {
            return sanitizeText(text.toString());
        }
        if (value instanceof Enum<?> constant) {
            return constant.name();
        }
        if (depth >= MAX_DEPTH) {
            return TRUNCATED;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (result.size() == MAX_ITEMS) {
                    result.put("_truncated", true);
                    break;
                }
                String childKey = sanitizeText(String.valueOf(entry.getKey()));
                result.put(childKey, isProtected(childKey) ? REDACTED : sanitize(entry.getValue(), depth + 1));
            }
            return result;
        }
        if (value instanceof Iterable<?> items) {
            List<Object> result = new ArrayList<>();
            for (Object item : items) {
                if (result.size() == MAX_ITEMS) {
                    result.add(TRUNCATED);
                    break;
                }
                result.add(sanitize(item, depth + 1));
            }
            return result;
        }
        if (value.getClass().isArray()) {
            List<Object> items = new ArrayList<>();
            for (int i = 0; i < Array.getLength(value); i++) {
                items.add(Array.get(value, i));
            }
            return sanitize(items, depth);
        }
        return UNSUPPORTED;
    }

    static String sanitizeText(String text) {
        StringBuilder out = new StringBuilder(Math.min(text.length(), MAX_STRING_LENGTH));
        for (int i = 0; i < text.length() && out.length() < MAX_STRING_LENGTH; i++) {
            char c = text.charAt(i);
            out.append(Character.isISOControl(c) || c == '\u2028' || c == '\u2029' ? ' ' : c);
        }
        return text.length() > MAX_STRING_LENGTH ? out.append(TRUNCATED).toString() : out.toString();
    }
}
