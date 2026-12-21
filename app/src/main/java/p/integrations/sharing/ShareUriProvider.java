package p.integrations.sharing;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import androidx.core.content.FileProvider;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import android.util.Base64;

/** FileProvider that exposes a friendly display name without using it as the staged filename. */
public final class ShareUriProvider extends FileProvider {
    private static final Map<String, Metadata> DISPLAY_NAMES = new ConcurrentHashMap<>();
    public static void registerDisplayName(Uri uri, String displayName, long size) {
        if (uri != null && displayName != null) {
            if (DISPLAY_NAMES.size() >= 100) {
                String first = DISPLAY_NAMES.keySet().stream().findFirst().orElse(null);
                if (first != null) DISPLAY_NAMES.remove(first);
            }
            DISPLAY_NAMES.put(uri.toString(), new Metadata(displayName, size));
        }
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        Metadata metadata = DISPLAY_NAMES.get(uri.toString());
        if (metadata == null) metadata = readMetadata(uri);
        if (metadata == null || projection == null) return super.query(uri, projection, selection, selectionArgs, sortOrder);
        MatrixCursor cursor = new MatrixCursor(projection);
        Object[] values = new Object[projection.length];
        for (int i = 0; i < projection.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(projection[i])) values[i] = metadata.name;
            else if (OpenableColumns.SIZE.equals(projection[i])) values[i] = metadata.size;
        }
        cursor.addRow(values);
        return cursor;
    }
    private Metadata readMetadata(Uri uri) {
        if (getContext() == null || uri.getPathSegments().size() != 3) return null;
        String batch = uri.getPathSegments().get(1);
        String filename = uri.getLastPathSegment();
        if (!batch.matches("[0-9a-fA-F-]{36}") || filename == null
                || !filename.matches("[0-9a-fA-F-]{36}\\.(pdf|txt|md)")) return null;
        File label = new File(new File(new File(getContext().getCacheDir(), "outbound_share"), batch), filename + ".name");
        if (!label.isFile() || label.length() > 2048) return null;
        try (FileInputStream input = new FileInputStream(label); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[256]; int count;
            while ((count = input.read(buffer)) != -1) { if (bytes.size() + count > 2048) return null; bytes.write(buffer, 0, count); }
            String name = new String(Base64.decode(bytes.toByteArray(), Base64.DEFAULT), StandardCharsets.UTF_8);
            File target = new File(label.getParentFile(), filename);
            if (!target.isFile() || name.length() > 160) return null;
            Metadata metadata = new Metadata(name, target.length());
            if (DISPLAY_NAMES.size() < 100) DISPLAY_NAMES.put(uri.toString(), metadata);
            return metadata;
        } catch (Exception e) { return null; }
    }
    private static final class Metadata {
        final String name; final long size;
        Metadata(String name, long size) { this.name = name; this.size = size; }
    }
}
