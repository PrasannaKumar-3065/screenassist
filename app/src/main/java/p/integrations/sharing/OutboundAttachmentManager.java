package p.integrations.sharing;

import android.content.Context;
import android.net.Uri;

import androidx.core.content.FileProvider;

import p.documents.DocumentRecord;
import p.documents.DocumentRepository;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import android.util.Base64;

/** Stages only repository-resolved originals under a narrowly exposed cache directory. */
public final class OutboundAttachmentManager {
    public static final long TTL_MILLIS = 24L * 60 * 60 * 1000;
    public static final long MAX_TOTAL_BYTES = 100L * 1024 * 1024;
    public static final int MAX_FILES = 5;
    private final Context context;
    private final File root;

    public OutboundAttachmentManager(Context context) {
        this.context = context.getApplicationContext();
        this.root = new File(this.context.getCacheDir(), "outbound_share");
        if (!root.exists() && !root.mkdirs()) throw new IllegalStateException("Could not prepare private attachment cache.");
        try { cleanupExpired(System.currentTimeMillis()); }
        catch (IOException e) { throw new IllegalStateException("Could not recover the temporary attachment cache.", e); }
    }

    public synchronized List<StagedAttachment> stage(DocumentRepository documents, List<String> documentIds) throws IOException {
        if (documentIds == null || documentIds.isEmpty() || documentIds.size() > MAX_FILES)
            throw new IOException("Select between one and five documents.");
        ArrayList<StagedAttachment> staged = new ArrayList<>();
        File batch = new File(root, UUID.randomUUID().toString());
        if (!batch.mkdirs()) throw new IOException("Could not create a private temporary attachment folder.");
        long total = 0;
        try {
            for (String id : documentIds) {
                DocumentRecord record = documents.getDocument(id);
                if (record == null) throw new IOException("A selected document was deleted. Review your selection.");
                String mime = supportedMime(record.mimeType);
                File source = documents.getOriginalFile(record);
                if (source == null || !source.isFile()) throw new IOException("A selected document is no longer available.");
                long size = source.length();
                if (size <= 0 || size > 20L * 1024 * 1024) throw new IOException("Each attachment must be between 1 byte and 20 MiB.");
                total += size;
                if (total + 2048L * documentIds.size() > MAX_TOTAL_BYTES) throw new IOException("Selected attachments exceed the 100 MiB sharing limit.");
                String extension = extensionFor(mime);
                File target = new File(batch, UUID.randomUUID() + extension);
                String stagedHash = copyBounded(source, target, size);
                if (record.contentHash == null || !record.contentHash.equalsIgnoreCase(stagedHash))
                    throw new IOException("A selected document changed after import. Re-import it before sharing.");
                File label = new File(batch, target.getName() + ".name");
                try (FileOutputStream output = new FileOutputStream(label)) {
                    output.write(Base64.encodeToString(record.displayName.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP).getBytes(StandardCharsets.US_ASCII));
                    output.getFD().sync();
                }
                Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", target);
                ShareUriProvider.registerDisplayName(uri, record.displayName, size);
                verifyProviderUri(uri, mime, size, stagedHash);
                staged.add(new StagedAttachment(uri, target, record.displayName, mime, size));
                if ((context.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) android.util.Log.d("AttachmentHandoff",
                        "stagedCount=" + staged.size() + " mime=" + mime + " bytes=" + size
                                + " hashVerified=true contentResolverReadable=true");
            }
            enforceBudget();
            return Collections.unmodifiableList(staged);
        } catch (Exception e) {
            deleteTree(batch);
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException("Could not stage selected attachments.", e);
        }
    }

    public synchronized void cleanupExpired(long nowMillis) throws IOException {
        File[] batches = root.listFiles();
        if (batches == null) return;
        for (File batch : batches) if (batch.lastModified() < nowMillis - TTL_MILLIS && !deleteTree(batch))
            throw new IOException("Could not remove expired temporary attachments.");
        enforceBudget();
    }

    private void enforceBudget() throws IOException {
        File[] batches = root.listFiles();
        if (batches == null) return;
        long total = 0;
        for (File batch : batches) total += treeBytes(batch);
        if (total <= MAX_TOTAL_BYTES) return;
        java.util.Arrays.sort(batches, java.util.Comparator.comparingLong(File::lastModified));
        for (File batch : batches) {
            if (total <= MAX_TOTAL_BYTES) break;
            long bytes = treeBytes(batch);
            if (!deleteTree(batch)) throw new IOException("Could not make room in the temporary attachment cache.");
            total -= bytes;
        }
    }

    private static String supportedMime(String value) throws IOException {
        if ("application/pdf".equalsIgnoreCase(value)) return "application/pdf";
        if ("text/plain".equalsIgnoreCase(value)) return "text/plain";
        if ("text/markdown".equalsIgnoreCase(value)) return "text/markdown";
        throw new IOException("This document type cannot be shared from ScreenAgent.");
    }

    private static String extensionFor(String mime) {
        if ("application/pdf".equals(mime)) return ".pdf";
        if ("text/markdown".equals(mime)) return ".md";
        return ".txt";
    }

    private static String copyBounded(File source, File target, long expected) throws IOException {
        long copied = 0;
        byte[] buffer = new byte[16 * 1024];
        java.security.MessageDigest digest;
        try { digest = java.security.MessageDigest.getInstance("SHA-256"); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 is unavailable.", e); }
        try (FileInputStream input = new FileInputStream(source); FileOutputStream output = new FileOutputStream(target)) {
            int count;
            while ((count = input.read(buffer)) != -1) {
                copied += count;
                if (copied > 20L * 1024 * 1024 || copied > expected) throw new IOException("Attachment changed or exceeded its size limit.");
                output.write(buffer, 0, count);
                digest.update(buffer, 0, count);
            }
            output.getFD().sync();
        } catch (IOException e) { target.delete(); throw e; }
        if (copied != expected) { target.delete(); throw new IOException("Attachment changed while it was being prepared."); }
        target.setLastModified(System.currentTimeMillis());
        StringBuilder hex = new StringBuilder();
        for (byte value : digest.digest()) hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
        return hex.toString();
    }

    /** Exercise the same content URI path the receiving app will open before handoff. */
    private void verifyProviderUri(Uri uri, String expectedMime, long expectedSize, String expectedHash) throws IOException {
        String providerMime = context.getContentResolver().getType(uri);
        if (!expectedMime.equals(providerMime)) throw new IOException("The staged attachment has an unexpected content type.");
        java.security.MessageDigest digest;
        try { digest = java.security.MessageDigest.getInstance("SHA-256"); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 is unavailable.", e); }
        long read = 0;
        byte[] buffer = new byte[16 * 1024];
        try (java.io.InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("The staged attachment could not be opened through its content URI.");
            int count;
            while ((count = input.read(buffer)) != -1) {
                read += count;
                if (read > expectedSize || read > 20L * 1024 * 1024)
                    throw new IOException("The staged attachment exceeded its verified size.");
                digest.update(buffer, 0, count);
            }
        }
        if (read != expectedSize) throw new IOException("The staged attachment could not be read completely.");
        StringBuilder actualHash = new StringBuilder();
        for (byte value : digest.digest()) actualHash.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
        if (!expectedHash.equalsIgnoreCase(actualHash.toString()))
            throw new IOException("The staged attachment failed integrity verification.");
    }

    private static long treeBytes(File file) {
        if (file.isFile()) return file.length();
        File[] children = file.listFiles();
        long total = 0;
        if (children != null) for (File child : children) total += treeBytes(child);
        return total;
    }

    private static boolean deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) if (!deleteTree(child)) return false;
        return !file.exists() || file.delete();
    }

    public static final class StagedAttachment {
        public final Uri uri;
        public final File file;
        public final String displayName;
        public final String mimeType;
        public final long sizeBytes;
        public StagedAttachment(Uri uri, File file, String displayName, String mimeType, long sizeBytes) {
            this.uri = uri; this.file = file; this.displayName = displayName; this.mimeType = mimeType; this.sizeBytes = sizeBytes;
        }
    }
}
