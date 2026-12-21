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
    public final String type;
    public final String answer;
    public final boolean insufficientEvidence;
    public final List<Passage> citations;
    public final List<MemoryRecord> memorySources;
    public final PendingAction pendingAction;
    /** Safe, content-free reason used to diagnose malformed model output. */
    public final String validationIssue;

    private GroundedAnswer(String type, String answer, boolean insufficientEvidence, List<Passage> citations,
                           List<MemoryRecord> memorySources) {
        this.type = type;
        this.answer = answer;
        this.insufficientEvidence = insufficientEvidence;
        this.citations = Collections.unmodifiableList(new ArrayList<>(citations));
        this.memorySources = Collections.unmodifiableList(new ArrayList<>(memorySources));
        this.pendingAction = null;
        this.validationIssue = "";
    }

    private GroundedAnswer(PendingAction pending) {
        this.type = "action_proposal";
        this.answer = "Gemini proposed an action. Review the details before anything is opened.";
        this.insufficientEvidence = false;
        this.citations = Collections.emptyList();
        this.memorySources = Collections.emptyList();
        this.pendingAction = pending;
        this.validationIssue = "";
    }

    private GroundedAnswer(String type,String answer,boolean insufficient,List<Passage> citations,
                           List<MemoryRecord> memories,String validationIssue) {
        this.type=type;this.answer=answer;this.insufficientEvidence=insufficient;
        this.citations=Collections.unmodifiableList(new ArrayList<>(citations));
        this.memorySources=Collections.unmodifiableList(new ArrayList<>(memories));
        this.pendingAction=null;this.validationIssue=validationIssue;
    }

    static GroundedAnswer pending(PendingAction pending) { return new GroundedAnswer(pending); }

    static GroundedAnswer actionRejected(String message) {
        return new GroundedAnswer("answer", message, true, Collections.emptyList(), Collections.emptyList());
    }

    /** Compatibility parser for document-only callers. */
    public static GroundedAnswer parse(String raw, List<Passage> supplied) {
        return parseInternal(raw, supplied, Collections.emptyList(), false, true);
    }

    /** Strict parser for the current RAG request, including its exact approved-memory set. */
    public static GroundedAnswer parse(String raw, List<Passage> supplied,
                                       List<MemoryRecord> suppliedMemories) {
        return parseInternal(raw, supplied, suppliedMemories, true, true);
    }

    static GroundedAnswer parseActionContinuation(String raw,List<Passage> supplied,List<MemoryRecord> suppliedMemories) {
        boolean hasGrounding=!supplied.isEmpty()||!suppliedMemories.isEmpty();
        return parseInternal(raw,supplied,suppliedMemories,true,hasGrounding);
    }

    private static GroundedAnswer parseInternal(String raw, List<Passage> supplied,
                                                List<MemoryRecord> suppliedMemories,
                                                boolean requireMemoryIds, boolean requireVerifiedSourceForClaims) {
        try {
            JSONObject object = new JSONObject(extractJsonObject(raw));
            if (!object.has("answer") || !object.has("insufficient_evidence") || !object.has("citations"))
                return invalidResponse("MISSING_REQUIRED_FIELDS");
            String type = object.optString("type", "answer");
            if (!java.util.Arrays.asList("answer", "summary", "comparison", "draft", "checklist", "missing_information").contains(type)) return invalidResponse("UNSUPPORTED_RESPONSE_TYPE");
            String answer = object.getString("answer");
            boolean insufficient = object.getBoolean("insufficient_evidence");
            JSONArray citationIds = object.getJSONArray("citations");
            JSONArray memoryIds = object.optJSONArray("memory_ids");
            if (requireMemoryIds && memoryIds == null && !suppliedMemories.isEmpty()) return invalidResponse("MISSING_MEMORY_IDS");
            if (memoryIds == null) memoryIds = new JSONArray();

            Map<String, Passage> allowedPassages = new HashMap<>();
            for (Passage passage : supplied) allowedPassages.put(passage.chunkId, passage);
            Map<String, MemoryRecord> allowedMemories = new HashMap<>();
            for (MemoryRecord memory : suppliedMemories) allowedMemories.put(memory.id, memory);

            ArrayList<Passage> validatedPassages = new ArrayList<>();
            Set<String> seenPassages = new HashSet<>();
            for (int i = 0; i < citationIds.length(); i++) {
                Object value = citationIds.get(i);
                if (!(value instanceof String)) return invalidResponse("MALFORMED_CITATION_ID");
                Passage passage = allowedPassages.get(value);
                if (passage == null) return invalidResponse("UNKNOWN_CITATION_ID");
                if (seenPassages.add((String) value)) validatedPassages.add(passage);
            }

            ArrayList<MemoryRecord> validatedMemories = new ArrayList<>();
            Set<String> seenMemories = new HashSet<>();
            if (memoryIds != null) {
                for (int i = 0; i < memoryIds.length(); i++) {
                    Object value = memoryIds.get(i);
                    if (!(value instanceof String)) return invalidResponse("MALFORMED_MEMORY_ID");
                    MemoryRecord memory = allowedMemories.get(value);
                    if (memory == null) return invalidResponse("UNKNOWN_MEMORY_ID");
                    if (seenMemories.add((String) value)) validatedMemories.add(memory);
                }
            }

            if (requireVerifiedSourceForClaims && !insufficient && validatedPassages.isEmpty() && validatedMemories.isEmpty())
                return new GroundedAnswer(type, "I couldn't verify a source for that answer, so I can't present it as grounded in your documents or saved memories.",
                        true, Collections.emptyList(), Collections.emptyList());
            if (insufficient && answer.trim().isEmpty())
                answer = "I couldn't find enough information in your documents or saved memories.";
            return new GroundedAnswer(type, answer, insufficient, validatedPassages, validatedMemories);
        } catch (Exception e) {
            return invalidResponse("MALFORMED_JSON_OR_FIELD_TYPE");
        }
    }

    private static GroundedAnswer invalidResponse() {
        return invalidResponse("INVALID_RESPONSE_SCHEMA");
    }

    private static GroundedAnswer invalidResponse(String issue) {
        return new GroundedAnswer("answer", "Gemini returned an unverified source. Please try again.", true,
                Collections.emptyList(), Collections.emptyList(),issue);
    }

    private static String extractJsonObject(String raw) {
        if(raw==null)throw new IllegalArgumentException("Response is empty.");
        String trimmed=raw.trim();
        if(trimmed.startsWith("```")&&trimmed.endsWith("```")) {
            int firstLine=trimmed.indexOf('\n');
            if(firstLine>=0)trimmed=trimmed.substring(firstLine+1,trimmed.length()-3).trim();
        }
        try { new JSONObject(trimmed); return trimmed; }
        catch(Exception ignored) { /* Try an embedded object, then fail closed. */ }
        int start=trimmed.indexOf('{');if(start<0)throw new IllegalArgumentException("No JSON object.");
        boolean quoted=false,escaped=false;int depth=0;
        for(int i=start;i<trimmed.length();i++) {
            char c=trimmed.charAt(i);
            if(quoted){if(escaped)escaped=false;else if(c=='\\')escaped=true;else if(c=='\"')quoted=false;continue;}
            if(c=='\"'){quoted=true;continue;}
            if(c=='{')depth++;else if(c=='}'&&--depth==0)return trimmed.substring(start,i+1);
        }
        throw new IllegalArgumentException("Incomplete JSON object.");
    }
}
