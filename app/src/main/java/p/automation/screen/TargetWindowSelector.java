package p.automation.screen;

import java.util.List;
import java.util.Set;

/** Selects only eligible application windows; the observer's own overlay/activity is never a target. */
public final class TargetWindowSelector {
    public static final class Candidate {
        public final int windowId;
        public final String packageName;
        public final boolean applicationWindow, active, focused;
        public Candidate(int windowId,String packageName,boolean applicationWindow,boolean active,boolean focused) {
            this.windowId=windowId;this.packageName=packageName==null?"":packageName;
            this.applicationWindow=applicationWindow;this.active=active;this.focused=focused;
        }
    }

    public Candidate select(List<Candidate> windows,String observerPackage,Set<String> excluded,
                            String preferredPackage,int preferredWindowId) {
        if(windows==null)return null;
        Candidate preferred=null,active=null,focused=null;
        for(Candidate candidate:windows) {
            if(!eligible(candidate,observerPackage,excluded))continue;
            if(candidate.active && active==null)active=candidate;
            if(candidate.focused && focused==null)focused=candidate;
            if((candidate.active||candidate.focused) && preferredPackage!=null && !preferredPackage.isEmpty()
                    && preferredPackage.equals(candidate.packageName)) {
                if(preferredWindowId<0 || preferredWindowId==candidate.windowId)return candidate;
                if(preferred==null)preferred=candidate;
            }
        }
        return active!=null?active:focused!=null?focused:preferred;
    }

    private boolean eligible(Candidate candidate,String observerPackage,Set<String> excluded) {
        return candidate!=null && candidate.applicationWindow && !candidate.packageName.isEmpty()
                && (observerPackage==null || !observerPackage.equals(candidate.packageName))
                && (excluded==null || !excluded.contains(candidate.packageName));
    }
}
