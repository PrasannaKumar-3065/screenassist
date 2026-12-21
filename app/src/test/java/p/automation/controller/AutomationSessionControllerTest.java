package p.automation.controller;

import org.junit.Test;
import java.util.Collections;
import java.util.LinkedHashSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class AutomationSessionControllerTest {
    @Test public void explicitStartIsRequiredAfterServiceConnection() {
        AutomationSessionController controller = new AutomationSessionController();
        assertEquals(AutomationSessionState.INACTIVE,
                controller.onServiceStatus(true, true, false));
        assertFalse(controller.isSessionStarted());
        assertEquals(AutomationSessionState.READY, controller.start(true, true));
        assertTrue(controller.isSessionStarted());
    }

    @Test public void serviceMustBeEnabledAndConnectedBeforeStart() {
        AutomationSessionController controller = new AutomationSessionController();
        assertEquals(AutomationSessionState.SERVICE_DISABLED, controller.start(false, false));
        assertEquals(AutomationSessionState.SERVICE_DISCONNECTED, controller.start(true, false));
        assertFalse(controller.isSessionStarted());
    }

    @Test public void stopImmediatelyInvalidatesSessionAndReconnectDoesNotRestartIt() {
        AutomationSessionController controller = new AutomationSessionController();
        controller.start(true, true);
        long activeGeneration = controller.getGeneration();
        assertEquals(AutomationSessionState.STOPPED, controller.stop());
        assertFalse(controller.isSessionStarted());
        assertTrue(controller.getGeneration() > activeGeneration);
        assertEquals(AutomationSessionState.STOPPED,
                controller.onServiceStatus(true, true, false));
        assertFalse(controller.isSessionStarted());
    }

    @Test public void interruptionOrDisconnectionInvalidatesTheSession() {
        AutomationSessionController controller = new AutomationSessionController();
        controller.start(true, true);
        long activeGeneration = controller.getGeneration();
        assertEquals(AutomationSessionState.SERVICE_DISCONNECTED,
                controller.onServiceStatus(true, true, true));
        assertFalse(controller.isSessionStarted());
        assertTrue(controller.getGeneration() > activeGeneration);
        assertEquals(AutomationSessionState.INACTIVE,
                controller.onServiceStatus(true, true, false));
        assertFalse(controller.isSessionStarted());
    }

    @Test public void notificationPermissionDoesNotParticipateInInAppStop() {
        AutomationSessionController controller = new AutomationSessionController();
        controller.start(true, true);
        // No notification capability is consulted by this controller; the in-app stop remains authoritative.
        assertEquals(AutomationSessionState.STOPPED, controller.stop());
        assertFalse(controller.isSessionStarted());
    }

    @Test public void sessionGetsFreshIdAndHonorsExplicitPackageExclusions() {
        AutomationSessionController controller=new AutomationSessionController();
        LinkedHashSet<String> excluded=new LinkedHashSet<>();excluded.add("com.example.private");
        assertEquals(AutomationSessionState.READY,controller.start(true,true,excluded));
        String first=controller.getSessionId();
        assertTrue(controller.isPackageExcluded("com.example.private"));
        assertFalse(controller.isPackageExcluded("com.example.other"));
        assertEquals(AutomationSessionState.STOPPED,controller.stop());
        assertEquals(null,controller.getSessionId());
        assertEquals(AutomationSessionState.READY,controller.start(true,true,Collections.emptySet()));
        assertFalse(first.equals(controller.getSessionId()));
        assertFalse(controller.isPackageExcluded("com.example.private"));
    }

    @Test public void failedSessionStartDoesNotRetainExclusions() {
        AutomationSessionController controller=new AutomationSessionController();
        controller.start(true,true,Collections.singleton("com.example.private"));
        assertEquals(AutomationSessionState.SERVICE_DISCONNECTED,
                controller.start(true,false,Collections.emptySet()));
        assertFalse(controller.isSessionStarted());assertEquals(null,controller.getSessionId());
        assertFalse(controller.isPackageExcluded("com.example.private"));
    }

    @Test public void pausingPreservesSessionAndResumeRestoresInspection() {
        AutomationSessionController controller=new AutomationSessionController();
        assertEquals(AutomationSessionState.READY,controller.start(true,true));
        String sessionId=controller.getSessionId();
        assertEquals(AutomationSessionState.PAUSED,controller.pauseInspection());
        assertTrue(controller.isSessionStarted());
        assertFalse(controller.canInspect());
        assertEquals(sessionId,controller.getSessionId());
        assertEquals(AutomationSessionState.READY,controller.resumeInspection());
        assertTrue(controller.canInspect());
    }

    @Test public void backgroundingDoesNotStopSessionAndDisconnectInvalidatesIt() {
        AutomationSessionController controller=new AutomationSessionController();
        controller.start(true,true);
        assertTrue(controller.isSessionStarted()); // Activity pause/stop has no controller transition.
        assertEquals(AutomationSessionState.SERVICE_DISCONNECTED,
                controller.onServiceStatus(true,false,false));
        assertFalse(controller.isSessionStarted());
        assertEquals(AutomationSessionState.INACTIVE,
                controller.onServiceStatus(true,true,false));
        assertFalse(controller.isSessionStarted());
    }
}
