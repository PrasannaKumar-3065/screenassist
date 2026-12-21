package p.automation.screen;

/** Immutable metadata for a window included in one snapshot. */
public final class ScreenWindow {
    public final int windowId;
    public final String packageName;
    public final boolean active;
    public final boolean focused;
    public final int left, top, right, bottom;
    public final String rootNodeId;

    public ScreenWindow(int windowId, String packageName, boolean active, boolean focused,
                        int left, int top, int right, int bottom, String rootNodeId) {
        this.windowId = windowId;
        this.packageName = packageName == null ? "" : packageName;
        this.active = active;
        this.focused = focused;
        this.left = left; this.top = top; this.right = right; this.bottom = bottom;
        this.rootNodeId = rootNodeId == null ? "" : rootNodeId;
    }
}
