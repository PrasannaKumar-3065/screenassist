package p.automation.nodes;

import java.util.Locale;
import java.util.regex.Pattern;

/** Conservative local redaction. Editable values are never read into the snapshot. */
public final class SensitiveContentRedactor {
    private static final Pattern SENSITIVE_LABEL = Pattern.compile(
            "(?i)(password|passcode|one.?time|otp|verification|auth(?:entication)?|security.?code|cvv|cvc|card.?number|pin)");
    private static final Pattern CARD_LIKE = Pattern.compile("(?<!\\d)(?:\\d[ -]?){13,19}(?!\\d)");
    private static final Pattern OTP_LIKE = Pattern.compile("(?<!\\d)\\d{4,8}(?!\\d)");
    private static final Pattern TOKEN_LIKE = Pattern.compile("(?i)\\b(?:bearer\\s+)?[A-Za-z0-9_-]{28,}\\b");

    public Result redact(boolean password, boolean editable, CharSequence safeText,
                         CharSequence safeDescription, String className) {
        String scannedText=bounded(safeText,4096), scannedDescription=bounded(safeDescription,4096);
        String label = (scannedText + " " + scannedDescription + " "
                + bounded(className,256)).toLowerCase(Locale.ROOT);
        if (password) return new Result("", "", true, "password field");
        if (editable) return new Result("", "", true, "editable field value omitted");
        if (SENSITIVE_LABEL.matcher(label).find()) return new Result("", "", true, "sensitive field omitted");
        String text = scannedText;
        String description = scannedDescription;
        if (OTP_LIKE.matcher(text.trim()).matches()) return new Result("", description, true, "one-time-code-like value omitted");
        if (TOKEN_LIKE.matcher(text).find()) return new Result("", description, true, "credential-like token omitted");
        if (CARD_LIKE.matcher(text).find()) return new Result("", description, true, "payment-card-like value omitted");
        if (CARD_LIKE.matcher(description).find()) return new Result(text, "", true, "payment-card-like description omitted");
        return new Result(text, description, false, "");
    }

    private static String bounded(CharSequence value,int max) {
        if(value==null)return "";
        int length=Math.min(value.length(),max);
        StringBuilder out=new StringBuilder(length);
        for(int i=0;i<length;i++)out.append(value.charAt(i));
        return out.toString();
    }

    public static final class Result {
        public final String text, contentDescription, reason;
        public final boolean redacted;
        Result(String text, String contentDescription, boolean redacted, String reason) {
            this.text=text; this.contentDescription=contentDescription; this.redacted=redacted; this.reason=reason;
        }
    }
}
