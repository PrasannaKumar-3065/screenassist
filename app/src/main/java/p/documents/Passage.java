package p.documents;

public final class Passage {
    public final String chunkId, documentId, documentName, section, text;
    public final int page, index, startOffset, endOffset, extractionVersion;
    public final double score;
    public Passage(String chunkId,String documentId,String documentName,String section,String text,int page,int index,int startOffset,int endOffset,int extractionVersion,double score){this.chunkId=chunkId;this.documentId=documentId;this.documentName=documentName;this.section=section;this.text=text;this.page=page;this.index=index;this.startOffset=startOffset;this.endOffset=endOffset;this.extractionVersion=extractionVersion;this.score=score;}
}
