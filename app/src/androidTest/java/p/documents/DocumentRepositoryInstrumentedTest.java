package p.documents;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import p.ai.LlmClient;
import p.ai.RagService;
import p.ai.GroundedAnswer;
import p.memory.MemoryRepository;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public final class DocumentRepositoryInstrumentedTest {
    private Context context;
    private DocumentRepository repository;
    private LocalSearchIndex index;
    private MemoryRepository memories;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        repository = new DocumentRepository(context);
        index = new LocalSearchIndex(context);
        repository.deleteAll();
        memories = new MemoryRepository(context);
        memories.clearAll();
    }

    @After public void tearDown() throws Exception { repository.deleteAll(); memories.clearAll(); }

    @Test public void importsTxtAndPersistsAcrossRepositoryRestart() throws Exception {
        DocumentRecord record = importAsset("sample.txt", "notes.txt", "text/plain");
        assertEquals(record.extractionError, DocumentStatus.READY, record.status);
        assertTrue(repository.getExtractedText(record.id).contains("café"));
        assertTrue(repository.getOriginalFile(record).isFile());

        repository = new DocumentRepository(context);
        DocumentRecord restored = repository.getDocument(record.id);
        assertNotNull(restored);
        assertEquals("notes.txt", restored.displayName);
        assertTrue(repository.getExtractedText(record.id).contains("café"));
    }

    @Test public void importsMarkdownWithHeadings() throws Exception {
        DocumentRecord record = importAsset("sample.md", "notes.md", "text/markdown");
        assertEquals(DocumentStatus.READY, record.status);
        assertTrue(repository.getExtractedText(record.id).contains("## Eligibility"));
    }

    @Test public void extractsTextPdfWithPageCount() throws Exception {
        DocumentRecord record = importAsset("sample.pdf", "report.pdf", "application/pdf");
        assertEquals(record.extractionError, DocumentStatus.READY, record.status);
        assertEquals(1, record.pageCount);
        assertTrue(repository.getExtractedText(record.id).contains("[Page 1]"));
        assertTrue(repository.getExtractedText(record.id).contains("ScreenAgent text PDF fixture"));
    }

    @Test public void labelsScannedPdfForDeferredOcr() throws Exception {
        DocumentRecord record = importAsset("scanned-no-text.pdf", "scan.pdf", "application/pdf");
        assertEquals(repository.getExtractedText(record.id), DocumentStatus.NEEDS_OCR, record.status);
        assertTrue(record.extractionError.contains("OCR"));
        assertEquals("", repository.getExtractedText(record.id));
    }

    @Test public void keepsSameFilenameFilesWithoutOverwriting() throws Exception {
        DocumentRecord first = repository.importDocument(bytes("first document"), "same.txt", "text/plain", false, null);
        DocumentRecord second = repository.importDocument(bytes("second document"), "same.txt", "text/plain", false, null);
        assertNotEquals(first.id, second.id);
        assertEquals("first document", repository.getExtractedText(first.id));
        assertEquals("second document", repository.getExtractedText(second.id));
    }

    @Test public void duplicateContentOffersReplaceOrSkipWithoutDuplicating() throws Exception {
        DocumentRecord first = repository.importDocument(bytes("same content"), "first.txt", "text/plain", false, null);
        try {
            repository.importDocument(bytes("same content"), "renamed.txt", "text/plain", false, null);
            fail("Expected duplicate-content result");
        } catch (DuplicateContentException duplicate) {
            assertEquals(first.id, duplicate.existing.id);
        }
        DocumentRecord replaced = repository.importDocument(bytes("same content"), "renamed.txt", "text/plain", true, null);
        assertEquals(first.id, replaced.id);
        assertEquals("renamed.txt", replaced.displayName);
        assertEquals(1, repository.listDocuments().size());
    }

    @Test public void rejectsUnsupportedEmptyAndOversizedFiles() throws Exception {
        expectReason("book.docx", "application/octet-stream", bytes("not supported"), DocumentException.Reason.UNSUPPORTED);
        expectReason("empty.txt", "text/plain", bytes(""), DocumentException.Reason.EMPTY);
        InputStream tooLarge = new InputStream() {
            long remaining = DocumentLimits.MAX_FILE_BYTES + 1;
            @Override public int read() { if (remaining-- > 0) return 'x'; return -1; }
            @Override public int read(byte[] buffer, int offset, int length) {
                if (remaining <= 0) return -1;
                int count = (int) Math.min(remaining, length);
                java.util.Arrays.fill(buffer, offset, offset + count, (byte) 'x');
                remaining -= count;
                return count;
            }
        };
        expectReason("large.txt", "text/plain", tooLarge, DocumentException.Reason.TOO_LARGE);
        assertTrue(repository.listDocuments().isEmpty());
    }

    @Test public void corruptedPdfIsRetainedWithExtractionFailure() throws Exception {
        DocumentRecord record = importAsset("corrupt.pdf", "corrupt.pdf", "application/pdf");
        assertEquals(DocumentStatus.FAILED, record.status);
        assertNotNull(record.extractionError);
        assertTrue(repository.getOriginalFile(record).isFile());
    }

    @Test public void individualAndDeleteAllRemoveFilesTextAndRows() throws Exception {
        DocumentRecord first = importAsset("sample.txt", "one.txt", "text/plain");
        DocumentRecord second = importAsset("sample.md", "two.md", "text/markdown");
        java.io.File original = repository.getOriginalFile(first);
        java.io.File extracted = new java.io.File(context.getFilesDir(), "documents/text/" + first.id + ".txt");
        repository.deleteDocument(first.id);
        assertFalse(original.exists());
        assertFalse(extracted.exists());
        assertNull(repository.getDocument(first.id));
        assertNull(repository.getExtractedText(first.id));
        assertNotNull(repository.getDocument(second.id));
        assertEquals(1, repository.deleteAll());
        assertTrue(repository.listDocuments().isEmpty());
        assertNull(repository.getExtractedText(second.id));
    }

    @Test public void lexicalIndexRanksFiltersAndDeletesIncrementally() throws Exception {
        DocumentRecord a=repository.importDocument(bytes("orchid survey contains violet petals and garden soil"),"flowers.txt","text/plain",false,null);
        DocumentRecord b=repository.importDocument(bytes("orbit telemetry measures satellite signal and radio noise"),"space.txt","text/plain",false,null);
        assertTrue(index.index(repository,a.id,null));assertTrue(index.index(repository,b.id,null));
        assertFalse(index.index(repository,a.id,null));
        List<Passage> found=index.search("violet petals garden",5,null);assertEquals(a.id,found.get(0).documentId);assertEquals("flowers.txt",found.get(0).documentName);
        assertTrue(index.search("violet",5,java.util.Collections.singleton(b.id)).isEmpty());
        assertTrue(index.search("no term anywhere",5,null).isEmpty());
        index.delete(a.id);assertTrue(index.search("violet",5,null).isEmpty());
        assertEquals(0,indexRows("chunks",a.id));assertEquals(0,indexRows("postings",a.id));
    }

    @Test public void deterministicTwentyQuestionRetrievalEvaluation() throws Exception {
        List<String[]> corpus=new java.util.ArrayList<>();try(InputStream in=InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("rag-eval-v1.csv")){String csv=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);for(String line:csv.split("\\R")){if(line.matches("q\\d{2},.*"))corpus.add(line.split(",",5));}}
        List<DocumentRecord> records=new java.util.ArrayList<>();for(String[] row:corpus){records.add(repository.importDocument(bytes("Field report: "+row[4]+". Detailed observations are archived."),row[2],"text/plain",false,null));}
        for(DocumentRecord r:records)index.index(repository,r.id,null);
        double reciprocal=0;int hits=0;
        for(String[] row:corpus){List<Passage> results=index.search(row[1],5,null);int rank=0;String actual="unretrieved";for(int j=0;j<results.size();j++){Passage p=results.get(j);if(p.documentName.equals(row[2])&&p.index==Integer.parseInt(row[3])&&p.text.contains(row[4])){rank=j+1;actual=p.chunkId;break;}}if(rank>0){hits++;reciprocal+=1.0/rank;}System.out.println("RAG_EVAL "+row[0]+" rank="+rank+" expected="+row[2]+"#"+row[3]+" actualChunk="+actual);}
        double recall=(double)hits/corpus.size(),mrr=reciprocal/corpus.size();System.out.println("RAG_EVAL_SUMMARY recallAt5="+recall+" mrr="+mrr+" failures="+(corpus.size()-hits));assertEquals(20,corpus.size());assertEquals(1.0,recall,0.0001);assertEquals(1.0,mrr,0.0001);
    }

    @Test public void mockGroundedWorkflowIncludesCitationRejectsMissingAndDeletedEvidence() throws Exception {
        DocumentRecord support=repository.importDocument(bytes("The archive access code is ORCHID-742."),"access-notes.txt","text/plain",false,null);
        index.index(repository,support.id,null);
        assertTrue(indexRows("chunks",support.id)>0);assertTrue(indexPostingRows(support.id)>0);
        final int[] calls={0};LlmClient mock=(prompt,key,model)->{calls[0]++;java.util.regex.Matcher m=java.util.regex.Pattern.compile("<excerpt id=\\\"([^\\\"]+)\\\">").matcher(prompt);assertTrue(m.find());return "{\"answer\":\"The archive code is ORCHID-742.\",\"insufficient_evidence\":false,\"citations\":[\""+m.group(1)+"\"],\"memory_ids\":[]}";};
        RagService rag=new RagService(context,mock);GroundedAnswer answer=rag.ask("What is the archive access code?","unused","mock");assertFalse(answer.answer,answer.insufficientEvidence);assertEquals("access-notes.txt",answer.citations.get(0).documentName);assertTrue(answer.citations.get(0).text.contains("ORCHID-742"));
        GroundedAnswer absent=rag.ask("What is the user's favorite comet?","unused","mock");assertTrue(absent.insufficientEvidence);assertEquals(1,calls[0]);
        repository.deleteDocument(support.id);assertEquals(0,indexRows("chunks",support.id));assertEquals(0,indexPostingRows(support.id));assertEquals(0,indexRows("postings",support.id));GroundedAnswer afterDelete=rag.ask("What is the archive access code?","unused","mock");assertTrue(afterDelete.insufficientEvidence);assertEquals(1,calls[0]);
    }

    private int indexRows(String table,String documentId){android.database.sqlite.SQLiteDatabase db=context.openOrCreateDatabase("documents.db",0,null);String sql=table.equals("chunks")?"SELECT COUNT(*) FROM chunks WHERE document_id=?":"SELECT COUNT(*) FROM postings WHERE chunk_id NOT IN (SELECT chunk_id FROM chunks)";try(android.database.Cursor c=db.rawQuery(sql,table.equals("chunks")?new String[]{documentId}:null)){c.moveToFirst();return c.getInt(0);}}
    private int indexPostingRows(String id){android.database.sqlite.SQLiteDatabase db=context.openOrCreateDatabase("documents.db",0,null);try(android.database.Cursor c=db.rawQuery("SELECT COUNT(*) FROM postings p JOIN chunks c ON c.chunk_id=p.chunk_id WHERE c.document_id=?",new String[]{id})){c.moveToFirst();return c.getInt(0);}}

    private DocumentRecord importAsset(String asset, String displayName, String mime) throws Exception {
        try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("document-fixtures/" + asset)) {
            return repository.importDocument(input, displayName, mime, false, null);
        }
    }

    private void expectReason(String name, String mime, InputStream input, DocumentException.Reason reason) throws Exception {
        try {
            repository.importDocument(input, name, mime, false, null);
            fail("Expected " + reason);
        } catch (DocumentException e) {
            assertEquals(reason, e.reason);
        }
    }

    private static InputStream bytes(String text) {
        return new ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
