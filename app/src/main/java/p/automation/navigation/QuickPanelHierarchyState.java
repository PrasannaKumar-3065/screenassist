package p.automation.navigation;

/** Display state only; a new inspection always starts collapsed. */
public final class QuickPanelHierarchyState {
    private boolean expanded;
    public boolean isExpanded(){return expanded;}
    public boolean toggle(){expanded=!expanded;return expanded;}
    public void collapse(){expanded=false;}
}
