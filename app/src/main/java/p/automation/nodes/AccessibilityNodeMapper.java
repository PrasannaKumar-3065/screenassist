package p.automation.nodes;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Bounded adapter boundary. Implementations may wrap Android nodes only during this call. */
public final class AccessibilityNodeMapper {
    public interface NodeAccessor {
        Object identityKey();
        CharSequence text();
        CharSequence contentDescription();
        CharSequence className();
        CharSequence packageName();
        boolean password(); boolean editable(); boolean clickable(); boolean scrollable();
        boolean focused(); boolean enabled();
        default boolean visibleToUser() { return true; }
        int windowId(); int left(); int top(); int right(); int bottom();
        List<String> supportedActions();
        int childCount(); NodeAccessor childAt(int index);
        default void release() { }
    }
    public static final class Result {
        public final List<ScreenNode> nodes;
        public final int maxDepth, redactedNodeCount;
        public final boolean truncated;
        public final List<String> truncationReasons;
        Result(List<ScreenNode> nodes, int maxDepth, int redactedNodeCount,
               boolean truncated, List<String> reasons) {
            this.nodes=Collections.unmodifiableList(nodes); this.maxDepth=maxDepth;
            this.redactedNodeCount=redactedNodeCount; this.truncated=truncated;
            this.truncationReasons=Collections.unmodifiableList(reasons);
        }
    }

    private final NodeTraversalLimits limits;
    private final SensitiveContentRedactor redactor;
    public AccessibilityNodeMapper(NodeTraversalLimits limits) {
        this(limits, new SensitiveContentRedactor());
    }
    public AccessibilityNodeMapper(NodeTraversalLimits limits, SensitiveContentRedactor redactor) {
        this.limits=limits; this.redactor=redactor;
    }

    public Result map(NodeAccessor root) {
        ArrayList<ScreenNode> nodes=new ArrayList<>(); ArrayList<String> reasons=new ArrayList<>();
        if (root == null) return new Result(nodes, 0, 0, false, reasons);
        ArrayDeque<Frame> todo=new ArrayDeque<>(); int nextId=1; todo.push(new Frame(root, "", 0, "node-"+nextId++));
        Set<Object> seen=new HashSet<>(); int maxDepth=0, redacted=0, aggregate=0;
        java.util.Set<NodeAccessor> allocated=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        allocated.add(root);
        boolean truncated=false; long start=System.nanoTime();
        try { while (!todo.isEmpty()) {
            if (Thread.currentThread().isInterrupted()) { truncated=true; reasons.add("inspection cancelled"); break; }
            if ((System.nanoTime()-start)/1_000_000L >= limits.maxInspectionMillis) {
                truncated=true; reasons.add("inspection time limit"); break;
            }
            if (nodes.size() >= limits.maxNodes) { truncated=true; reasons.add("node count limit"); break; }
            Frame frame=todo.pop(); NodeAccessor source=frame.source;
            try {
                Object identity=source.identityKey();if(identity==null)identity=source;
                if (identity != null && !seen.add(identity)) { truncated=true; reasons.add("repeated node reference"); continue; }
                if(!source.visibleToUser())continue;
                String id=frame.id;
                String className=str(source.className());
                boolean editable=source.editable(); boolean password=source.password();
                CharSequence rawText=(editable || password) ? null : source.text();
                CharSequence rawDescription=(editable || password) ? null : source.contentDescription();
                SensitiveContentRedactor.Result safe=redactor.redact(password, editable, rawText, rawDescription, className);
                int remaining=Math.max(0, limits.maxAggregateTextBytes-aggregate);
                String text=capUtf8(safe.text, Math.min(limits.maxTextPerNode, remaining));
                remaining=Math.max(0, remaining-utf8Length(text));
                String description=capUtf8(safe.contentDescription, Math.min(limits.maxTextPerNode, remaining));
                if (text.length()<safe.text.length() || description.length()<safe.contentDescription.length()) {
                    truncated=true; addReason(reasons,"aggregate/text limit");
                }
                aggregate+=utf8Length(text)+utf8Length(description);
                if (safe.redacted) redacted++;
                ArrayList<NodeAccessor> children=new ArrayList<>();
                int childCount=0;
                try { childCount=source.childCount(); }
                catch(RuntimeException stale) { truncated=true;addReason(reasons,"stale or unavailable child"); }
                int count=Math.min(childCount, limits.maxChildrenPerNode);
                if (childCount>count) { truncated=true; addReason(reasons,"children per node limit"); }
                for (int i=0;i<count;i++) {
                    try { NodeAccessor child=source.childAt(i); if (child!=null) { children.add(child); allocated.add(child); } }
                    catch (RuntimeException stale) { truncated=true; addReason(reasons,"stale or unavailable child"); }
                }
                ArrayList<String> childIds=new ArrayList<>(); ArrayList<Frame> childFrames=new ArrayList<>();
                for (NodeAccessor child : children) {
                    String childId="node-"+nextId++;
                    childIds.add(childId); childFrames.add(new Frame(child,id,frame.depth+1,childId));
                }
                List<String> actions=source.supportedActions();
                nodes.add(new ScreenNode(id,frame.parentId,childIds,text,description,className,
                        str(source.packageName()),safeInt(source::windowId),safeInt(source::left),
                        safeInt(source::top),safeInt(source::right),safeInt(source::bottom),
                        safeBool(source::clickable),safeBool(source::scrollable),editable,
                        safeBool(source::focused),safeBool(source::enabled),safe.redacted,
                        safe.reason, actions == null ? Collections.emptyList() : actions));
                maxDepth=Math.max(maxDepth,frame.depth);
                if (frame.depth>=limits.maxDepth && !children.isEmpty()) {
                    truncated=true; addReason(reasons,"depth limit"); continue;
                }
                for (int i=childFrames.size()-1;i>=0;i--) todo.push(childFrames.get(i));
            } catch (RuntimeException staleNode) {
                truncated=true; addReason(reasons,"stale or unavailable node");
            }
        }} finally { for(NodeAccessor node:allocated) try { node.release(); } catch(RuntimeException ignored) { } }
        return new Result(nodes,maxDepth,redacted,truncated,reasons);
    }
    private static String capUtf8(String s,int maxBytes) {
        if(s==null || maxBytes<=0)return "";
        StringBuilder out=new StringBuilder();int bytes=0;
        for(int offset=0;offset<s.length();) {
            int cp=s.codePointAt(offset);String unit=new String(Character.toChars(cp));int length=utf8Length(unit);
            if(bytes+length>maxBytes)break;out.append(unit);bytes+=length;offset+=Character.charCount(cp);
        }
        return out.toString();
    }
    private static int utf8Length(String value){return value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;}
    private static String str(CharSequence s){return s==null?"":s.toString();}
    private static void addReason(List<String> list,String value){if(!list.contains(value))list.add(value);}
    private interface IntSupplier {int get();} private interface BoolSupplier {boolean get();}
    private static int safeInt(IntSupplier x){try{return x.get();}catch(RuntimeException e){return 0;}}
    private static boolean safeBool(BoolSupplier x){try{return x.get();}catch(RuntimeException e){return false;}}
    private static final class Frame {final NodeAccessor source;final String parentId;final int depth;final String id;Frame(NodeAccessor s,String p,int d,String id){source=s;parentId=p;depth=d;this.id=id;}}
}
