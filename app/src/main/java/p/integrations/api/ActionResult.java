package p.integrations.api;

import java.util.Objects;

/** Structured outcome. HANDED_OFF means only that control was offered to another surface. */
public final class ActionResult {
    public enum Status {
        SUCCESS, HANDED_OFF, FAILED, CANCELLED, UNAVAILABLE, AUTH_REQUIRED, REJECTED, AWAITING_CONFIRMATION, NEEDS_USER_INPUT
    }

    public final Status status;
    public final String message;

    public ActionResult(Status status, String message) {
        this.status = Objects.requireNonNull(status, "status");
        this.message = message == null ? "" : message;
    }

    public static ActionResult of(Status status, String message) { return new ActionResult(status, message); }
}
