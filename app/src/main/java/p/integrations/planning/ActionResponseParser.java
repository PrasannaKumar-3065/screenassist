package p.integrations.planning;

import p.integrations.api.ActionSourceReference;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Strict JSON parser for an action proposal. It rejects duplicate keys and unknown fields. */
public final class ActionResponseParser {
    public static final int MAX_RESPONSE_CHARS = 32_768;

    public ActionProposal parse(String raw) {
        Object parsed = new StrictJsonParser(raw).parse();
        if (!(parsed instanceof Map<?, ?>)) throw new IllegalArgumentException("Action proposal must be a JSON object.");
        Map<?, ?> object = (Map<?, ?>) parsed;
        requireOnlyKeys(object, "schema_version", "action_id", "arguments", "source_references");
        Object versionValue = object.get("schema_version");
        if (!(versionValue instanceof BigDecimal)) throw new IllegalArgumentException("Schema version is required.");
        int version;
        try { version = ((BigDecimal) versionValue).intValueExact(); }
        catch (ArithmeticException e) { throw new IllegalArgumentException("Schema version must be an integer."); }
        Object actionValue = object.get("action_id");
        if (!(actionValue instanceof String) || !((String) actionValue).matches("[a-z][a-z0-9]*(?:\\.[a-z0-9_]+)+"))
            throw new IllegalArgumentException("Action ID is missing or invalid.");
        Object argumentsValue = object.get("arguments");
        if (!(argumentsValue instanceof Map<?, ?>)) throw new IllegalArgumentException("Action arguments must be an object.");
        @SuppressWarnings("unchecked") Map<String, ?> arguments = (Map<String, ?>) argumentsValue;
        ArrayList<ActionSourceReference> references = new ArrayList<>();
        Object refsValue = object.get("source_references");
        if (object.containsKey("source_references")) {
            if (!(refsValue instanceof List<?>)) throw new IllegalArgumentException("Source references must be an array.");
            List<?> refs = (List<?>) refsValue;
            if (refs.size() > 100) throw new IllegalArgumentException("Too many source references.");
            for (Object refValue : refs) {
                if (!(refValue instanceof Map<?, ?>)) throw new IllegalArgumentException("A source reference is malformed.");
                Map<?, ?> ref = (Map<?, ?>) refValue;
                requireOnlyKeys(ref, "type", "id");
                if (!(ref.get("type") instanceof String) || !(ref.get("id") instanceof String))
                    throw new IllegalArgumentException("A source reference is missing its type or ID.");
                ActionSourceReference.Type type;
                switch ((String) ref.get("type")) {
                    case "document_chunk": type = ActionSourceReference.Type.DOCUMENT_CHUNK; break;
                    case "memory": type = ActionSourceReference.Type.MEMORY; break;
                    case "shared_context": type = ActionSourceReference.Type.SHARED_CONTEXT; break;
                    default: throw new IllegalArgumentException("Source reference type is unsupported.");
                }
                references.add(new ActionSourceReference(type, (String) ref.get("id")));
            }
        }
        return new ActionProposal(version, (String) actionValue, arguments, references);
    }

    private static void requireOnlyKeys(Map<?, ?> object, String... allowed) {
        java.util.HashSet<String> set = new java.util.HashSet<>(java.util.Arrays.asList(allowed));
        for (Object key : object.keySet()) {
            if (!(key instanceof String) || !set.contains(key))
                throw new IllegalArgumentException("Action proposal contains an unsupported field.");
        }
        for (String key : allowed) {
            if (!object.containsKey(key) && !"source_references".equals(key))
                throw new IllegalArgumentException("Action proposal is missing a required field.");
        }
    }

    /** Minimal strict JSON reader with duplicate-key detection and bounded depth/node counts. */
    private static final class StrictJsonParser {
        private final String text;
        private int offset;
        private int nodes;

        StrictJsonParser(String text) {
            if (text == null || text.length() > MAX_RESPONSE_CHARS) throw new IllegalArgumentException("Action response is missing or too large.");
            this.text = text;
        }

        Object parse() {
            skipWhitespace();
            Object value = value(0);
            skipWhitespace();
            if (offset != text.length()) fail("Unexpected trailing content.");
            return value;
        }

