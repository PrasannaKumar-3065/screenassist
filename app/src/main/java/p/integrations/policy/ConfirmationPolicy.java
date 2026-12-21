package p.integrations.policy;

import p.integrations.api.ActionRequest;
import p.integrations.api.ActionSourceReference;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongSupplier;

/** Creates one-use confirmations bound to a deterministic fingerprint of the normalized request. */
public final class ConfirmationPolicy {
    public static final long CONFIRMATION_TTL_MILLIS = 60_000L;
    private final Set<String> consumed = Collections.synchronizedSet(new HashSet<>());
    private final LongSupplier clock;

    public ConfirmationPolicy() { this(System::currentTimeMillis); }

    public ConfirmationPolicy(LongSupplier clock) { this.clock = clock; }

    /** Call only from an application-controlled positive user confirmation callback. */
    public Confirmation confirmAfterUserInteraction(ActionRequest request, boolean userConfirmed) {
        if (!userConfirmed) throw new IllegalArgumentException("A confirmation requires an affirmative user interaction.");
        return new Confirmation(UUID.randomUUID().toString(), fingerprint(request), clock.getAsLong() + CONFIRMATION_TTL_MILLIS);
    }

    public boolean isBoundTo(ActionRequest request, Confirmation confirmation) {
        return confirmation != null && clock.getAsLong() <= confirmation.expiresAtMillis
                && constantTimeEquals(fingerprint(request), confirmation.fingerprint);
    }

    public boolean consume(ActionRequest request, Confirmation confirmation) {
        if (!isBoundTo(request, confirmation)) return false;
        return consumed.add(confirmation.nonce);
    }

    public static final class Confirmation {
        private final String nonce;
        private final String fingerprint;
        private final long expiresAtMillis;
        private Confirmation(String nonce, String fingerprint, long expiresAtMillis) {
            this.nonce = nonce;
            this.fingerprint = fingerprint;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    public static String fingerprint(ActionRequest request) {
        String canonical = request.schemaVersion + "\n" + request.actionId + "\n" + canonical(request.arguments) + "\n" + sourceKeys(request.sourceReferences);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 is unavailable.", e); }
    }

    private static String canonical(Object value) {
        if (value == null) return "null";
        if (value instanceof String) return quote((String) value);
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        if (value instanceof Map<?, ?>) {
            List<String> keys = new ArrayList<>();
            for (Object key : ((Map<?, ?>) value).keySet()) keys.add((String) key);
            Collections.sort(keys);
            StringBuilder result = new StringBuilder("{");
            for (String key : keys) {
                if (result.length() > 1) result.append(',');
                result.append(quote(key)).append(':').append(canonical(((Map<?, ?>) value).get(key)));
            }
            return result.append('}').toString();
        }
        if (value instanceof List<?>) {
            StringBuilder result = new StringBuilder("[");
            for (Object item : (List<?>) value) {
                if (result.length() > 1) result.append(',');
                result.append(canonical(item));
            }
            return result.append(']').toString();
        }
        throw new IllegalArgumentException("Cannot fingerprint a non-JSON action value.");
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }

    private static String sourceKeys(List<ActionSourceReference> sources) {
        ArrayList<String> keys = new ArrayList<>();
        for (ActionSourceReference source : sources) keys.add(source.key());
        Collections.sort(keys);
        return keys.toString();
    }

    private static boolean constantTimeEquals(String left, String right) {
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }
}
