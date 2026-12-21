package p.automation.screen;

import android.view.accessibility.AccessibilityEvent;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ScreenEventPolicyTest {
    @Test public void inspectorUiEventsDoNotInvalidateItsDisplayedSnapshot() {
        assertFalse(ScreenEventPolicy.shouldInvalidateSnapshot("p.agent.automation.debug",
                "p.agent.automation.debug", AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED));
        assertFalse(ScreenEventPolicy.shouldInvalidateSnapshot("p.agent.automation.debug",
                "p.agent.automation.debug", AccessibilityEvent.TYPE_WINDOWS_CHANGED));
        assertFalse(ScreenEventPolicy.shouldInvalidateSnapshot("p.agent.automation.debug",
                "p.agent.automation.debug", AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED));
    }

    @Test public void relevantExternalScreenEventsInvalidateSnapshot() {
        assertTrue(ScreenEventPolicy.shouldInvalidateSnapshot("p.agent.automation.debug",
                "com.example.other", AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED));
        assertTrue(ScreenEventPolicy.shouldInvalidateSnapshot("p.agent.automation.debug",
                "com.example.other", AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED));
        assertFalse(ScreenEventPolicy.shouldInvalidateSnapshot("p.agent.automation.debug",
                "com.example.other", AccessibilityEvent.TYPE_VIEW_CLICKED));
    }

    @Test public void renderedInspectionStaysVisibleUntilClearedOrReplaced() {
        SnapshotDisplayState state=new SnapshotDisplayState();
        state.markDisplayed();
        assertTrue(state.shouldKeepVisibleWhenSnapshotInvalidates());
        state.beginInspection();
        assertFalse(state.shouldKeepVisibleWhenSnapshotInvalidates());
        state.markDisplayed();
        state.clear();
        assertFalse(state.shouldKeepVisibleWhenSnapshotInvalidates());
    }
}
