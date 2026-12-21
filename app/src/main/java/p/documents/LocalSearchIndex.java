package p.documents;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import p.ai.CancellationToken;
import android.database.sqlite.SQLiteOpenHelper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** SQLite inverted index; avoids relying on optional platform FTS5 builds. */
public final class LocalSearchIndex {
    public interface Progress { void onProgress(int indexed,int total); }
    public static final class Config { public final double k1,b; public Config(double k1,double b){this.k1=k1;this.b=b;} public static Config defaults(){return new Config(1.2,0.75);} }
    private final DocumentDatabase helper; private final ParagraphChunker chunker=new ParagraphChunker(); private final Config config;
    public LocalSearchIndex(Context context){this(context,Config.defaults());}
    public LocalSearchIndex(Context context,Config config){helper=new DocumentDatabase(context.getApplicationContext());this.config=config;}
    public synchronized boolean index(DocumentRepository docs,String id,Progress progress){
        return index(docs,id,progress,null);
    }
    public synchronized boolean index(DocumentRepository docs,String id,Progress progress,CancellationToken token){
        checkCancelled(token);
        String text=docs.getExtractedText(id); DocumentRecord r=docs.getDocument(id); if(r==null||text==null||r.status!=DocumentStatus.READY)return false;
        String hash=sha(text); SQLiteDatabase db=helper.getWritableDatabase();
        try(Cursor c=db.rawQuery("SELECT source_hash,extraction_version,chunker_version FROM index_state WHERE document_id=?",new String[]{id})){
            if(c.moveToFirst()&&hash.equals(c.getString(0))&&c.getInt(1)==ParagraphChunker.EXTRACTION_VERSION&&c.getInt(2)==ParagraphChunker.INDEX_VERSION)return false;
        }
        List<ParagraphChunker.Chunk> chunks=chunker.chunk(id,text); db.beginTransaction();
        try{db.execSQL("DELETE FROM postings WHERE chunk_id IN (SELECT chunk_id FROM chunks WHERE document_id=?)",new Object[]{id});db.delete("chunks","document_id=?",new String[]{id});db.delete("index_state","document_id=?",new String[]{id});int n=0;
            for(ParagraphChunker.Chunk c:chunks){checkCancelled(token);List<String> tokens=tokenize(c.text);ContentValues v=new ContentValues();v.put("chunk_id",c.id);v.put("document_id",id);v.put("section",c.section);v.put("page",c.page);v.put("chunk_index",c.index);v.put("start_offset",c.start);v.put("end_offset",c.end);v.put("extraction_version",ParagraphChunker.EXTRACTION_VERSION);v.put("chunker_version",ParagraphChunker.INDEX_VERSION);v.put("text",c.text);v.put("token_length",tokens.size());db.insertOrThrow("chunks",null,v);
                Map<String,Integer> freq=new HashMap<>();for(String t:tokens)freq.put(t,freq.getOrDefault(t,0)+1);for(Map.Entry<String,Integer> e:freq.entrySet()){ContentValues p=new ContentValues();p.put("term",e.getKey());p.put("chunk_id",c.id);p.put("tf",e.getValue());db.insertOrThrow("postings",null,p);}n++;if(progress!=null)progress.onProgress(n,chunks.size());}
            checkCancelled(token);ContentValues s=new ContentValues();s.put("document_id",id);s.put("source_hash",hash);s.put("extraction_version",ParagraphChunker.EXTRACTION_VERSION);s.put("chunker_version",ParagraphChunker.INDEX_VERSION);s.put("chunk_count",chunks.size());db.insertOrThrow("index_state",null,s);db.setTransactionSuccessful();return true;
        }finally{db.endTransaction();}
    }
    private static void checkCancelled(CancellationToken token){if(token!=null&&token.isCancelled())throw new java.util.concurrent.CancellationException("Indexing cancelled.");}
    public synchronized List<Passage> search(String query,int topK,Set<String> selected){
        List<String> terms=new ArrayList<>(new LinkedHashSet<>(tokenize(query)));if(terms.isEmpty()||topK<=0||(selected!=null&&selected.isEmpty()))return Collections.emptyList();SQLiteDatabase db=helper.getReadableDatabase();
        StringBuilder where=new StringBuilder("(");List<String> args=new ArrayList<>();for(String term:terms){if(where.length()>1)where.append(" OR ");where.append("p.term=?");args.add(term);}where.append(')');if(selected!=null){where.append(" AND c.document_id IN (");boolean first=true;for(String id:selected){if(!first)where.append(',');first=false;where.append('?');args.add(id);}where.append(')');}
        ArrayList<Row> rows=new ArrayList<>();try(Cursor c=db.rawQuery("SELECT c.chunk_id,c.document_id,d.display_name,c.section,c.text,c.page,c.chunk_index,c.start_offset,c.end_offset,c.extraction_version,c.token_length,p.term,p.tf FROM chunks c JOIN documents d ON d.id=c.document_id JOIN postings p ON p.chunk_id=c.chunk_id WHERE "+where,args.toArray(new String[0]))){while(c.moveToNext())rows.add(new Row(c));}
        if(rows.isEmpty())return Collections.emptyList();int n;double avg;try(Cursor c=db.rawQuery("SELECT COUNT(*),COALESCE(AVG(token_length),1) FROM chunks",null)){c.moveToFirst();n=c.getInt(0);avg=Math.max(1,c.getDouble(1));}
        Map<String,Integer> df=new HashMap<>();try(Cursor c=db.rawQuery("SELECT term,COUNT(*) FROM postings WHERE term IN ("+marks(terms.size())+") GROUP BY term",terms.toArray(new String[0]))){while(c.moveToNext())df.put(c.getString(0),c.getInt(1));}
        Map<String,Double> scores=new HashMap<>();Map<String,Row> unique=new HashMap<>();for(Row r:rows){unique.put(r.id,r);int dft=df.getOrDefault(r.term,0);double idf=Math.log(1+(n-dft+0.5)/(dft+0.5));double denom=r.tf+config.k1*(1-config.b+config.b*r.len/avg);double score=idf*(r.tf*(config.k1+1))/denom;scores.put(r.id,scores.getOrDefault(r.id,0d)+score);}
        ArrayList<Passage> out=new ArrayList<>();for(Row r:unique.values()){double score=scores.getOrDefault(r.id,0d);if(score>0)out.add(r.toPassage(score));}out.sort((a,b)->Double.compare(b.score,a.score));if(out.size()>topK)return new ArrayList<>(out.subList(0,topK));return out;
    }
    public synchronized void delete(String id){SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();try{db.execSQL("DELETE FROM postings WHERE chunk_id IN (SELECT chunk_id FROM chunks WHERE document_id=?)",new Object[]{id});db.delete("chunks","document_id=?",new String[]{id});db.delete("index_state","document_id=?",new String[]{id});db.setTransactionSuccessful();}finally{db.endTransaction();}}
    public synchronized void close(){helper.close();}
    private static final Set<String> STOP_WORDS=new HashSet<>(Arrays.asList("a","an","and","are","as","at","be","by","for","from","has","have","how","i","in","is","it","of","on","or","that","the","this","to","was","were","what","when","where","which","who","why","with","you","your","user"));
    public static List<String> tokenize(String s){ArrayList<String> out=new ArrayList<>();if(s==null)return out;java.util.regex.Matcher m=java.util.regex.Pattern.compile("[\\p{L}\\p{N}]{2,}").matcher(s.toLowerCase(Locale.ROOT));while(m.find()){String t=m.group();if(!STOP_WORDS.contains(t))out.add(t);}return out;}
    private static String sha(String s){try{byte[] h=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();for(byte x:h)b.append(String.format(Locale.ROOT,"%02x",x&255));return b.toString();}catch(Exception e){throw new IllegalStateException(e);}}
    private static String marks(int n){StringJoiner j=new StringJoiner(",");for(int i=0;i<n;i++)j.add("?");return j.toString();}
    private static final class Row{String id,doc,name,section,text,term;int page,index,start,end,version,len,tf;Row(Cursor c){id=c.getString(0);doc=c.getString(1);name=c.getString(2);section=c.getString(3);text=c.getString(4);page=c.getInt(5);index=c.getInt(6);start=c.getInt(7);end=c.getInt(8);version=c.getInt(9);len=c.getInt(10);term=c.getString(11);tf=c.getInt(12);}Passage toPassage(double score){return new Passage(id,doc,name,section,text,page,index,start,end,version,score);}}
}
