package p.documents;

public final class DocumentRecord {
    public final String id;
    public final String displayName;
    public final String mimeType;
    public final long sizeBytes;
    public final long importedAt;
    public final DocumentStatus status;
    public final int pageCount;
    public final String storageRef;
    public final String extractionError;
    public final String contentHash;

    public DocumentRecord(String id, String displayName, String mimeType, long sizeBytes,
                          long importedAt, DocumentStatus status, int pageCount,
                          String storageRef, String extractionError, String contentHash) {
        this.id = id;
        this.displayName = displayName;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.importedAt = importedAt;
        this.status = status;
        this.pageCount = pageCount;
        this.storageRef = storageRef;
        this.extractionError = extractionError;
        this.contentHash = contentHash;
    }
}
