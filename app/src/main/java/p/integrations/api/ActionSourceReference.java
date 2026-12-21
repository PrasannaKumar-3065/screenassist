package p.integrations.api;

import java.util.Objects;
import java.util.UUID;

/** A reference to provenance already known by the application; never a path or URI grant. */
public final class ActionSourceReference {
    public enum Type { DOCUMENT_CHUNK, MEMORY, SHARED_CONTEXT }

    public final Type type;
    public final String id;

    public ActionSourceReference(Type type, String id) {
        this.type = Objects.requireNonNull(type, "type");
        this.id = Objects.requireNonNull(id, "id");
        try {
            UUID parsed = UUID.fromString(id);
            if (!parsed.toString().equalsIgnoreCase(id)) throw new IllegalArgumentException();
        }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Source reference ID must be a UUID."); }
    }

    public String key() { return type.name() + ":" + id; }

    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ActionSourceReference)) return false;
        ActionSourceReference that = (ActionSourceReference) other;
        return type == that.type && id.equals(that.id);
    }

    @Override public int hashCode() { return Objects.hash(type, id); }
}
