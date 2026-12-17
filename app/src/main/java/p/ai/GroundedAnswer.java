package p.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import p.documents.Passage;
import p.memory.MemoryRecord;

public final class GroundedAnswer {
    public final String answer;
    public final boolean insufficientEvidence;
    public final List<Passage> citations;
    public final List<MemoryRecord> memorySources;

    private GroundedAnswer(String answer, boolean insufficientEvidence, List<Passage> citations,
                           List<MemoryRecord> memorySources) {
        this.answer = answer;
        this.insufficientEvidence = insufficientEvidence;
        this.citations = Collections.unmodifiableList(new ArrayList<>(citations));
        this.memorySources = Collections.unmodifiableList(new ArrayList<>(memorySources));
    }

    /** Compatibility parser for document-only callers. */
    public static GroundedAnswer parse(String raw, List<Passage> supplied) {
        return parseInternal(raw, supplied, Collections.emptyList(), false);
    }

    /** Strict parser for the current RAG request, including its exact approved-memory set. */
    public static GroundedAnswer parse(String raw, List<Passage> supplied,
                                       List<MemoryRecord> suppliedMemories) {
        return parseInternal(raw, supplied, suppliedMemories, true);
    }

    private static GroundedAnswer parseInternal(String raw, List<Passage> supplied,
                                                List<MemoryRecord> suppliedMemories,
                                                boolean requireMemoryIds) {
        try {
            JSONObject object = new JSONObject(raw);
            String answer = object.getString("answer");
            boolean insufficient = object.getBoolean("insufficient_evidence");
            JSONArray citationIds = object.getJSONArray("citations");
            JSONArray memoryIds = object.optJSONArray("memory_ids");
            if (requireMemoryIds && memoryIds == null) return invalidResponse();

            Map<String, Passage> allowedPassages = new HashMap<>();
            for (Passage passage : supplied) allowedPassages.put(passage.chunkId, passage);
            Map<String, MemoryRecord> allowedMemories = new HashMap<>();
            for (MemoryRecord memory : suppliedMemories) allowedMemories.put(memory.id, memory);

            ArrayList<Passage> validatedPassages = new ArrayList<>();
            Set<String> seenPassages = new HashSet<>();
            for (int i = 0; i < citationIds.length(); i++) {
                Object value = citationIds.get(i);
                if (!(value instanceof String)) return invalidResponse();
                Passage passage = allowedPassages.get(value);
                if (passage == null) return invalidResponse();
                if (seenPassages.add((String) value)) validatedPassages.add(passage);
            }

            ArrayList<MemoryRecord> validatedMemories = new ArrayList<>();
            Set<String> seenMemories = new HashSet<>();
            if (memoryIds != null) {
                for (int i = 0; i < memoryIds.length(); i++) {
                    Object value = memoryIds.get(i);
                    if (!(value instanceof String)) return invalidResponse();
                    MemoryRecord memory = allowedMemories.get(value);
                    if (memory == null) return invalidResponse();
                    if (seenMemories.add((String) value)) validatedMemories.add(memory);
                }
            }

            if (!insufficient && validatedPassages.isEmpty() && validatedMemories.isEmpty())
                return new GroundedAnswer("I couldn't verify a source for that answer, so I can't present it as grounded in your documents or saved memories.",
                        true, Collections.emptyList(), Collections.emptyList());
            if (insufficient && answer.trim().isEmpty())
                answer = "I couldn't find enough information in your documents or saved memories.";
            return new GroundedAnswer(answer, insufficient, validatedPassages, validatedMemories);
        } catch (Exception e) {
            return new GroundedAnswer("I couldn't validate Gemini's response. Please try again.", true,
                    Collections.emptyList(), Collections.emptyList());
        }
    }

    private static GroundedAnswer invalidResponse() {
        return new GroundedAnswer("Gemini returned an unverified source. Please try again.", true,
                Collections.emptyList(), Collections.emptyList());
    }
}
