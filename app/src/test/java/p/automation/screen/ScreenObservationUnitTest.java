package p.automation.screen;

import org.junit.Test;
import java.util.*;
import p.automation.nodes.AccessibilityNodeMapper;
import p.automation.nodes.NodeTraversalLimits;
import p.automation.nodes.ScreenNode;
import p.automation.nodes.SensitiveContentRedactor;

import static org.junit.Assert.*;

public final class ScreenObservationUnitTest {
    @Test public void observationContainsOnlyActiveWindowAndRedactsContactsAndEditableValues() {
        ScreenSnapshot snapshot=new ScreenSnapshot("snapshot",1000,"session",7,"sample.app",1,100,100,"root",
                Arrays.asList(screenNode("one",1,"Hello user@example.com",false,""),screenNode("two",2,"other window",false,""),screenNode("three",1,"secret value",true,"editable field value omitted")),
                Collections.emptyList(),2,1,false,Collections.emptyList(),ScreenObservationStatus.OBSERVED);
        ScreenObservation observation=ScreenObservation.fromSnapshot(snapshot,"session",7,"sample.app","Sample",Collections.emptySet(),"own.app",1100);
        assertEquals(ScreenObservation.Status.OBSERVED,observation.status);
        String json=observation.toJson().toString();
        assertTrue(json.contains("[redacted email]"));assertFalse(json.contains("user@example.com"));
        assertFalse(json.contains("other window"));assertFalse(json.contains("secret value"));
        assertTrue(observation.serializedBytes()<=ScreenObservation.MAX_SERIALIZED_BYTES);
    }

    @Test public void sensitiveScreenStaleSnapshotAndExcludedAppAreBlocked() {
        ScreenSnapshot sensitive=new ScreenSnapshot("s",1000,"session",4,"sample.app",1,100,100,"root",
                Collections.singletonList(screenNode("one",1,"Enter your verification code",false,"sensitive field omitted")),
                Collections.emptyList(),1,1,false,Collections.emptyList(),ScreenObservationStatus.OBSERVED);
        assertEquals(ScreenObservation.Status.SENSITIVE_SCREEN_BLOCKED,ScreenObservation.fromSnapshot(sensitive,"session",4,"sample.app","Sample",Collections.emptySet(),"own",1001).status);
        assertEquals(ScreenObservation.Status.STALE,ScreenObservation.fromSnapshot(sensitive,"session",3,"sample.app","Sample",Collections.emptySet(),"own",1001).status);
        assertEquals(ScreenObservation.Status.DENIED,ScreenObservation.fromSnapshot(sensitive,"session",4,"sample.app","Sample",Collections.singleton("sample.app"),"own",1001).status);
        assertEquals(ScreenObservation.Status.STALE,ScreenObservation.fromSnapshot(sensitive,"session",4,"sample.app","Sample",Collections.emptySet(),"own",5000).status);
        ScreenSnapshot protectedContent=new ScreenSnapshot("protected",1000,"session",4,"sample.app",1,100,100,"root",Collections.emptyList(),Collections.emptyList(),0,0,false,Collections.emptyList(),ScreenObservationStatus.PROTECTED_CONTENT);
        assertEquals(ScreenObservation.Status.SENSITIVE_SCREEN_BLOCKED,ScreenObservation.fromSnapshot(protectedContent,"session",4,"sample.app","Sample",Collections.emptySet(),"own",1001).status);
    }

    @Test public void oversizedObservationDoesNotReturnPartialContent() {
        List<ScreenNode> nodes=new ArrayList<>();for(int i=0;i<300;i++)nodes.add(screenNode("n"+i,1,"word ".repeat(60),false,""));
        ScreenSnapshot large=new ScreenSnapshot("s",1000,"session",4,"sample.app",1,100,100,"root",nodes,
                Collections.emptyList(),10,0,false,Collections.emptyList(),ScreenObservationStatus.OBSERVED);
        ScreenObservation observation=ScreenObservation.fromSnapshot(large,"session",4,"sample.app","Sample",Collections.emptySet(),"own",1001);
        assertEquals(ScreenObservation.Status.OVERSIZED,observation.status);
        assertFalse(observation.toJson().has("nodes"));
    }

    private static ScreenNode screenNode(String id,int window,String text,boolean editable,String reason){return new ScreenNode(id,"",Collections.emptyList(),text,"","TextView","sample.app",window,0,0,1,1,false,false,editable,false,true,!reason.isEmpty(),reason,Collections.emptyList());}
    @Test public void emptyAndMissingTreesAreNotReportedAsAnEmptyScreen() {
        ScreenSnapshot missing=new ScreenInspector(NodeTraversalLimits.DEFAULT).inspect("s",1,0,0,
                Collections.emptyList(),Collections.emptyList());
        assertEquals(ScreenObservationStatus.NO_ACTIVE_WINDOW,missing.status);
        ScreenSnapshot unavailable=new ScreenInspector(NodeTraversalLimits.DEFAULT).inspect("s",1,10,20,
                Collections.singletonList(window(1,"pkg",null)),Collections.emptyList());
        assertEquals(ScreenObservationStatus.CONTENT_UNAVAILABLE,unavailable.status);
        assertTrue(unavailable.nodes.isEmpty());
    }

