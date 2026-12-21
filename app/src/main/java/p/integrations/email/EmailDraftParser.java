package p.integrations.email;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Parses only a leading, unambiguous email-header block from the user's reviewed text. */
public final class EmailDraftParser {
    private static final Pattern HEADER = Pattern.compile("(?i)^(to|cc|bcc|subject)\\s*:");
    private EmailDraftParser() {}

    public static ParsedDraft parse(String reviewedText) {
        String original = reviewedText == null ? "" : reviewedText;
        String normalized = original.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        int index = 0;
        while (index < lines.length && lines[index].trim().isEmpty()) index++;
        if (index < lines.length && isDraftLabel(lines[index].trim())) index++;
        while (index < lines.length && lines[index].trim().isEmpty()) index++;
        int headerStart = index;
        java.util.LinkedHashMap<String, String> headers = new java.util.LinkedHashMap<>();
        boolean sawHeader = false;
        for (; index < lines.length; index++) {
            String line = lines[index];
            if (line.trim().isEmpty()) break;
            java.util.regex.Matcher matcher = HEADER.matcher(line.trim());
            if (!matcher.find()) {
                if (sawHeader) return ParsedDraft.ambiguous(original);
                return ParsedDraft.unstructured(join(lines, headerStart));
            }
            String key = matcher.group(1).toLowerCase(Locale.ROOT);
            if (headers.containsKey(key)) return ParsedDraft.ambiguous(original);
            int colon = line.indexOf(':');
            headers.put(key, line.substring(colon + 1).trim());
            sawHeader = true;
        }
        if (!sawHeader) {
            String withoutLabel = headerStart > 0 && headerStart < lines.length ? join(lines, headerStart) : original;
            return ParsedDraft.unstructured(withoutLabel);
        }
        if (index >= lines.length) return ParsedDraft.ambiguous(original);
        while (index < lines.length && lines[index].trim().isEmpty()) index++;
        String body = join(lines, index);
        List<String> to = recipients(headers.get("to"));
        List<String> cc = recipients(headers.get("cc"));
        List<String> bcc = recipients(headers.get("bcc"));
        return new ParsedDraft(false, true, to, cc, bcc, headers.getOrDefault("subject", ""), body);
    }

    private static boolean isDraftLabel(String line) {
        String upper = line.toUpperCase(Locale.ROOT);
        return upper.matches("(?:DRAFT(?:\\s+EMAIL)?|EMAIL\\s+DRAFT|DRAFTED\\s+EMAIL)[:：]?");
    }

    private static List<String> recipients(String value) {
        if (value == null || value.trim().isEmpty()) return Collections.emptyList();
        ArrayList<String> result = new ArrayList<>();
        for (String part : value.split("[,;]")) {
            String item = part.trim();
            if (item.isEmpty() || item.matches("(?i)\\[NEEDED\\s*:.*]")) continue;
            result.add(item);
        }
        return Collections.unmodifiableList(result);
    }

    private static String join(String[] lines, int start) {
        StringBuilder value = new StringBuilder();
        for (int i = start; i < lines.length; i++) {
            if (i > start) value.append('\n');
            value.append(lines[i]);
        }
        return value.toString();
    }

    public static final class ParsedDraft {
        public final boolean ambiguous;
        public final boolean hasHeaders;
        public final List<String> to, cc, bcc;
        public final String subject, body;
        private ParsedDraft(boolean ambiguous, boolean hasHeaders, List<String> to, List<String> cc,
                            List<String> bcc, String subject, String body) {
            this.ambiguous = ambiguous; this.hasHeaders = hasHeaders;
            this.to = to; this.cc = cc; this.bcc = bcc; this.subject = subject; this.body = body;
        }
        static ParsedDraft ambiguous(String original) {
            return new ParsedDraft(true, false, Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), "", original);
        }
        static ParsedDraft unstructured(String body) {
            return new ParsedDraft(false, false, Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), "", body);
        }
    }
}
