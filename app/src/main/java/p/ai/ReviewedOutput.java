package p.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import p.documents.Passage;
import p.memory.MemoryRecord;

/** Plain-text clipboard representation of the user's reviewed answer, with optional readable sources. */
public final class ReviewedOutput {
    private static final Pattern MARKDOWN_LINK = Pattern.compile("\\[([^\\]]+)\\]\\((https?://[^\\s)]+)\\)");
    private static final Pattern TABLE_SEPARATOR = Pattern.compile("\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?");
    private static final Pattern EMPTY_CITATION = Pattern.compile("(?i)\\[(?:citation|source)\\s*:?\\s*\\]");

    private ReviewedOutput() {}

    /**
     * Copies only the reviewed answer text. Internal chunk IDs are removed if the model echoed them.
     * Optional source attribution is appended as a separate, human-readable footer.
     */
    public static String forClipboard(String reviewedText, List<Passage> citations, boolean includeSources) {
        return forClipboard(reviewedText, citations, null, includeSources);
    }

    public static String forClipboard(String reviewedText, List<Passage> citations,
                                      List<MemoryRecord> memorySources, boolean includeSources) {
        String body = reviewedText == null ? "" : reviewedText;
        if (citations != null) {
            for (Passage source : citations) {
                if (source != null && source.chunkId != null && !source.chunkId.isEmpty())
                    body = body.replace(source.chunkId, "");
            }
        }
        if (memorySources != null) {
            for (MemoryRecord memory : memorySources) {
                if (memory != null && memory.id != null && !memory.id.isEmpty()) body = body.replace(memory.id, "");
            }
        }
        body = EMPTY_CITATION.matcher(body).replaceAll("");
        body = markdownLinksAsPlainText(body);
        body = markdownTablesAsPlainText(body);
        body = body.trim();
        if (!includeSources) return body;

        List<String> refs = new ArrayList<>();
        if (citations != null) {
            for (Passage source : citations) {
                if (source == null) continue;
                String label = source.documentName == null || source.documentName.trim().isEmpty()
                        ? "Document" : source.documentName.trim();
                if (source.page > 0) label += " — page " + source.page;
                else if (source.section != null && !source.section.trim().isEmpty()) label += " — " + source.section.trim();
                if (!refs.contains(label)) refs.add(label);
            }
        }
        if (memorySources != null) {
            for (MemoryRecord memory : memorySources) {
                if (memory == null) continue;
                String label = "Saved memory" + (memory.category == null || memory.category.trim().isEmpty()
                        ? "" : " — " + memory.category.trim());
                if (!refs.contains(label)) refs.add(label);
            }
        }
        if (refs.isEmpty()) return body;
        StringBuilder result = new StringBuilder(body);
        result.append(body.isEmpty() ? "" : "\n\n").append("Sources:\n");
        for (String ref : refs) result.append("- ").append(ref).append('\n');
        return result.toString().trim();
    }

    private static String markdownLinksAsPlainText(String text) {
        Matcher matcher = MARKDOWN_LINK.matcher(text);
        StringBuffer output = new StringBuffer();
        while (matcher.find()) matcher.appendReplacement(output,
                Matcher.quoteReplacement(matcher.group(1) + " (" + matcher.group(2) + ")"));
        matcher.appendTail(output);
        return output.toString();
    }

    /** Converts Markdown tables to readable labeled rows without dropping cell content. */
    private static String markdownTablesAsPlainText(String text) {
        String[] lines = text.split("\\n", -1);
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i + 1 < lines.length && lines[i].contains("|") && TABLE_SEPARATOR.matcher(lines[i + 1].trim()).matches()) {
                String[] headers = cells(lines[i]);
                i += 2;
                while (i < lines.length && lines[i].contains("|") && !lines[i].trim().isEmpty()) {
                    String[] values = cells(lines[i]);
                    if (output.length() > 0 && output.charAt(output.length() - 1) != '\n') output.append('\n');
                    for (int c = 0; c < values.length; c++) {
                        if (c > 0) output.append("; ");
                        String header = c < headers.length && !headers[c].isEmpty() ? headers[c] : "Column " + (c + 1);
                        output.append(header).append(": ").append(values[c]);
                    }
                    output.append('\n');
                    i++;
                }
                i--;
            } else {
                output.append(lines[i]);
                if (i + 1 < lines.length) output.append('\n');
            }
        }
        return output.toString();
    }

    private static String[] cells(String line) {
        String value = line.trim();
        if (value.startsWith("|")) value = value.substring(1);
        if (value.endsWith("|")) value = value.substring(0, value.length() - 1);
        String[] cells = value.split("\\|", -1);
        for (int i = 0; i < cells.length; i++) cells[i] = cells[i].trim();
        return cells;
    }
}
