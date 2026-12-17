package p.documents;
import static org.junit.Assert.*;
import org.junit.Test;
import java.util.*;
import p.ai.GroundedAnswer;
public class RagUnitTest {
 @Test public void chunksPreserveHeadingsPagesAndOverlap(){String src="# Policy\n"+String.join(" ",Collections.nCopies(700,"paragraph"))+"\n[Page 4]\n## Limits\nmax 20 MB";List<ParagraphChunker.Chunk> c=new ParagraphChunker().chunk("doc",src);assertTrue(c.size()>1);assertEquals("Policy",c.get(0).section);assertTrue(c.stream().anyMatch(x->x.page==4&&x.section.equals("Limits")));assertTrue(c.get(0).end>c.get(1).start);}
 @Test public void emptyDocumentsDoNotCreateChunks(){assertTrue(new ParagraphChunker().chunk("d","  ").isEmpty());}
 @Test public void citationsRejectFabricatedIds(){Passage p=new Passage("real","doc","safe.md","Intro","evidence",0,0,0,8,1,1);GroundedAnswer a=GroundedAnswer.parse("{\"answer\":\"claim\",\"insufficient_evidence\":false,\"citations\":[\"fake\"]}",Collections.singletonList(p));assertTrue(a.insufficientEvidence);assertTrue(a.citations.isEmpty());}
 @Test public void citationsResolveOnlyTrustedPassages(){Passage p=new Passage("real","doc","safe.md","Intro","evidence",0,0,0,8,1,1);GroundedAnswer a=GroundedAnswer.parse("{\"answer\":\"claim\",\"insufficient_evidence\":false,\"citations\":[\"real\"]}",Collections.singletonList(p));assertFalse(a.insufficientEvidence);assertEquals("safe.md",a.citations.get(0).documentName);}
 @Test public void malformedModelOutputFailsClosed(){GroundedAnswer a=GroundedAnswer.parse("not json",Collections.emptyList());assertTrue(a.insufficientEvidence);assertTrue(a.answer.contains("validate"));}
}
