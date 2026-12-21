package p.integrations.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Immutable, versioned request. It is only executable after ActionValidator returns a ValidatedAction. */
public final class ActionRequest {
    public static final int CURRENT_SCHEMA_VERSION = 1;
    public final int schemaVersion;
    public final String actionId;
    public final String executionId;
    public final Map<String, Object> arguments;
    public final List<ActionSourceReference> sourceReferences;

    public ActionRequest(int schemaVersion, String actionId, String executionId,
                         Map<String, ?> arguments, List<ActionSourceReference> sourceReferences) {
        this.schemaVersion = schemaVersion;
        this.actionId = Objects.requireNonNull(actionId, "actionId");
        this.executionId = Objects.requireNonNull(executionId, "executionId");
        try {
            UUID parsed = UUID.fromString(executionId);
            if (!parsed.toString().equalsIgnoreCase(executionId)) throw new IllegalArgumentException();
        }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Execution ID must be a UUID."); }
        this.arguments = JsonValues.immutableObject(arguments);
        this.sourceReferences = Collections.unmodifiableList(new ArrayList<>(
                Objects.requireNonNull(sourceReferences, "sourceReferences")));
        if (this.sourceReferences.contains(null)) throw new IllegalArgumentException("Source references cannot contain null.");
    }

    public static ActionRequest create(int schemaVersion, String actionId, Map<String, ?> arguments,
                                       List<ActionSourceReference> sourceReferences) {
        return new ActionRequest(schemaVersion, actionId, UUID.randomUUID().toString(), arguments, sourceReferences);
    }
}
