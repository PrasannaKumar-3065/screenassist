package p.automation.navigation;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class RecentTaskSelectorTest {
    private RecentTaskSelector.Candidate card(int window,int x,String id){return new RecentTaskSelector.Candidate(window,x,10,x+200,300,id,true);}
    @Test public void oneExactClickableCardCanBeSelectedAndRevalidated(){
        RecentTaskSelector selector=new RecentTaskSelector();RecentTaskSelector.Candidate exact=card(8,10,"task-card");
        RecentTaskSelector.Decision decision=selector.select(Collections.singletonList(exact));
        assertEquals(RecentAppsController.Selection.SELECTED,decision.selection);assertTrue(selector.stillMatches(exact,Collections.singletonList(card(8,10,"task-card"))));
    }
    @Test public void duplicateOrMissingCardRequiresManualSelection(){
        RecentTaskSelector selector=new RecentTaskSelector();
        assertEquals(RecentAppsController.Selection.MANUAL_SELECTION_REQUIRED,selector.select(Arrays.asList(card(8,10,"one"),card(8,250,"two"))).selection);
        assertEquals(RecentAppsController.Selection.MANUAL_SELECTION_REQUIRED,selector.select(Collections.emptyList()).selection);
        assertFalse(selector.stillMatches(card(8,10,"old"),Collections.singletonList(card(8,10,"new"))));
    }
    @Test public void nonClickableOrStaleCardsAreRejected(){
        RecentTaskSelector selector=new RecentTaskSelector();RecentTaskSelector.Candidate noClick=new RecentTaskSelector.Candidate(2,0,0,5,5,"x",false);
        assertEquals(RecentAppsController.Selection.MANUAL_SELECTION_REQUIRED,selector.select(Collections.singletonList(noClick)).selection);
    }
}
