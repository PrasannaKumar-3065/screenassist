package p.automation.screen;

/** Tracks the inspector's visible presentation separately from the live snapshot cache. */
public final class SnapshotDisplayState {
    private boolean hasDisplayedSnapshot;

    public void beginInspection() { hasDisplayedSnapshot = false; }
    public void markDisplayed() { hasDisplayedSnapshot = true; }
    public void clear() { hasDisplayedSnapshot = false; }
    public boolean shouldKeepVisibleWhenSnapshotInvalidates() { return hasDisplayedSnapshot; }
}
