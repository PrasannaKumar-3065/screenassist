package p.automation.screen;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class TargetWindowSelectorTest {
    private final TargetWindowSelector selector=new TargetWindowSelector();

    @Test public void selectsForegroundYoutubeAndNeverSelectsScreenAgentOverlay() {
        TargetWindowSelector.Candidate result=selector.select(Arrays.asList(
                new TargetWindowSelector.Candidate(20,"p.agent.automation.debug",false,true,true),
                new TargetWindowSelector.Candidate(19,"com.google.android.youtube",true,true,true)),
                "p.agent.automation.debug",Collections.emptySet(),"com.google.android.youtube",19);
        assertEquals("com.google.android.youtube",result.packageName);
    }

    @Test public void preferredTargetIsSelectedWhenOverlayIsOnTop() {
        TargetWindowSelector.Candidate result=selector.select(Arrays.asList(
                new TargetWindowSelector.Candidate(31,"p.agent.automation.debug",true,true,true),
                new TargetWindowSelector.Candidate(30,"com.google.android.gm",true,true,true)),
                "p.agent.automation.debug",Collections.emptySet(),"com.google.android.gm",30);
        assertEquals(30,result.windowId);
    }

    @Test public void packageExclusionsAndNonApplicationWindowsAreRespected() {
        TargetWindowSelector.Candidate result=selector.select(Arrays.asList(
                new TargetWindowSelector.Candidate(1,"com.android.systemui",false,true,true),
                new TargetWindowSelector.Candidate(2,"com.google.android.youtube",true,true,true)),
                "p.agent.automation.debug",Collections.singleton("com.google.android.youtube"),null,-1);
        assertNull(result);
    }

    @Test public void noEligibleWindowReturnsNull() {
        assertNull(selector.select(Collections.singletonList(
                new TargetWindowSelector.Candidate(1,"p.agent.automation.debug",true,true,true)),
                "p.agent.automation.debug",Collections.emptySet(),null,-1));
    }

    @Test public void inactivePreviousTargetDoesNotOverrideNewForegroundApplication() {
        TargetWindowSelector.Candidate result=selector.select(Arrays.asList(
                new TargetWindowSelector.Candidate(40,"com.google.android.youtube",true,false,false),
                new TargetWindowSelector.Candidate(41,"com.google.android.gm",true,true,true)),
                "p.agent.automation.debug",Collections.emptySet(),"com.google.android.youtube",40);
        assertEquals("com.google.android.gm",result.packageName);
    }

    @Test public void inactiveWindowsDoNotCountAsForegroundTargets() {
        assertNull(selector.select(Collections.singletonList(
                new TargetWindowSelector.Candidate(52,"com.google.android.maps",true,false,false)),
                "p.agent.automation.debug",Collections.emptySet(),null,-1));
    }
}
