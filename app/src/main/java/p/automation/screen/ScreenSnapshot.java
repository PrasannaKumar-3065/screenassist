package p.automation.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import p.automation.nodes.ScreenNode;

/** Immutable, process-memory-only view of an explicit inspection at one instant. */
public final class ScreenSnapshot {
    public final String snapshotId, sessionId, activePackage, activeWindowRootNodeId;
    public final long capturedAtMillis, screenGeneration;
    public final int activeWindowId, screenWidth, screenHeight, nodeCount, maxDepth, redactedNodeCount;
    public final List<ScreenNode> nodes;
    public final List<ScreenWindow> windows;
    public final boolean truncated;
    public final List<String> truncationReasons;
    public final ScreenObservationStatus status;

    public ScreenSnapshot(String snapshotId, long capturedAtMillis, String sessionId, long screenGeneration,
                         String activePackage, int activeWindowId, int screenWidth, int screenHeight,
                         String activeWindowRootNodeId, List<ScreenNode> nodes, List<ScreenWindow> windows,
                         int maxDepth, int redactedNodeCount, boolean truncated,
                         List<String> truncationReasons, ScreenObservationStatus status) {
        this.snapshotId=snapshotId; this.capturedAtMillis=capturedAtMillis; this.sessionId=sessionId;
        this.screenGeneration=screenGeneration; this.activePackage=activePackage == null ? "" : activePackage;
        this.activeWindowId=activeWindowId; this.screenWidth=screenWidth; this.screenHeight=screenHeight;
        this.activeWindowRootNodeId=activeWindowRootNodeId == null ? "" : activeWindowRootNodeId;
        this.nodes=Collections.unmodifiableList(new ArrayList<>(nodes));
        this.windows=Collections.unmodifiableList(new ArrayList<>(windows));
        this.nodeCount=nodes.size(); this.maxDepth=maxDepth; this.redactedNodeCount=redactedNodeCount;
        this.truncated=truncated; this.truncationReasons=Collections.unmodifiableList(new ArrayList<>(truncationReasons));
        this.status=truncated && status == ScreenObservationStatus.OBSERVED ? ScreenObservationStatus.TRUNCATED : status;
    }
}