    @Test public void normalHierarchyHasStableLocalParentChildRelationships() {
        FakeNode root=node("root").child(node("child").child(node("leaf")));
        AccessibilityNodeMapper.Result result=mapper(10,10,100,1000).map(root);
        assertEquals(3,result.nodes.size());
        assertEquals("node-1",result.nodes.get(0).id);
        assertEquals(Collections.singletonList("node-2"),result.nodes.get(0).childIds);
        assertEquals("node-1",result.nodes.get(1).parentId);
        assertEquals("node-2",result.nodes.get(2).parentId);
        assertEquals(2,result.maxDepth);
    }

    @Test public void depthNodeAndTextLimitsAreReported() {
        FakeNode deep=node("a").child(node("b").child(node("c")));
        AccessibilityNodeMapper.Result depth=mapper(20,1,100,1000).map(deep);
        assertTrue(depth.truncated);assertTrue(depth.truncationReasons.contains("depth limit"));
        AccessibilityNodeMapper.Result nodes=mapper(2,20,100,1000).map(deep);
        assertEquals(2,nodes.nodes.size());assertTrue(nodes.truncationReasons.contains("node count limit"));
        FakeNode longText=node("abcdefgh");
        AccessibilityNodeMapper.Result text=mapper(4,4,3,5).map(longText);
        assertEquals("abc",text.nodes.get(0).text);assertTrue(text.truncated);
        assertTrue(text.truncationReasons.contains("aggregate/text limit"));
        AccessibilityNodeMapper.Result utf8=mapper(4,4,100,3).map(node("éé"));
        assertEquals("é",utf8.nodes.get(0).text);
    }

    @Test public void nullStaleAndRepeatedReferencesAreBounded() {
        FakeNode root=node("root"); FakeNode shared=node("shared");
        root.children.add(shared);root.children.add(shared);root.children.add(null);
        shared.failChildCount=true;
        AccessibilityNodeMapper.Result result=mapper(20,20,100,1000).map(root);
        assertTrue(result.nodes.size()<=2);
        assertTrue(result.truncated);
        assertTrue(result.truncationReasons.contains("repeated node reference")
                || result.truncationReasons.contains("stale or unavailable node"));
    }

    @Test public void passwordEditableAndCredentialContentIsRedacted() {
        SensitiveContentRedactor redactor=new SensitiveContentRedactor();
        SensitiveContentRedactor.Result password=redactor.redact(true,false,"never read","Password","EditText");
        SensitiveContentRedactor.Result editable=redactor.redact(false,true,"private value","description","TextField");
        SensitiveContentRedactor.Result otp=redactor.redact(false,false,"123456","One-time code","TextView");
        SensitiveContentRedactor.Result otpWithoutLabel=redactor.redact(false,false,"835102","","TextView");
        SensitiveContentRedactor.Result token=redactor.redact(false,false,"AIzaSyDUMMY_TOKEN_VALUE_1234567890abcdefgh","","TextView");
        SensitiveContentRedactor.Result card=redactor.redact(false,false,"4111 1111 1111 1111","","TextView");
        assertTrue(password.redacted);assertEquals("",password.text);
        assertTrue(editable.redacted);assertEquals("",editable.text);assertEquals("",editable.contentDescription);
        assertTrue(otp.redacted);assertEquals("",otp.text);
        assertTrue(otpWithoutLabel.redacted);assertEquals("",otpWithoutLabel.text);
        assertTrue(token.redacted);assertEquals("",token.text);
        assertTrue(card.redacted);assertEquals("",card.text);
        AccessibilityNodeMapper.Result mapped=mapper(10,10,100,1000).map(node("private").editable(true));
        assertEquals("",mapped.nodes.get(0).text);assertTrue(mapped.nodes.get(0).redacted);
    }

    @Test public void snapshotIsImmutableAndUsesDifferentIdsPerCapture() {
        ScreenSnapshot first=new ScreenInspector(NodeTraversalLimits.DEFAULT).inspect("session",9,100,200,
                Collections.singletonList(window(4,"sample.app",node("hello"))),Collections.emptyList());
        ScreenSnapshot second=new ScreenInspector(NodeTraversalLimits.DEFAULT).inspect("session",9,100,200,
                Collections.singletonList(window(4,"sample.app",node("hello"))),Collections.emptyList());
        assertEquals("session",first.sessionId);assertEquals(9,first.screenGeneration);
        assertNotEquals(first.snapshotId,second.snapshotId);
        assertEquals("w4-node-1",first.nodes.get(0).id);
        try { first.nodes.clear();fail("Snapshot node collection must be immutable"); }
        catch(UnsupportedOperationException expected) { }
        try { first.nodes.get(0).childIds.add("injected");fail("Children must be immutable"); }
        catch(UnsupportedOperationException expected) { }
    }

