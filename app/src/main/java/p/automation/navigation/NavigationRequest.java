package p.automation.navigation;

/** A constrained request; application targets are catalogue IDs only. */
public final class NavigationRequest {
    public enum Type { LAUNCH_APP, OPEN_RECENTS, SWITCH_APP, HOME, BACK, CURRENT_APP }
    public final Type type;
    public final String applicationId;
    public NavigationRequest(Type type, String applicationId) {
        if (type == null) throw new IllegalArgumentException("Navigation type is required.");
        if ((type == Type.LAUNCH_APP || type == Type.SWITCH_APP)
                && (applicationId == null || !applicationId.matches("[a-z][a-z0-9]*(?:[.-][a-z0-9]+)*")))
            throw new IllegalArgumentException("A stable application catalogue ID is required.");
        if (type != Type.LAUNCH_APP && type != Type.SWITCH_APP && applicationId != null)
            throw new IllegalArgumentException("This navigation request does not accept an application ID.");
        this.type = type; this.applicationId = applicationId;
    }
    public static NavigationRequest of(Type type) { return new NavigationRequest(type, null); }
    public static NavigationRequest forApplication(Type type, String id) { return new NavigationRequest(type, id); }
}
