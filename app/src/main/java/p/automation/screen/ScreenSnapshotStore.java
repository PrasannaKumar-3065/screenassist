package p.automation.screen;

/** Process-memory-only, generation-checked snapshot holder. */
public final class ScreenSnapshotStore {
    private long generation;
    private ScreenSnapshot snapshot;

    public synchronized long generation() { return generation; }
    public synchronized ScreenSnapshot current(String sessionId) {
        return snapshot!=null && sessionId!=null && sessionId.equals(snapshot.sessionId)
                && snapshot.screenGeneration==generation ? snapshot : null;
    }
    public synchronized boolean publish(ScreenSnapshot value,String activeSessionId) {
        if(value==null || activeSessionId==null || !activeSessionId.equals(value.sessionId)
                || value.screenGeneration!=generation)return false;
        snapshot=value;return true;
    }
    public synchronized void invalidate() { generation++; snapshot=null; }
    public synchronized void clearWithoutGenerationChange() { snapshot=null; }
}
