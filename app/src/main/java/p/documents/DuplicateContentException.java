package p.documents;

public final class DuplicateContentException extends Exception {
    public final DocumentRecord existing;
    public DuplicateContentException(DocumentRecord existing) {
        super("This file has the same content as " + existing.displayName + ".");
        this.existing = existing;
    }
}
