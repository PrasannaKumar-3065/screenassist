package p.ai;

import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import p.documents.Passage;
import p.memory.MemoryRecord;
import p.integrations.api.ActionRequest;

/** One Gemini proposal plus the exact provider turn and trusted retrieval set needed to resume it. */
public final class PendingAction {
    public final String prompt;
    public final JSONObject modelContent;
    /** Complete provider envelope retained in memory for safe provider-turn continuity/diagnostics. */
    public final JSONObject providerResponse;
    public final List<Proposal> proposals;
    final List<Passage> passages;
    final List<MemoryRecord> memories;

    PendingAction(String prompt, JSONObject providerResponse, JSONObject modelContent, List<Proposal> proposals,
                  List<Passage> passages, List<MemoryRecord> memories) {
        this.prompt=prompt;this.providerResponse=providerResponse;this.modelContent=modelContent;
        this.proposals=Collections.unmodifiableList(new ArrayList<>(proposals));
        this.passages=Collections.unmodifiableList(new ArrayList<>(passages));
        this.memories=Collections.unmodifiableList(new ArrayList<>(memories));
    }

    /** Returns an app-owned immutable revision after the user edits and selects any attachment IDs. */
    public PendingAction withReviewedProposal(int index, ActionRequest reviewedRequest) {
        if (reviewedRequest == null || index < 0 || index >= proposals.size())
            throw new IllegalArgumentException("Reviewed proposal does not match a pending action.");
        Proposal original = proposals.get(index);
        if (!original.request.actionId.equals(reviewedRequest.actionId))
            throw new IllegalArgumentException("Reviewed action type cannot change.");
        ArrayList<Proposal> revised = new ArrayList<>(proposals);
        revised.set(index, new Proposal(original.callId, reviewedRequest));
        return new PendingAction(prompt, providerResponse, modelContent, revised, passages, memories);
    }

    public static final class Proposal {
        public final String callId;
        public final ActionRequest request;
        Proposal(String callId, ActionRequest request) { this.callId=callId;this.request=request; }
    }
}
