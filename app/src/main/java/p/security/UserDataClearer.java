package p.security;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;

import p.documents.DocumentException;
import p.documents.DocumentRepository;
import p.memory.MemoryRepository;

/** Coordinates an explicit, on-device clear of all ScreenAgent B user data. */
public final class UserDataClearer {
    private final Context context;
    private final DocumentRepository documents;
    private final MemoryRepository memories;
    private final SecretStore secrets;
    private final SharedPreferences settings;

    public UserDataClearer(Context context, DocumentRepository documents, MemoryRepository memories, SecretStore secrets,
                           SharedPreferences settings) {
        this.context = context.getApplicationContext();
        this.documents = documents;
        this.memories = memories;
        this.secrets = secrets;
        this.settings = settings;
    }

    public void clearAll() throws DocumentException, IOException {
        documents.deleteAll();
        memories.clearAll();
        secrets.clearApiKey(context);
        clearChildren(context.getCacheDir());
        if (!settings.edit().clear().commit()) throw new IOException("Could not clear saved app settings.");
    }

    private static void clearChildren(File directory) throws IOException {
        File[] children = directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) clearChildren(child);
            if (child.exists() && !child.delete()) throw new IOException("Could not clear an app cache file.");
        }
    }
}
