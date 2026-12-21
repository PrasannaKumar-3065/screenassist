package p.automation.nodes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Snapshot-owned metadata only. It never retains Android accessibility objects. */
public final class ScreenNode {
    public final String id, parentId, text, contentDescription, className, packageName;
    public final List<String> childIds, supportedActions;
    public final int windowId, left, top, right, bottom;
    public final boolean clickable, scrollable, editable, focused, enabled, redacted;
    public final String redactionReason;

    public ScreenNode(String id, String parentId, List<String> childIds, String text,
                      String contentDescription, String className, String packageName,
                      int windowId, int left, int top, int right, int bottom,
                      boolean clickable, boolean scrollable, boolean editable,
                      boolean focused, boolean enabled, boolean redacted,
                      String redactionReason, List<String> supportedActions) {
        this.id=id; this.parentId=parentId == null ? "" : parentId;
        this.childIds=Collections.unmodifiableList(new ArrayList<>(childIds));
        this.text=text == null ? "" : text; this.contentDescription=contentDescription == null ? "" : contentDescription;
        this.className=className == null ? "" : className; this.packageName=packageName == null ? "" : packageName;
        this.windowId=windowId; this.left=left; this.top=top; this.right=right; this.bottom=bottom;
        this.clickable=clickable; this.scrollable=scrollable; this.editable=editable;
        this.focused=focused; this.enabled=enabled; this.redacted=redacted;
        this.redactionReason=redactionReason == null ? "" : redactionReason;
        this.supportedActions=Collections.unmodifiableList(new ArrayList<>(supportedActions));
    }
}
