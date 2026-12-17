package p.memory;

import android.content.Context;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import p.documents.DocumentDatabase;

/** Persistent memory operations. Every create/update requires explicit UI approval. */
public final class MemoryRepository {
    public static final int MAX_CONTENT_CHARS = 2000;
    public static final String CATEGORY_PREFERENCE = "Preference";
    public static final String CATEGORY_PROJECT = "Project context";
    public static final String CATEGORY_RECURRING = "Recurring detail";
    public static final String CATEGORY_OTHER = "Other";
    public static final List<String> CATEGORIES = Collections.unmodifiableList(Arrays.asList(
            CATEGORY_PREFERENCE, CATEGORY_PROJECT, CATEGORY_RECURRING, CATEGORY_OTHER));

    private final DocumentDatabase database;

    public MemoryRepository(Context context) {
        database = new DocumentDatabase(context.getApplicationContext());
    }

    public synchronized MemoryRecord create(String content, String category, String source,
                                            boolean explicitlyApproved, boolean sensitiveAcknowledged) {
        if (!explicitlyApproved) throw new SecurityException("Saving memory requires explicit user approval.");
        String safeContent = validateContent(content);
        String safeCategory = validateCategory(category);
        String sensitivity = MemorySensitivity.classify(safeContent);
        requireSensitiveAcknowledgement(sensitivity, sensitiveAcknowledged);
        long now = System.currentTimeMillis();
        MemoryRecord record = new MemoryRecord(UUID.randomUUID().toString(), safeContent, safeCategory,
                validateSource(source), now, now, true, sensitivity, sensitiveAcknowledged);
        database.insertMemory(record);
        return record;
    }

    public synchronized List<MemoryRecord> list() {
        return Collections.unmodifiableList(database.listMemories());
    }

    public synchronized MemoryRecord get(String id) {
        return database.getMemory(id);
    }

    public synchronized MemoryRecord update(String id, String content, String category,
                                            boolean explicitlyApproved, boolean sensitiveAcknowledged) {
        if (!explicitlyApproved) throw new SecurityException("Updating memory requires explicit user approval.");
        MemoryRecord existing = database.getMemory(id);
        if (existing == null) throw new IllegalArgumentException("This memory no longer exists.");
        String safeContent = validateContent(content);
        String sensitivity = MemorySensitivity.classify(safeContent);
        requireSensitiveAcknowledgement(sensitivity, sensitiveAcknowledged);
        MemoryRecord updated = new MemoryRecord(existing.id, safeContent, validateCategory(category),
                existing.source, existing.createdAt, Math.max(System.currentTimeMillis(), existing.updatedAt + 1),
                true, sensitivity, sensitiveAcknowledged);
        if (database.updateMemory(updated) != 1) throw new IllegalStateException("The memory could not be updated.");
        return updated;
    }

    public synchronized boolean delete(String id) {
        return database.deleteMemory(id) == 1;
    }

    public synchronized int clearAll() {
        return database.clearMemories();
    }

    public synchronized void close() {
        database.close();
    }

    private static String validateContent(String content) {
        String value = content == null ? "" : content.trim();
        if (value.isEmpty()) throw new IllegalArgumentException("Memory cannot be empty.");
        if (value.length() > MAX_CONTENT_CHARS)
            throw new IllegalArgumentException("Memory is limited to " + MAX_CONTENT_CHARS + " characters.");
        return value;
    }

    private static String validateCategory(String category) {
        if (CATEGORIES.contains(category)) return category;
        throw new IllegalArgumentException("Choose a valid memory category.");
    }

    private static String validateSource(String source) {
        String value = source == null ? "user_explicit" : source.replaceAll("[\\p{Cntrl}]", " ").trim();
        if (value.isEmpty()) value = "user_explicit";
        if (value.length() > 120) value = value.substring(0, 120);
        return value;
    }

    private static void requireSensitiveAcknowledgement(String sensitivity, boolean acknowledged) {
        if (MemorySensitivity.requiresConfirmation(sensitivity) && !acknowledged)
            throw new SecurityException("Review and confirm the sensitive-memory disclosure before saving.");
    }
}
