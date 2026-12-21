package p.integrations.execution;

public enum ExecutionState {
    PROPOSED,
    VALIDATED,
    AWAITING_CONFIRMATION,
    EXECUTING,
    HANDED_OFF,
    COMPLETED,
    FAILED,
    CANCELLED,
    UNAVAILABLE,
    AUTH_REQUIRED
}
