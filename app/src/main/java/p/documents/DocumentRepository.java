package p.documents;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import p.ai.CancellationToken;

public final class DocumentRepository {
    public interface ProgressListener { void onBytesCopied(long bytes); }
    private final Context context;
    private final File root;
    private final File originals;
    private final File extracted;
    private final File staging;
    private final DocumentDatabase database;

    public DocumentRepository(Context context) {
        this.context = context.getApplicationContext();
        root = new File(this.context.getFilesDir(), "documents");
        originals = new File(root, "originals");
        extracted = new File(root, "text");
        staging = new File(root, "staging");
        originals.mkdirs(); extracted.mkdirs(); staging.mkdirs();
        database = new DocumentDatabase(this.context);
        recoverPendingDeletes();
        cleanStaging();
        cleanUntrackedFiles();
    }

    public synchronized DocumentRecord importDocument(InputStream input, String displayName, String declaredMime,
                                                       boolean replaceDuplicate, ProgressListener progress)
            throws DocumentException, DuplicateContentException {
        return importDocument(input, displayName, declaredMime, replaceDuplicate, new CancellationToken(), progress);
    }

    public synchronized DocumentRecord importDocument(InputStream input, String displayName, String declaredMime,
                                                       boolean replaceDuplicate, CancellationToken token,
                                                       ProgressListener progress)
            throws DocumentException, DuplicateContentException {
        if (token == null) throw new IllegalArgumentException("Cancellation token is required.");
        DocumentType type = DocumentType.validate(safeDisplayName(displayName), declaredMime);
        File staged = new File(staging, UUID.randomUUID() + ".part");
        String hash;
        long size;
        try {
            CopyResult copied = copyLimited(input, staged, token, progress);
            hash = copied.hash;
            size = copied.size;
            validateSignature(type, staged);
            checkCancelled(token);
        } catch (DocumentException e) {
            staged.delete();
            throw e;
        } catch (IOException e) {
            staged.delete();
            throw new DocumentException(DocumentException.Reason.IO, "Could not copy the selected document.", e);
        }

        DocumentRecord sameContent = database.findHash(hash);
        if (sameContent != null) {
            staged.delete();
            if (!replaceDuplicate) throw new DuplicateContentException(sameContent);
            database.updateName(sameContent.id, safeDisplayName(displayName), System.currentTimeMillis());
            return database.get(sameContent.id);
        }

        String id = UUID.randomUUID().toString();
        String originalRef = "originals/" + id + "." + type.extension;
        File destination = new File(root, originalRef);
        File textFile = new File(extracted, id + ".txt");
        TextExtraction result;
        try {
            checkCancelled(token);
            result = extract(type, staged);
        } catch (DocumentException e) {
            if (e.reason == DocumentException.Reason.TOO_LARGE || e.reason == DocumentException.Reason.CANCELLED) { staged.delete(); throw e; }
            result = new TextExtraction("", DocumentStatus.FAILED, 0, e.getMessage());
        } catch (Exception e) {
            result = new TextExtraction("", DocumentStatus.FAILED, 0, safeError(e));
        }
        try {
            checkCancelled(token);
            move(staged, destination);
            writeText(textFile, result.text);
            checkCancelled(token);
            DocumentRecord record = new DocumentRecord(id, safeDisplayName(displayName), type.canonicalMime,
                    size, System.currentTimeMillis(), result.status, result.pageCount,
                    originalRef, result.error, hash);
            database.insert(record, result.text);
            return record;
        } catch (Exception e) {
            destination.delete(); textFile.delete(); staged.delete();
            if (e instanceof DocumentException) throw (DocumentException) e;
            throw new DocumentException(DocumentException.Reason.IO, "Could not save this document. Try importing it again.", e);
        }
    }

    public synchronized List<DocumentRecord> listDocuments() { return database.list(); }
    public synchronized void close() { database.close(); }
    public synchronized DocumentRecord getDocument(String id) { return database.get(id); }
    public synchronized String getExtractedText(String id) { return database.text(id); }
    public synchronized File getOriginalFile(DocumentRecord record) { return safeOriginal(record.storageRef); }

    public synchronized DocumentRecord reindex(String id) throws DocumentException {
        DocumentRecord record = database.get(id);
        if (record == null) throw new DocumentException(DocumentException.Reason.INVALID, "Document no longer exists.");
        File original = safeOriginal(record.storageRef);
        if (!original.isFile()) throw new DocumentException(DocumentException.Reason.IO, "The stored original file is missing.");
        DocumentType type = DocumentType.validate(record.displayName, record.mimeType);
        try {
            TextExtraction result = extract(type, original);
            database.updateExtraction(id, result.status, result.pageCount, result.error, result.text);
            return database.get(id);
        } catch (Exception e) {
            database.updateExtraction(id, DocumentStatus.FAILED, 0, safeError(e), "");
            throw new DocumentException(DocumentException.Reason.INVALID, "Re-indexing failed: " + safeError(e), e);
        }
    }

    public synchronized void deleteDocument(String id) throws DocumentException {
        DocumentRecord record = database.get(id);
        if (record == null) return;
        database.markDeletePending(id);
        try {
            File original = safeOriginal(record.storageRef);
            File text = new File(extracted, id + ".txt");
            if (original.exists() && !original.delete()) throw new IOException("Could not delete the original file.");
            if (text.exists() && !text.delete()) throw new IOException("Could not delete extracted text.");
            database.finishDelete(id);
        } catch (Exception e) {
            throw new DocumentException(DocumentException.Reason.IO, "Deletion is pending and will be retried. " + safeError(e), e);
        }
    }

