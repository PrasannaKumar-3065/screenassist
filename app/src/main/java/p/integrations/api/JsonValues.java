package p.integrations.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Copies and bounds the JSON-compatible values accepted in action arguments. */
public final class JsonValues {
    public static final int MAX_DEPTH = 8;
    public static final int MAX_COLLECTION_SIZE = 100;
    public static final int MAX_STRING_LENGTH = 4096;
    public static final int MAX_NODES = 512;

    private JsonValues() {}

    public static Map<String, Object> immutableObject(Map<String, ?> value) {
        if (value == null) throw new IllegalArgumentException("Arguments are required.");
        Counter counter = new Counter();
        @SuppressWarnings("unchecked") Map<String, Object> copy = (Map<String, Object>) freeze(value, 0, counter);
        return copy;
    }

    private static Object freeze(Object value, int depth, Counter counter) {
        if (depth > MAX_DEPTH) throw new IllegalArgumentException("Argument nesting is too deep.");
        if (++counter.nodes > MAX_NODES) throw new IllegalArgumentException("Arguments contain too many values.");
        if (value == null || value instanceof Boolean) return value;
        if (value instanceof String) {
            String string = (String) value;
            if (string.length() > MAX_STRING_LENGTH) throw new IllegalArgumentException("An argument string is too long.");
            return string;
        }
        if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long
                || value instanceof java.math.BigInteger || value instanceof java.math.BigDecimal
                || value instanceof Double || value instanceof Float) {
            if ((value instanceof Double && !Double.isFinite((Double) value))
                    || (value instanceof Float && !Float.isFinite((Float) value)))
                throw new IllegalArgumentException("Non-finite numbers are not valid JSON arguments.");
            return value;
        }
        if (value instanceof Map<?, ?>) {
            Map<?, ?> input = (Map<?, ?>) value;
            if (input.size() > MAX_COLLECTION_SIZE) throw new IllegalArgumentException("An argument object is too large.");
            LinkedHashMap<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : input.entrySet()) {
                if (!(entry.getKey() instanceof String)) throw new IllegalArgumentException("Argument object keys must be strings.");
                String key = (String) entry.getKey();
                if (key.isEmpty() || key.length() > 128) throw new IllegalArgumentException("An argument key is invalid.");
                result.put(key, freeze(entry.getValue(), depth + 1, counter));
            }
            return Collections.unmodifiableMap(result);
        }
        if (value instanceof List<?>) {
            List<?> input = (List<?>) value;
            if (input.size() > MAX_COLLECTION_SIZE) throw new IllegalArgumentException("An argument list is too large.");
            ArrayList<Object> result = new ArrayList<>(input.size());
            for (Object item : input) result.add(freeze(item, depth + 1, counter));
            return Collections.unmodifiableList(result);
        }
        throw new IllegalArgumentException("Arguments must contain only JSON values.");
    }

    private static final class Counter { int nodes; }
}
