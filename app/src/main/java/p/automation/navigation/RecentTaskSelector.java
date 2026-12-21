package p.automation.navigation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure selector for task cards that were explicitly matched to one catalogue target. */
public final class RecentTaskSelector {
    public static final class Candidate {
        public final int windowId,left,top,right,bottom;
        public final String identity;
        public final boolean clickable;
        public Candidate(int windowId,int left,int top,int right,int bottom,String identity,boolean clickable){
            this.windowId=windowId;this.left=left;this.top=top;this.right=right;this.bottom=bottom;
            this.identity=identity==null?"":identity;this.clickable=clickable;
        }
        public String key(){return windowId+":"+left+":"+top+":"+right+":"+bottom+":"+identity;}
    }
    public static final class Decision {
        public final RecentAppsController.Selection selection;public final Candidate candidate;
        Decision(RecentAppsController.Selection selection,Candidate candidate){this.selection=selection;this.candidate=candidate;}
    }
    public Decision select(List<Candidate> candidates){
        Map<String,Candidate> unique=new LinkedHashMap<>();
        if(candidates!=null)for(Candidate c:candidates)if(c!=null&&c.clickable&&!c.identity.isEmpty())unique.put(c.key(),c);
        if(unique.isEmpty())return new Decision(RecentAppsController.Selection.MANUAL_SELECTION_REQUIRED,null);
        if(unique.size()!=1)return new Decision(RecentAppsController.Selection.MANUAL_SELECTION_REQUIRED,null);
        return new Decision(RecentAppsController.Selection.SELECTED,unique.values().iterator().next());
    }
    public boolean stillMatches(Candidate original,List<Candidate> current){
        if(original==null||current==null)return false;
        int matches=0;for(Candidate candidate:current)if(candidate!=null&&candidate.clickable&&original.key().equals(candidate.key()))matches++;
        return matches==1;
    }
}
