package p.automation.screen;

/** User-facing outcome of one explicit, local screen inspection. */
public enum ScreenObservationStatus {
    OBSERVED, NO_ACTIVE_WINDOW, SERVICE_DISCONNECTED, CONTENT_UNAVAILABLE,
    ACCESS_DENIED, PROTECTED_CONTENT, TRUNCATED, ERROR
}
