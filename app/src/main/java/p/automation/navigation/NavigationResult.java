package p.automation.navigation;

/** Immutable outcome with only package identity metadata; no screen text is retained. */
public final class NavigationResult {
    public final NavigationStatus status;
    public final String message, packageName, applicationId, displayName;
    public final int windowId;
    public final long observedAtMillis;
    public final boolean current;
    public NavigationResult(NavigationStatus status, String message, String packageName,
                            String applicationId, String displayName, int windowId,
                            long observedAtMillis, boolean current) {
        this.status=status; this.message=message==null?"":message;
        this.packageName=packageName==null?"":packageName; this.applicationId=applicationId==null?"":applicationId;
        this.displayName=displayName==null?"":displayName; this.windowId=windowId;
        this.observedAtMillis=observedAtMillis; this.current=current;
    }
    public static NavigationResult simple(NavigationStatus status,String message) {
        return new NavigationResult(status,message,"","","",-1,0,false);
    }
}
