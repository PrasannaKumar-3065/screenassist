package p.automation.screen;

import android.view.accessibility.AccessibilityEvent;

/** Keeps inspector rendering changes from invalidating the snapshot being displayed. */
public final class ScreenEventPolicy {
    private ScreenEventPolicy() {}

    public static boolean shouldInvalidateSnapshot(String observerPackage, String eventPackage,
                                                   int eventType) {
        if (observerPackage != null && observerPackage.equals(eventPackage)) return false;
        return eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
                || eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                || eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED;
    }
}
