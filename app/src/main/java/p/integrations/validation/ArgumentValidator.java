package p.integrations.validation;

import p.integrations.registry.ArgumentSpec;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Applies the action-specific schema after the generic JSON value bounds have been checked. */
public final class ArgumentValidator {
    private ArgumentValidator() {}

    public static Map<String, Object> normalize(Map<String, Object> input,
                                                Map<String, ArgumentSpec> schema) throws ValidationException {
        for (String key : input.keySet()) if (!schema.containsKey(key))
            throw new ValidationException(ValidationResult.Code.UNKNOWN_ARGUMENT, "Action contains an unsupported argument.");
        for (Map.Entry<String, ArgumentSpec> entry : schema.entrySet()) {
            if (entry.getValue().required && !input.containsKey(entry.getKey()))
                throw new ValidationException(ValidationResult.Code.MISSING_ARGUMENT, "Action is missing a required argument.");
        }
        LinkedHashMap<String, Object> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            ArgumentSpec spec = schema.get(entry.getKey());
            Object value = entry.getValue();
            if (value == null) {
                throw new ValidationException(ValidationResult.Code.INVALID_TYPE, "Action arguments cannot be null.");
            }
            if (!matchesType(value, spec.type))
                throw new ValidationException(ValidationResult.Code.INVALID_TYPE, "An action argument has the wrong type.");
            Object candidate = value;
            if (value instanceof String) {
                String original = (String) value;
                String string = spec.format == ArgumentSpec.Format.PRESERVE_TEXT ? original : original.trim();
                if (string.length() > spec.maxLength)
                    throw new ValidationException(ValidationResult.Code.LIMIT_EXCEEDED, "An action argument exceeds its length limit.");
                if (spec.required && string.trim().isEmpty())
                    throw new ValidationException(ValidationResult.Code.INVALID_VALUE, "A required action argument is empty.");
                validateFormat(string, spec);
                candidate = string;
            } else if (value instanceof List<?>) {
                List<?> values = (List<?>) value;
                if (values.size() > spec.maxItems)
                    throw new ValidationException(ValidationResult.Code.LIMIT_EXCEEDED, "An action list exceeds its item limit.");
                if (spec.required && values.isEmpty())
                    throw new ValidationException(ValidationResult.Code.INVALID_VALUE, "A required action list is empty.");
                ArrayList<Object> normalizedItems = new ArrayList<>(values.size());
                for (Object item : values) {
                    if (spec.itemType != null && !matchesType(item, spec.itemType))
                        throw new ValidationException(ValidationResult.Code.INVALID_TYPE, "An action list item has the wrong type.");
                    if (item instanceof String) {
                        String normalizedItem = ((String) item).trim();
                        if (normalizedItem.isEmpty())
                            throw new ValidationException(ValidationResult.Code.INVALID_VALUE, "An action list item is empty.");
                        validateItemFormat(normalizedItem, spec.itemFormat);
                        normalizedItems.add(normalizedItem);
                    } else {
                        normalizedItems.add(item);
                    }
                }
                candidate = normalizedItems;
            }
            normalized.put(entry.getKey(), freezeContainer(candidate));
        }
        return Collections.unmodifiableMap(normalized);
    }

    private static boolean matchesType(Object value, ArgumentSpec.Type type) {
        switch (type) {
            case STRING: return value instanceof String;
            case INTEGER:
                if (!(value instanceof Number)) return false;
                try { new BigDecimal(value.toString()).longValueExact(); return true; }
                catch (ArithmeticException | NumberFormatException e) { return false; }
            case NUMBER: return value instanceof Number;
            case BOOLEAN: return value instanceof Boolean;
            case OBJECT: return value instanceof Map<?, ?>;
            case ARRAY: return value instanceof List<?>;
            default: return false;
        }
    }

    private static Object freezeContainer(Object value) {
        if (value instanceof Map<?, ?>) {
            LinkedHashMap<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) copy.put((String) entry.getKey(), freezeContainer(entry.getValue()));
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof List<?>) {
            ArrayList<Object> copy = new ArrayList<>();
            for (Object item : (List<?>) value) copy.add(freezeContainer(item));
            return Collections.unmodifiableList(copy);
        }
        return value;
    }

    private static void validateFormat(String value, ArgumentSpec spec) throws ValidationException {
        validateFormat(value, spec.format);
        if (spec.pattern != null && !spec.pattern.matcher(value).matches()) invalid("Action argument format is invalid.");
    }

    private static void validateItemFormat(String value, ArgumentSpec.Format format) throws ValidationException {
        validateFormat(value, format);
    }

    private static void validateFormat(String value, ArgumentSpec.Format format) throws ValidationException {
        try {
            switch (format) {
                case HTTPS_URL:
                    URI uri = new URI(value);
                    if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                            || uri.getHost().length() > 253 || uri.getPort() > 65535 || uri.getPort() == 0)
                        invalid("Only a well-formed HTTPS URL without user information is allowed.");
                    break;
                case UUID:
                    java.util.UUID parsed = java.util.UUID.fromString(value);
                    if (!parsed.toString().equalsIgnoreCase(value)) invalid("UUID format is invalid.");
                    break;
                case PHONE_NUMBER:
                    if (!value.matches("\\+?[0-9][0-9 ()-]{2,30}")) invalid("Phone number format is invalid.");
                    break;
                case EMAIL:
                    if (value.length() > 320 || !value.matches("(?i)[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+"))
                        invalid("Email address format is invalid.");
                    break;
                case PRESERVE_TEXT:
                    break;
                case NONE:
                    break;
            }
        } catch (URISyntaxException | IllegalArgumentException e) {
            invalid("Action argument format is invalid.");
        }
    }

    private static void invalid(String message) throws ValidationException {
        throw new ValidationException(ValidationResult.Code.INVALID_VALUE, message);
    }

    public static final class ValidationException extends Exception {
        public final ValidationResult.Code code;
        ValidationException(ValidationResult.Code code, String message) { super(message); this.code = code; }
    }
}
