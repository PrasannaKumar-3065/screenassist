package p.automation.service;

/** A privacy-minimal snapshot of service availability. It contains no target-app data. */
public final class AccessibilityServiceStatus {
    public final boolean enabled;
    public final boolean connected;
    public final boolean interrupted;
    public final boolean accessibilityButtonAvailable;
    public final long lastConnectionChangeMillis;
    public final long lastWindowTransitionMillis;

    public AccessibilityServiceStatus(boolean enabled, boolean connected, boolean interrupted,
                                      long lastConnectionChangeMillis, long lastWindowTransitionMillis) {
        this(enabled, connected, interrupted, false, lastConnectionChangeMillis, lastWindowTransitionMillis);
    }

    public AccessibilityServiceStatus(boolean enabled, boolean connected, boolean interrupted,
                                      boolean accessibilityButtonAvailable,
                                      long lastConnectionChangeMillis, long lastWindowTransitionMillis) {
        this.enabled = enabled;
        this.connected = connected;
        this.interrupted = interrupted;
        this.accessibilityButtonAvailable = accessibilityButtonAvailable;
        this.lastConnectionChangeMillis = lastConnectionChangeMillis;
        this.lastWindowTransitionMillis = lastWindowTransitionMillis;
    }

    public boolean isReady() { return enabled && connected && !interrupted; }
}
