package p.memory;

import p.documents.LocalSearchIndex;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Deterministic local lexical selector with an explicit item and character budget. */
public final class MemorySelector {
    public static final int MAX_ITEMS = 3;
    public static final int MAX_CONTEXT_CHARS = 1800;

    private MemorySelector() { }

    public static List<MemoryRecord> select(String query, List<MemoryRecord> records) {
        return select(query, records, MAX_ITEMS, MAX_CONTEXT_CHARS);
    }

    public static List<MemoryRecord> select(String query, List<MemoryRecord> records,
                                             int maxItems, int maxContextChars) {
        if (maxItems <= 0 || maxContextChars <= 0 || records == null || records.isEmpty())
            return Collections.emptyList();
        Set<String> terms = new LinkedHashSet<>(LocalSearchIndex.tokenize(query));
        if (terms.isEmpty()) return Collections.emptyList();

        ArrayList<MemoryRecord> eligible = new ArrayList<>();
        Map<String, Integer> df = new HashMap<>();
        Map<String, Set<String>> tokensById = new HashMap<>();
        for (MemoryRecord record : records) {
            if (record == null || !record.userApproved ||
                    (MemorySensitivity.requiresConfirmation(record.sensitivity) && !record.sensitiveAcknowledged))
                continue;
            eligible.add(record);
            Set<String> tokens = new HashSet<>(LocalSearchIndex.tokenize(record.content));
            tokensById.put(record.id, tokens);
            for (String term : terms) if (tokens.contains(term)) df.put(term, df.getOrDefault(term, 0) + 1);
        }

        ArrayList<Scored> ranked = new ArrayList<>();
        for (MemoryRecord record : eligible) {
            Set<String> tokens = tokensById.get(record.id);
            double score = 0;
            for (String term : terms) if (tokens.contains(term)) {
                int frequency = df.getOrDefault(term, 0);
                score += Math.log(1.0 + (eligible.size() - frequency + 0.5) / (frequency + 0.5));
            }
            if (score > 0) ranked.add(new Scored(record, score));
        }
        ranked.sort(Comparator.comparingDouble((Scored item) -> item.score).reversed()
                .thenComparing((Scored item) -> item.record.updatedAt, Comparator.reverseOrder())
                .thenComparing(item -> item.record.id));

        ArrayList<MemoryRecord> selected = new ArrayList<>();
        int used = 0;
        for (Scored item : ranked) {
            MemoryRecord record = item.record;
            int cost = record.id.length() + record.category.length() + record.content.length() + 64;
            if (cost + used > maxContextChars) continue;
            selected.add(record);
            used += cost;
            if (selected.size() >= maxItems) break;
        }
        return Collections.unmodifiableList(selected);
    }

    private static final class Scored {
        final MemoryRecord record;
        final double score;
        Scored(MemoryRecord record, double score) { this.record = record; this.score = score; }
    }
}
