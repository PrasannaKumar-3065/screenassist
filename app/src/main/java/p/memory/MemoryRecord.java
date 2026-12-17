package p.memory;

public final class MemoryRecord {
    public final String id;
    public final String content;
    public final String category;
    public final String source;
    public final long createdAt;
    public final long updatedAt;
    public final boolean userApproved;
    public final String sensitivity;
    public final boolean sensitiveAcknowledged;

    public MemoryRecord(String id, String content, String category, String source,
                        long createdAt, long updatedAt, boolean userApproved,
                        String sensitivity, boolean sensitiveAcknowledged) {
        this.id = id;
        this.content = content;
        this.category = category;
        this.source = source;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.userApproved = userApproved;
        this.sensitivity = sensitivity;
        this.sensitiveAcknowledged = sensitiveAcknowledged;
    }
}