    @Test public void excludedPackageIsNotTraversedAndReportsAccessDenied() {
        FakeNode root=node("sensitive content");
        ScreenSnapshot snapshot=new ScreenInspector(NodeTraversalLimits.DEFAULT).inspect("s",1,10,10,
                Collections.singletonList(window(1,"private.app",root)),Collections.singletonList("private.app"));
        assertEquals(ScreenObservationStatus.ACCESS_DENIED,snapshot.status);
        assertTrue(snapshot.nodes.isEmpty());
    }

    @Test public void interruptedTraversalStopsBeforeReadingAnyNode() {
        Thread.currentThread().interrupt();
        try {
            AccessibilityNodeMapper.Result result=mapper(100,20,100,1000).map(node("must not be read"));
            assertTrue(result.nodes.isEmpty());
            assertTrue(result.truncationReasons.contains("inspection cancelled"));
        } finally { Thread.interrupted(); }
    }

    @Test public void configuredNodeLimitAppliesAcrossWindows() {
        NodeTraversalLimits limits=new NodeTraversalLimits(3,10,100,1000,5,20,1000);
        List<ScreenInspector.WindowRoot> windows=Arrays.asList(window(1,"a",node("one").child(node("two"))),
                window(2,"b",node("three").child(node("four"))));
        ScreenSnapshot snapshot=new ScreenInspector(limits).inspect("s",1,1,1,windows,Collections.emptyList());
        assertEquals(3,snapshot.nodeCount);assertTrue(snapshot.truncated);
        assertTrue(snapshot.truncationReasons.contains("node count limit"));
    }

    @Test public void snapshotStoreRejectsStaleOldSessionAndClearedSnapshots() {
        ScreenSnapshotStore store=new ScreenSnapshotStore();
        long generation=store.generation();
        ScreenSnapshot current=new ScreenSnapshot("one",1,"session-a",generation,"pkg",1,10,10,"",
                Collections.emptyList(),Collections.emptyList(),0,0,false,Collections.emptyList(),ScreenObservationStatus.CONTENT_UNAVAILABLE);
        assertTrue(store.publish(current,"session-a"));assertSame(current,store.current("session-a"));
        assertNull(store.current("session-b"));
        store.invalidate();
        assertNull(store.current("session-a"));
        assertFalse(store.publish(current,"session-a"));
        ScreenSnapshot next=new ScreenSnapshot("two",2,"session-b",store.generation(),"pkg",1,10,10,"",
                Collections.emptyList(),Collections.emptyList(),0,0,false,Collections.emptyList(),ScreenObservationStatus.CONTENT_UNAVAILABLE);
        assertTrue(store.publish(next,"session-b"));store.invalidate();
        assertNull(store.current("session-b"));
    }

    private static AccessibilityNodeMapper mapper(int nodes,int depth,int perNode,int aggregate) {
        return new AccessibilityNodeMapper(new NodeTraversalLimits(nodes,depth,perNode,aggregate,5,20,1000));
    }
    private static ScreenInspector.WindowRoot window(int id,String pkg,FakeNode root) {
        return new ScreenInspector.WindowRoot(id,pkg,true,true,0,0,100,100,root);
    }
    private static FakeNode node(String text){return new FakeNode(text);}
    private static final class FakeNode implements AccessibilityNodeMapper.NodeAccessor {
        final String text;final List<FakeNode> children=new ArrayList<>();boolean editable,password,failChildCount;
        FakeNode(String text){this.text=text;}
        FakeNode child(FakeNode child){children.add(child);return this;}
        FakeNode editable(boolean v){editable=v;return this;}
        public Object identityKey(){return this;} public CharSequence text(){return text;}
        public CharSequence contentDescription(){return "";} public CharSequence className(){return "TextView";}
        public CharSequence packageName(){return "sample.app";} public boolean password(){return password;}
        public boolean editable(){return editable;} public boolean clickable(){return false;} public boolean scrollable(){return false;}
        public boolean focused(){return false;} public boolean enabled(){return true;} public int windowId(){return 1;}
        public int left(){return 0;}public int top(){return 0;}public int right(){return 1;}public int bottom(){return 1;}
        public List<String> supportedActions(){return Collections.emptyList();}
        public int childCount(){if(failChildCount)throw new IllegalStateException("stale");return children.size();}
        public AccessibilityNodeMapper.NodeAccessor childAt(int index){return children.get(index);}
    }
}
