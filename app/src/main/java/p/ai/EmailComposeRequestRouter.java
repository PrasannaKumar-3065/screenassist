package p.ai;

import java.util.Locale;
import p.integrations.api.ActionRequest;

/** Conservative classifier: only explicit external-compose wording leaves ordinary answer/draft routing. */
public final class EmailComposeRequestRouter {
    private EmailComposeRequestRouter() {}

    public static boolean shouldUseStructuredTool(String prompt, String workflow) {
        if (prompt == null) return false;
        String value = prompt.toLowerCase(Locale.ROOT);
        boolean composeVerb = value.matches("(?s).*\\b(compose|prepare|open|create|draft|write|make)\\b.{0,60}\\b(email|gmail)\\b.*")
                || value.matches("(?s).*\\b(email|gmail)\\b.{0,60}\\b(compose|prepare|open|create|draft|write|make)\\b.*");
        boolean explicitExternalTarget = value.contains("gmail") || value.contains("email app")
                || value.contains("email application") || value.contains("open the email");
        boolean asksForAttachment = value.matches("(?s).*(\\battach|\\battachment|\\bresume|\\bcv)\\b.*");
        return explicitExternalTarget && (composeVerb || asksForAttachment)
                || "Draft email or reply".equals(workflow) && composeVerb && asksForAttachment;
    }

    public static boolean hasBodyOnlyEmailContent(ActionRequest request) {
        Object value = request == null ? null : request.arguments.get("body");
        if (!(value instanceof String)) return false;
        String body = ((String) value).trim();
        return !body.matches("(?is)^\\s*(\\[DRAFT\\]|to:|cc:|bcc:|subject:|attachments?:).*")
                && !body.matches("(?is).*\\n\\s*(to|cc|bcc|subject|attachments?):\\s.*");
    }
}
