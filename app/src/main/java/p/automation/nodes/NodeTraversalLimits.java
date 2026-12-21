package p.automation.nodes;

/** Centralized conservative limits for one screen observation. */
public final class NodeTraversalLimits {
    public static final NodeTraversalLimits DEFAULT = new NodeTraversalLimits(300, 30, 300,
            24 * 1024, 5, 50, 2000);
    public final int maxNodes, maxDepth, maxTextPerNode, maxAggregateTextBytes,
            maxWindows, maxChildrenPerNode, maxInspectionMillis;

    public NodeTraversalLimits(int maxNodes, int maxDepth, int maxTextPerNode,
                               int maxAggregateTextBytes, int maxWindows,
                               int maxChildrenPerNode, int maxInspectionMillis) {
        if (maxNodes < 1 || maxDepth < 0 || maxTextPerNode < 0 || maxAggregateTextBytes < 0
                || maxWindows < 1 || maxChildrenPerNode < 0 || maxInspectionMillis < 1)
            throw new IllegalArgumentException("Traversal limits must be positive (depth and text may be zero).");
        this.maxNodes=maxNodes; this.maxDepth=maxDepth; this.maxTextPerNode=maxTextPerNode;
        this.maxAggregateTextBytes=maxAggregateTextBytes; this.maxWindows=maxWindows;
        this.maxChildrenPerNode=maxChildrenPerNode; this.maxInspectionMillis=maxInspectionMillis;
    }
}
