package p;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Test-only content provider for real ACTION_SEND URI grants. */
public final class ShareFixtureProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name != null && name.endsWith(".png")) return "image/png";
        if (name != null && name.endsWith(".pdf")) return "application/pdf";
        return "text/plain";
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws java.io.FileNotFoundException {
        try {
        File file = new File(getContext().getCacheDir(), "share-fixture-" + uri.getLastPathSegment());
        if (!file.exists()) {
            if (uri.getLastPathSegment().equals("red.png") || uri.getLastPathSegment().equals("blue.png")) {
                Bitmap bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
                new Canvas(bitmap).drawColor(uri.getLastPathSegment().startsWith("red") ? Color.RED : Color.BLUE);
                try (FileOutputStream out = new FileOutputStream(file)) { bitmap.compress(Bitmap.CompressFormat.PNG, 100, out); }
                bitmap.recycle();
            } else if (uri.getLastPathSegment().equals("invalid.png")) {
                try (FileOutputStream out = new FileOutputStream(file)) { out.write("not-an-image".getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
            } else if (uri.getLastPathSegment().endsWith(".txt")) {
                try (FileOutputStream out = new FileOutputStream(file)) { out.write("fixture text".getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
            } else throw new IOException("fixture URI unavailable");
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (IOException e) { java.io.FileNotFoundException wrapped = new java.io.FileNotFoundException(e.getMessage()); wrapped.initCause(e); throw wrapped; }
    }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
