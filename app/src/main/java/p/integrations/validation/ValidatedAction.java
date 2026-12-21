package p.integrations.validation;

import p.integrations.api.ActionRequest;

import java.util.Objects;

/** Opaque proof created only by ActionValidator after application-side checks pass. */
public final class ValidatedAction {
    private final ActionRequest request;
    private final String definitionId;

    ValidatedAction(ActionRequest request, String definitionId) {
        this.request = Objects.requireNonNull(request, "request");
        this.definitionId = Objects.requireNonNull(definitionId, "definitionId");
    }

    public ActionRequest request() { return request; }
    public String definitionId() { return definitionId; }
}
