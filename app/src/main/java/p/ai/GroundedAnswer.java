package p.ai;
import java.util.*;
import org.json.*;
import p.documents.Passage;
public final class GroundedAnswer {
 public final String answer; public final boolean insufficientEvidence; public final List<Passage> citations;
 private GroundedAnswer(String a,boolean i,List<Passage> c){answer=a;insufficientEvidence=i;citations=c;}
 public static GroundedAnswer parse(String raw,List<Passage> supplied){try{JSONObject o=new JSONObject(raw);String a=o.getString("answer");boolean insufficient=o.getBoolean("insufficient_evidence");JSONArray ids=o.getJSONArray("citations");Map<String,Passage> allowed=new HashMap<>();for(Passage p:supplied)allowed.put(p.chunkId,p);ArrayList<Passage> valid=new ArrayList<>();Set<String> seen=new HashSet<>();for(int i=0;i<ids.length();i++){String id=ids.getString(i);Passage p=allowed.get(id);if(p==null)return new GroundedAnswer("Gemini returned an unverified citation. Please try again.",true,Collections.emptyList());if(seen.add(id))valid.add(p);}if(!insufficient&&valid.isEmpty())return new GroundedAnswer("I couldn't verify a source for that answer, so I can't present it as grounded in your documents.",true,Collections.emptyList());if(insufficient)return new GroundedAnswer(a.trim().isEmpty()?"I couldn't find enough information in your documents.":a,true,valid);return new GroundedAnswer(a,false,valid);}catch(Exception e){return new GroundedAnswer("I couldn't validate Gemini's response. Please try again.",true,Collections.emptyList());}}
}