        private Object value(int depth) {
            if (depth > 8) fail("Action response nesting is too deep.");
            if (++nodes > 512) fail("Action response has too many values.");
            skipWhitespace();
            if (offset >= text.length()) return fail("Unexpected end of JSON.");
            char c = text.charAt(offset);
            if (c == '{') return object(depth + 1);
            if (c == '[') return array(depth + 1);
            if (c == '"') return string();
            if (c == 't' && literal("true")) return Boolean.TRUE;
            if (c == 'f' && literal("false")) return Boolean.FALSE;
            if (c == 'n' && literal("null")) return null;
            if (c == '-' || (c >= '0' && c <= '9')) return number();
            return fail("Invalid JSON value.");
        }

        private Map<String, Object> object(int depth) {
            offset++;
            skipWhitespace();
            LinkedHashMap<String, Object> result = new LinkedHashMap<>();
            if (take('}')) return result;
            while (true) {
                skipWhitespace();
                if (offset >= text.length() || text.charAt(offset) != '"') fail("Object key must be a string.");
                String key = string();
                skipWhitespace();
                if (!take(':')) fail("Expected ':' after object key.");
                Object member = value(depth);
                if (result.containsKey(key)) fail("Duplicate object key is not allowed.");
                result.put(key, member);
                skipWhitespace();
                if (take('}')) return result;
                if (!take(',')) fail("Expected ',' between object fields.");
            }
        }

        private List<Object> array(int depth) {
            offset++;
            skipWhitespace();
            ArrayList<Object> result = new ArrayList<>();
            if (take(']')) return result;
            while (true) {
                if (result.size() >= 100) fail("An action array is too large.");
                result.add(value(depth));
                skipWhitespace();
                if (take(']')) return result;
                if (!take(',')) fail("Expected ',' between array items.");
            }
        }

        private String string() {
            offset++;
            StringBuilder result = new StringBuilder();
            while (offset < text.length()) {
                char c = text.charAt(offset++);
                if (c == '"') return result.toString();
                if (c < 0x20) fail("Control characters are not allowed in JSON strings.");
                if (c != '\\') { result.append(c); continue; }
                if (offset >= text.length()) fail("Incomplete JSON escape.");
                char escaped = text.charAt(offset++);
                switch (escaped) {
                    case '"': result.append('"'); break;
                    case '\\': result.append('\\'); break;
                    case '/': result.append('/'); break;
                    case 'b': result.append('\b'); break;
                    case 'f': result.append('\f'); break;
                    case 'n': result.append('\n'); break;
                    case 'r': result.append('\r'); break;
                    case 't': result.append('\t'); break;
                    case 'u':
                        if (offset + 4 > text.length()) fail("Incomplete Unicode escape.");
                        try { result.append((char) Integer.parseInt(text.substring(offset, offset + 4), 16)); }
                        catch (NumberFormatException e) { return fail("Invalid Unicode escape."); }
                        offset += 4;
                        break;
                    default: return fail("Invalid JSON escape.");
                }
                if (result.length() > 4096) fail("An action string is too long.");
            }
            return fail("Unterminated JSON string.");
        }

        private BigDecimal number() {
            int start = offset;
            if (take('-') && offset >= text.length()) return fail("Invalid JSON number.");
            if (take('0')) {
                if (offset < text.length() && Character.isDigit(text.charAt(offset))) return fail("Leading zero is invalid.");
            } else {
                if (offset >= text.length() || text.charAt(offset) < '1' || text.charAt(offset) > '9') return fail("Invalid JSON number.");
                while (offset < text.length() && Character.isDigit(text.charAt(offset))) offset++;
            }
            if (take('.')) {
                int fraction = offset;
                while (offset < text.length() && Character.isDigit(text.charAt(offset))) offset++;
                if (fraction == offset) return fail("Invalid JSON fraction.");
            }
            if (take('e') || take('E')) {
                if (!take('+')) take('-');
                int exponent = offset;
                while (offset < text.length() && Character.isDigit(text.charAt(offset))) offset++;
                if (exponent == offset) return fail("Invalid JSON exponent.");
            }
            try { return new BigDecimal(text.substring(start, offset)); }
            catch (NumberFormatException e) { return fail("Invalid JSON number."); }
        }

        private boolean literal(String literal) {
            if (!text.startsWith(literal, offset)) return false;
            offset += literal.length();
            return true;
        }

        private boolean take(char c) {
            if (offset < text.length() && text.charAt(offset) == c) { offset++; return true; }
            return false;
        }

        private void skipWhitespace() {
            while (offset < text.length()) {
                char c = text.charAt(offset);
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') offset++; else return;
            }
        }

        private <T> T fail(String message) { throw new IllegalArgumentException(message); }
    }
}
