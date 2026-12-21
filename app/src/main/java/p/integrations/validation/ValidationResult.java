package p.integrations.validation;

public final class ValidationResult {
    public enum Code { VALID, UNKNOWN_ACTION, UNSUPPORTED_VERSION, MISSING_ARGUMENT, UNKNOWN_ARGUMENT,
        INVALID_TYPE, INVALID_VALUE, LIMIT_EXCEEDED, INVALID_SOURCE_REFERENCE }

    public final Code code;
    public final String message;
    public final ValidatedAction action;

    private ValidationResult(Code code, String message, ValidatedAction action) {
        this.code = code;
        this.message = message;
        this.action = action;
    }

    public boolean isValid() { return code == Code.VALID; }
    public static ValidationResult valid(ValidatedAction action) { return new ValidationResult(Code.VALID, "", action); }
    public static ValidationResult invalid(Code code, String message) { return new ValidationResult(code, message, null); }
}
