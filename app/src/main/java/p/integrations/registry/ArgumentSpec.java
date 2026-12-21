package p.integrations.registry;

import java.util.Objects;
import java.util.regex.Pattern;

/** Application-defined schema for one top-level JSON action argument. */
public final class ArgumentSpec {
    public enum Type { STRING, INTEGER, NUMBER, BOOLEAN, OBJECT, ARRAY }
    public enum Format { NONE, HTTPS_URL, UUID, PHONE_NUMBER, EMAIL, PRESERVE_TEXT }

    public final Type type;
    public final boolean required;
    public final int maxLength;
    public final Format format;
    public final Pattern pattern;
    public final int maxItems;
    public final Type itemType;
    public final Format itemFormat;
    /** False only for application-owned fields that must never be exposed to Gemini. */
    public final boolean modelVisible;
    public final String description;

    public ArgumentSpec(Type type, boolean required, int maxLength, Format format, String pattern) {
        this(type, required, maxLength, format, pattern, 100, null, Format.NONE, true, "");
    }

    private ArgumentSpec(Type type, boolean required, int maxLength, Format format, String pattern,
                         int maxItems, Type itemType, Format itemFormat) {
        this(type, required, maxLength, format, pattern, maxItems, itemType, itemFormat, true, "");
    }
    private ArgumentSpec(Type type, boolean required, int maxLength, Format format, String pattern,
                         int maxItems, Type itemType, Format itemFormat, boolean modelVisible, String description) {
        this.type = Objects.requireNonNull(type, "type");
        this.required = required;
        this.maxLength = maxLength;
        this.format = format == null ? Format.NONE : format;
        this.pattern = pattern == null || pattern.isEmpty() ? null : Pattern.compile(pattern);
        this.maxItems = maxItems;
        this.itemType = itemType;
        this.itemFormat = itemFormat == null ? Format.NONE : itemFormat;
        this.modelVisible = modelVisible;
        this.description = description == null ? "" : description;
        if (maxLength < 0 || maxItems < 0) throw new IllegalArgumentException("Argument limits cannot be negative.");
    }

    public static ArgumentSpec requiredString(int maxLength) {
        return new ArgumentSpec(Type.STRING, true, maxLength, Format.NONE, null);
    }
    public static ArgumentSpec requiredText(int maxLength) {
        return new ArgumentSpec(Type.STRING, true, maxLength, Format.PRESERVE_TEXT, null);
    }
    public static ArgumentSpec optionalString(int maxLength) {
        return new ArgumentSpec(Type.STRING, false, maxLength, Format.NONE, null);
    }
    public static ArgumentSpec optionalBoolean() {
        return new ArgumentSpec(Type.BOOLEAN, false, 0, Format.NONE, null);
    }
    public static ArgumentSpec requiredStringArray(int maxItems, Format itemFormat) {
        return new ArgumentSpec(Type.ARRAY, true, 0, Format.NONE, null, maxItems, Type.STRING, itemFormat);
    }
    public static ArgumentSpec optionalStringArray(int maxItems, Format itemFormat) {
        return new ArgumentSpec(Type.ARRAY, false, 0, Format.NONE, null, maxItems, Type.STRING, itemFormat);
    }
    public static ArgumentSpec internalOptionalStringArray(int maxItems, Format itemFormat) {
        return new ArgumentSpec(Type.ARRAY, false, 0, Format.NONE, null, maxItems, Type.STRING, itemFormat, false, "");
    }
    public ArgumentSpec withFormat(Format value) { return new ArgumentSpec(type, required, maxLength, value, null, maxItems, itemType, itemFormat, modelVisible, description); }
    public ArgumentSpec withPattern(String value) { return new ArgumentSpec(type, required, maxLength, format, value, maxItems, itemType, itemFormat, modelVisible, description); }
    public ArgumentSpec withDescription(String value) { return new ArgumentSpec(type, required, maxLength, format, pattern == null ? null : pattern.pattern(), maxItems, itemType, itemFormat, modelVisible, value); }
}
