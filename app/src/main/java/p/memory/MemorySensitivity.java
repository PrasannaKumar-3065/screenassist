package p.memory;

import java.util.Locale;
import java.util.regex.Pattern;

/** Conservative warning classifier. It never saves or blocks data by itself. */
public final class MemorySensitivity {
    public static final String STANDARD = "STANDARD";
    public static final String SENSITIVE = "SENSITIVE_REVIEW_REQUIRED";

    private static final Pattern SENSITIVE_TERMS = Pattern.compile(
            "\\b(health|medical|diagnos(?:is|ed)|medication|medicine|prescription|" +
            "diabetes|cancer|pregnan(?:t|cy)|therapy|mental health|blood pressure|" +
            "bank|salary|income|debt|credit card|tax return|investment|account number|" +
            "password|passcode|pin code|social security|ssn|passport|driver'?s license|" +
            "date of birth|\\bdob\\b|home address|religio(?:n|us)|church|mosque|temple|" +
            "politic(?:al|s)?|vote for|political party)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private MemorySensitivity() { }

    public static String classify(String content) {
        String value = content == null ? "" : content.toLowerCase(Locale.ROOT);
        return SENSITIVE_TERMS.matcher(value).find() ? SENSITIVE : STANDARD;
    }

    public static boolean requiresConfirmation(String sensitivity) {
        return SENSITIVE.equals(sensitivity);
    }
}
