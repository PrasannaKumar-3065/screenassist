package p.documents;

import java.util.*;
import java.nio.charset.StandardCharsets;

public final class ParagraphChunker {
    public static final int CHUNK_WORDS=550, OVERLAP_WORDS=75, INDEX_VERSION=2, EXTRACTION_VERSION=1;
    public static final class Chunk { public final String id,section,text; public final int index,page,start,end; Chunk(String i,String s,String t,int n,int p,int a,int b){id=i;section=s;text=t;index=n;page=p;start=a;end=b;} }
    public List<Chunk> chunk(String documentId,String source){
        ArrayList<Chunk> out=new ArrayList<>(); if(source==null||source.trim().isEmpty()) return out;
        String[] lines=source.split("\\n",-1); String section=""; int page=0,offset=0,index=0; StringBuilder part=new StringBuilder(); int start=0,words=0;
        for(String line:lines){String trimmed=line.trim(); if(trimmed.matches("\\[Page \\d+\\]")){if(part.length()>0){index=emit(documentId,part.toString(),section,page,start,out,index);part.setLength(0);words=0;} page=Integer.parseInt(trimmed.replaceAll("[^0-9]","")); section=""; offset+=line.length()+1;start=offset;continue;}
            if(trimmed.matches("#{1,6}\\s+.+")){if(part.length()>0){index=emit(documentId,part.toString(),section,page,start,out,index);part.setLength(0);words=0;} section=trimmed.replaceFirst("^#+\\s+",""); if(part.length()==0){part.append(trimmed).append('\n');words=count(trimmed);start=offset;}}
            else if(!trimmed.isEmpty()){ if(part.length()>0 && words+count(trimmed)>CHUNK_WORDS){String previous=part.toString();index=emit(documentId,previous,section,page,start,out,index);String[] tokens=previous.trim().split("\\s+");String overlap=String.join(" ",Arrays.copyOfRange(tokens,Math.max(0,tokens.length-OVERLAP_WORDS),tokens.length));part.setLength(0);part.append(overlap).append('\n');words=count(overlap);start=Math.max(0,offset-overlap.length());} if(part.length()>0)part.append('\n');part.append(line).append('\n');words+=count(trimmed); }
            offset+=line.length()+1;
        }
        if(part.length()>0)emit(documentId,part.toString(),section,page,start,out,index); return out;
    }
    private static int emit(String doc,String text,String section,int page,int start,List<Chunk> out,int index){String clean=text.trim();if(!clean.isEmpty()){String seed=doc+":"+EXTRACTION_VERSION+":"+INDEX_VERSION+":"+index+":"+clean;String id=UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString();out.add(new Chunk(id,section,clean,index,page,start,start+text.length()));index++;}return index;}
    private static int count(String s){return s.trim().isEmpty()?0:s.trim().split("\\s+").length;}
}
