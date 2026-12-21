package p.automation.navigation;

import org.junit.Test;
import static org.junit.Assert.*;

public class QuickPanelHierarchyStateTest {
    @Test public void hierarchyStartsCollapsedExpandsOnTapAndNewSnapshotCollapses(){
        QuickPanelHierarchyState state=new QuickPanelHierarchyState();
        assertFalse(state.isExpanded());assertTrue(state.toggle());assertTrue(state.isExpanded());
        state.collapse();assertFalse(state.isExpanded());
    }
}
