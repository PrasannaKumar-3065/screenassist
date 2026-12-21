package p.integrations.api;

import p.integrations.policy.ActionRisk;

import java.util.Objects;

/** Application-authored metadata about one stable action identifier. */
public final class ActionCapability {
    public enum Availability { AVAILABLE, PLANNED }

    public final String actionId;
    public final String description;
    public final ActionRisk risk;
    public final Availability availability;
    public final String authorizationScope;
    public final boolean confirmationRequired;

    public ActionCapability(String actionId, String description, ActionRisk risk, Availability availability,
                            String authorizationScope, boolean confirmationRequired) {
        this.actionId = Objects.requireNonNull(actionId, "actionId");
        this.description = Objects.requireNonNull(description, "description");
        this.risk = Objects.requireNonNull(risk, "risk");
        this.availability = Objects.requireNonNull(availability, "availability");
        this.authorizationScope = authorizationScope == null ? "" : authorizationScope;
        this.confirmationRequired = confirmationRequired;
    }
}
