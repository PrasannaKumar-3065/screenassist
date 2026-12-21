package p.testing;

import android.content.Context;
import android.content.ContextWrapper;
import android.database.DatabaseErrorHandler;
import android.database.sqlite.SQLiteDatabase;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

/** Uses the real target package/services while isolating test databases, files, cache, and preferences. */
public final class IsolatedAppContext extends ContextWrapper {
    private final File root;
    private final String preferencePrefix = "screenagent.test." + UUID.randomUUID() + ".";

    private IsolatedAppContext(Context base, File root) {
        super(base);
        this.root = root;
    }

    public static IsolatedAppContext create(Context target) throws IOException {
        File root = new File(target.getCacheDir(), "instrumented-data-" + UUID.randomUUID());
        if (!root.mkdirs()) throw new IOException("Could not create isolated instrumentation data directory.");
        return new IsolatedAppContext(target, root);
    }

    @Override public Context getApplicationContext() { return this; }
    @Override public File getFilesDir() { return child("files"); }
    @Override public File getCacheDir() { return child("cache"); }
    @Override public File getDatabasePath(String name) { return new File(child("databases"), name); }
    @Override public File getDir(String name, int mode) { return child("appdirs/" + name); }
    @Override public android.content.SharedPreferences getSharedPreferences(String name, int mode) {
        return getBaseContext().getSharedPreferences(preferencePrefix + name, mode);
    }
    @Override public SQLiteDatabase openOrCreateDatabase(String name, int mode, SQLiteDatabase.CursorFactory factory) {
        File file = getDatabasePath(name);
        return SQLiteDatabase.openOrCreateDatabase(file, factory);
    }
    @Override public SQLiteDatabase openOrCreateDatabase(String name, int mode, SQLiteDatabase.CursorFactory factory,
                                                          DatabaseErrorHandler errorHandler) {
        File file = getDatabasePath(name);
        return SQLiteDatabase.openOrCreateDatabase(file.getAbsolutePath(), factory, errorHandler);
    }
    @Override public boolean deleteDatabase(String name) {
        File file = getDatabasePath(name);
        boolean deleted = !file.exists() || file.delete();
        for (String suffix : new String[]{"-journal", "-wal", "-shm"}) {
            File sidecar = new File(file.getPath() + suffix);
            deleted &= !sidecar.exists() || sidecar.delete();
        }
        return deleted;
    }

    public void dispose() throws IOException { deleteTree(root); }

    private File child(String name) {
        File directory = new File(root, name);
        if (!directory.exists() && !directory.mkdirs()) throw new IllegalStateException("Could not create isolated test directory.");
        return directory;
    }

    private static void deleteTree(File file) throws IOException {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        if (file.exists() && !file.delete()) throw new IOException("Could not remove isolated instrumentation fixture.");
    }
}
