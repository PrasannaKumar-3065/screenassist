package p.automation.controller;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Tracks an explicitly started, currently non-executing session. */
public final class AutomationSessionController {
    private static final AutomationSessionController PROCESS_CONTROLLER = new AutomationSessionController();

    private AutomationSessionState state = AutomationSessionState.INACTIVE;
    private boolean sessionStarted;
    private boolean inspectionPaused;
    private long generation;
    private String sessionId;
    private Set<String> excludedPackages = Collections.emptySet();

    public static AutomationSessionController getProcessController() { return PROCESS_CONTROLLER; }

    public synchronized AutomationSessionState getState() { return state; }
    public synchronized long getGeneration() { return generation; }
    public synchronized boolean isSessionStarted() { return sessionStarted; }
    public synchronized boolean isInspectionPaused() { return inspectionPaused; }
    public synchronized boolean canInspect() { return sessionStarted && !inspectionPaused; }
    /** Linearization point used by the task runner before starting one navigation operation. */
    public synchronized boolean tryBeginOperation(long expectedGeneration) {
        return sessionStarted && generation==expectedGeneration && state==AutomationSessionState.READY && !inspectionPaused;
    }
    public synchronized String getSessionId() { return sessionId; }
    public synchronized Set<String> getExcludedPackages() { return excludedPackages; }
    public synchronized boolean isPackageExcluded(String packageName) {
        return packageName != null && excludedPackages.contains(packageName);
    }

    public synchronized AutomationSessionState start(boolean enabled, boolean connected) {
        return start(enabled, connected, Collections.emptySet());
    }

    public synchronized AutomationSessionState start(boolean enabled, boolean connected, Set<String> excluded) {
        if (!enabled) {
            sessionStarted = false;
            inspectionPaused = false;
            sessionId = null; excludedPackages = Collections.emptySet();
            state = AutomationSessionState.SERVICE_DISABLED;
        } else if (!connected) {
            sessionStarted = false;
            inspectionPaused = false;
            sessionId = null; excludedPackages = Collections.emptySet();
            state = AutomationSessionState.SERVICE_DISCONNECTED;
        } else {
            sessionStarted = true;
            inspectionPaused = false;
            generation++;
            sessionId = UUID.randomUUID().toString();
            excludedPackages = Collections.unmodifiableSet(new LinkedHashSet<>(excluded == null ? Collections.emptySet() : excluded));
            state = AutomationSessionState.READY;
        }
        return state;
    }

    public synchronized AutomationSessionState stop() {
        sessionStarted = false;
        inspectionPaused = false;
        sessionId = null;
        excludedPackages = Collections.emptySet();
        generation++;
        state = AutomationSessionState.STOPPED;
        return state;
    }

    public synchronized AutomationSessionState pauseInspection() {
        if (sessionStarted) {
            inspectionPaused = true;
            state = AutomationSessionState.PAUSED;
        }
        return state;
    }

    public synchronized AutomationSessionState resumeInspection() {
        if (sessionStarted && state != AutomationSessionState.SERVICE_DISCONNECTED) {
            inspectionPaused = false;
            state = AutomationSessionState.READY;
        }
        return state;
    }

    public synchronized AutomationSessionState onServiceStatus(boolean enabled, boolean connected,
                                                               boolean interrupted) {
        if (!enabled) {
            invalidateIfStarted();
            state = AutomationSessionState.SERVICE_DISABLED;
        } else if (!connected || interrupted) {
            invalidateIfStarted();
            inspectionPaused = false;
            state = AutomationSessionState.SERVICE_DISCONNECTED;
        } else if (sessionStarted) {
            state = inspectionPaused ? AutomationSessionState.PAUSED : AutomationSessionState.READY;
        } else if (state != AutomationSessionState.STOPPED) {
            state = AutomationSessionState.INACTIVE;
        }
        return state;
    }

    private void invalidateIfStarted() {
        if (sessionStarted) {
            sessionStarted = false;
            inspectionPaused = false;
            sessionId = null;
            excludedPackages = Collections.emptySet();
            generation++;
        }
    }
}