    public synchronized int deleteAll() throws DocumentException {
        List<DocumentRecord> records = new ArrayList<>(database.list());
        for (DocumentRecord pending : database.pendingDeletes()) {
            boolean alreadyIncluded = false;
            for (DocumentRecord record : records) if (record.id.equals(pending.id)) alreadyIncluded = true;
            if (!alreadyIncluded) records.add(pending);
        }
        for (DocumentRecord record : records) deleteDocument(record.id);
        return records.size();
    }

    private void recoverPendingDeletes() {
        for (DocumentRecord record : database.pendingDeletes()) {
            File original = safeOriginal(record.storageRef);
            File text = new File(extracted, record.id + ".txt");
            if (!original.exists() || original.delete()) {
                if (!text.exists() || text.delete()) database.finishDelete(record.id);
            }
        }
    }

    private void cleanStaging() {
        File[] files = staging.listFiles();
        long staleBefore = System.currentTimeMillis() - 24L * 60L * 60L * 1000L;
        if (files != null) for (File file : files) {
            if (file.lastModified() < staleBefore && !deleteRecursively(file))
                throw new IllegalStateException("Could not recover an abandoned import file.");
        }
    }

    private void cleanUntrackedFiles() {
        java.util.Set<String> references = database.storageReferences();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (String ref : references) {
            if (ref != null && ref.startsWith("originals/")) {
                int dot = ref.lastIndexOf('.');
                if (dot > "originals/".length()) ids.add(ref.substring("originals/".length(), dot));
            }
        }
        removeUntracked(originals, file -> references.contains("originals/" + file.getName()));
        removeUntracked(extracted, file -> file.getName().endsWith(".txt")
                && ids.contains(file.getName().substring(0, file.getName().length() - 4)));
    }

    private static void removeUntracked(File directory, java.util.function.Predicate<File> tracked) {
        File[] files = directory.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (!file.isFile() || !tracked.test(file)) {
                if (!deleteRecursively(file)) throw new IllegalStateException("Could not recover an untracked document file.");
            }
        }
    }

    private static boolean deleteRecursively(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) if (!deleteRecursively(child)) return false;
        return !file.exists() || file.delete();
    }

    private TextExtraction extract(DocumentType type, File file) throws Exception {
        if (type.pdf) return PdfTextExtractor.extract(context, file, DocumentLimits.MAX_TEXT_CHARS);
        String text = TextFileExtractor.extract(file.toPath());
        return new TextExtraction(text, DocumentStatus.READY, 1, null);
    }

    private static CopyResult copyLimited(InputStream input, File target, CancellationToken token, ProgressListener progress)
            throws IOException, DocumentException {
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        long total = 0;
        byte[] buffer = new byte[8192];
        checkCancelled(token);
        try (InputStream source = input; FileOutputStream output = new FileOutputStream(target)) {
            int count;
            while (true) {
                checkCancelled(token);
                count = source.read(buffer);
                if (count == -1) break;
                checkCancelled(token);
                total += count;
                if (total > DocumentLimits.MAX_FILE_BYTES) {
                    throw new DocumentException(DocumentException.Reason.TOO_LARGE, "Files are limited to 20 MiB.");
                }
                digest.update(buffer, 0, count);
                output.write(buffer, 0, count);
                if (progress != null) progress.onBytesCopied(total);
            }
        }
        if (total == 0) throw new DocumentException(DocumentException.Reason.EMPTY, "The selected file is empty.");
        checkCancelled(token);
        return new CopyResult(total, hex(digest.digest()));
    }

    private static void checkCancelled(CancellationToken token) throws DocumentException {
        if (token.isCancelled()) throw new DocumentException(DocumentException.Reason.CANCELLED,
                "Import cancelled. No document was saved.");
    }

    private static void validateSignature(DocumentType type, File file) throws IOException, DocumentException {
        if (!type.pdf) return;
        byte[] header = new byte[5];
        try (FileInputStream input = new FileInputStream(file)) {
            if (input.read(header) != header.length || header[0] != '%' || header[1] != 'P'
                    || header[2] != 'D' || header[3] != 'F' || header[4] != '-') {
                throw new DocumentException(DocumentException.Reason.INVALID, "The file is not a valid PDF.");
            }
        }
    }

    private File safeOriginal(String ref) {
        if (ref == null || !ref.matches("originals/[0-9a-fA-F-]{36}\\.(txt|md|pdf)")) {
            throw new IllegalArgumentException("Invalid internal document path.");
        }
        return new File(root, ref);
    }

    private static String safeDisplayName(String name) {
        String clean = name == null ? "document" : name.replace('\\', '/');
        int slash = clean.lastIndexOf('/');
        if (slash >= 0) clean = clean.substring(slash + 1);
        clean = clean.replaceAll("[\\p{Cntrl}]", "_").trim();
        if (clean.isEmpty() || clean.equals(".") || clean.equals("..")) return "document";
        return clean.length() > 160 ? clean.substring(0, 160) : clean;
    }

    private static void move(File from, File to) throws IOException {
        if (!from.renameTo(to)) Files.copy(from.toPath(), to.toPath());
        if (from.exists() && !from.delete()) throw new IOException("Could not clean up temporary import.");
    }

    private static void writeText(File file, String text) throws IOException {
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String safeError(Throwable e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? "The document could not be extracted." : message;
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    private static final class CopyResult {
        final long size; final String hash;
        CopyResult(long size, String hash) { this.size = size; this.hash = hash; }
    }
}
