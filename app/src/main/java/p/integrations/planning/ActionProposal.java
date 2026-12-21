package p.integrations.planning;

import p.integrations.api.ActionRequest;
import p.integrations.api.ActionSourceReference;
import p.integrations.api.JsonValues;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Untrusted, parsed proposal. Parsing never creates an executor or an Android object. */
public final class ActionProposal {
    public final int schemaVersion;
    public final String actionId;
    public final String proposalId;
    public final Map<String, Object> arguments;
    public final List<ActionSourceReference> sourceReferences;

    ActionProposal(int schemaVersion, String actionId, Map<String, ?> arguments,
                   List<ActionSourceReference> sourceReferences) {
        this.schemaVersion = schemaVersion;
        this.actionId = actionId;
        this.proposalId = UUID.randomUUID().toString();
        this.arguments = JsonValues.immutableObject(arguments);
        this.sourceReferences = Collections.unmodifiableList(new ArrayList<>(sourceReferences));
    }

    public ActionRequest toRequest() {
        return new ActionRequest(schemaVersion, actionId, proposalId, arguments, sourceReferences);
    }
}
