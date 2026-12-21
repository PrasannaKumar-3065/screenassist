package p.automation.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import p.automation.nodes.AccessibilityNodeMapper;
import p.automation.nodes.NodeTraversalLimits;

/** Turns one explicitly requested active-window tree into an immutable local snapshot. */
public final class ScreenInspector {
    public static final class WindowRoot {
        public final int id, left, top, right, bottom;
        public final String packageName;
        public final boolean active, focused;
        public final AccessibilityNodeMapper.NodeAccessor root;
        public WindowRoot(int id,String packageName,boolean active,boolean focused,
                          int left,int top,int right,int bottom,
                          AccessibilityNodeMapper.NodeAccessor root) {
            this.id=id;this.packageName=packageName==null?"":packageName;this.active=active;this.focused=focused;
            this.left=left;this.top=top;this.right=right;this.bottom=bottom;this.root=root;
        }
    }
    private final NodeTraversalLimits limits;
    public ScreenInspector(NodeTraversalLimits limits){this.limits=limits;}

    public ScreenSnapshot inspect(String sessionId,long generation,int screenWidth,int screenHeight,
                                  List<WindowRoot> available,List<String> excludedPackages) {
        ArrayList<ScreenWindow> windows=new ArrayList<>(); ArrayList<p.automation.nodes.ScreenNode> all=new ArrayList<>();
        ArrayList<String> reasons=new ArrayList<>(); String activePackage="", activeRoot="";
        int activeId=-1, maxDepth=0, redacted=0; boolean truncated=false;
        if (available==null || available.isEmpty()) return snapshot(sessionId,generation,"",-1,screenWidth,screenHeight,"",all,windows,0,0,false,reasons,ScreenObservationStatus.NO_ACTIVE_WINDOW);
        List<String> excluded=excludedPackages==null?Collections.emptyList():excludedPackages;
        int count=Math.min(available.size(),limits.maxWindows);
        if(available.size()>count){truncated=true;reasons.add("window count limit");}
        long snapshotStart=System.nanoTime();
        for(int i=0;i<count;i++) {
            long elapsed=(System.nanoTime()-snapshotStart)/1_000_000L;
            int timeLeft=(int)Math.max(0,limits.maxInspectionMillis-elapsed);
            if(timeLeft<=0){truncated=true;if(!reasons.contains("inspection time limit"))reasons.add("inspection time limit");break;}
            WindowRoot w=available.get(i);
            if(w==null)continue;
            boolean isActive=w.active || (i==0 && activeId<0);
            if(isActive){activePackage=w.packageName;activeId=w.id;}
            if(excluded.contains(w.packageName)) {
                if(isActive)return snapshot(sessionId,generation,activePackage,activeId,screenWidth,screenHeight,"",all,windows,0,0,false,reasons,ScreenObservationStatus.ACCESS_DENIED);
                continue;
            }
            if(w.root==null)continue;
            int usedText=0; for(p.automation.nodes.ScreenNode existing:all)
                usedText+=utf8Length(existing.text)+utf8Length(existing.contentDescription);
            int remainingNodes=Math.max(1,limits.maxNodes-all.size());
            int remainingText=Math.max(0,limits.maxAggregateTextBytes-usedText);
            NodeTraversalLimits windowLimits=new NodeTraversalLimits(remainingNodes,limits.maxDepth,
                    limits.maxTextPerNode,remainingText,1,limits.maxChildrenPerNode,timeLeft);
            AccessibilityNodeMapper.Result result=new AccessibilityNodeMapper(windowLimits).map(w.root);
            String rootId=result.nodes.isEmpty()?"":result.nodes.get(0).id;
            if(isActive)activeRoot=rootId;
            for(p.automation.nodes.ScreenNode node:result.nodes) {
                String prefix="w"+w.id+"-";
                String id=prefix+node.id;
                ArrayList<String> childIds=new ArrayList<>(); for(String child:node.childIds)childIds.add(prefix+child);
                String parent=node.parentId.isEmpty()?"":prefix+node.parentId;
                int left=clamp(node.left,screenWidth), top=clamp(node.top,screenHeight);
                int right=Math.max(left,clamp(node.right,screenWidth)), bottom=Math.max(top,clamp(node.bottom,screenHeight));
                all.add(new p.automation.nodes.ScreenNode(id,parent,childIds,node.text,node.contentDescription,
                        node.className,node.packageName,w.id,left,top,right,bottom,
                        node.clickable,node.scrollable,node.editable,node.focused,node.enabled,node.redacted,
                        node.redactionReason,node.supportedActions));
            }
            int wl=clamp(w.left,screenWidth),wt=clamp(w.top,screenHeight);
            int wr=Math.max(wl,clamp(w.right,screenWidth)),wb=Math.max(wt,clamp(w.bottom,screenHeight));
            windows.add(new ScreenWindow(w.id,w.packageName,isActive,w.focused,wl,wt,wr,wb,
                    rootId.isEmpty()?"":"w"+w.id+"-"+rootId));
            maxDepth=Math.max(maxDepth,result.maxDepth);redacted+=result.redactedNodeCount;
            if(result.truncated){truncated=true;for(String reason:result.truncationReasons)if(!reasons.contains(reason))reasons.add(reason);}
            if(all.size()>=limits.maxNodes) { truncated=true;if(!reasons.contains("node count limit"))reasons.add("node count limit");break; }
        }
        ScreenObservationStatus status=truncated?ScreenObservationStatus.TRUNCATED:
                all.isEmpty()?ScreenObservationStatus.CONTENT_UNAVAILABLE:ScreenObservationStatus.OBSERVED;
        return snapshot(sessionId,generation,activePackage,activeId,screenWidth,screenHeight,activeRoot,
                all,windows,maxDepth,redacted,truncated,reasons,status);
    }
    private static ScreenSnapshot snapshot(String session,long generation,String pkg,int id,int width,int height,
                                           String root,List<p.automation.nodes.ScreenNode> nodes,List<ScreenWindow> windows,
                                           int depth,int redacted,boolean truncated,List<String> reasons,
                                           ScreenObservationStatus status) {
        return new ScreenSnapshot(UUID.randomUUID().toString(),System.currentTimeMillis(),session,generation,pkg,id,
                width,height,root,nodes,windows,depth,redacted,truncated,reasons,status);
    }
    private static int utf8Length(String value){return value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;}
    private static int clamp(int value,int max){return Math.max(0,max<=0?Math.max(0,value):Math.min(value,max));}
}
