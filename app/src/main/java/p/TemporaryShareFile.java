package p;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Bounded app-private staging for one shared URI. The staged file never escapes the callback. */
final class TemporaryShareFile {
    private static final String PREFIX = "share-";
    private static final String SUFFIX = ".tmp";
    private static final long ABANDONED_MAX_AGE_MS = 24L * 60L * 60L * 1000L;
    private static final long MAX_RETAINED_BYTES = 50L * 1024L * 1024L;

    interface Processor<T> { T process(File file, long size) throws Exception; }
    static <T> T withCopy(File directory, InputStream input, long limit, Processor<T> processor) throws Exception {
        File temp = File.createTempFile("share-", ".tmp", directory);
        try {
            long total = 0;
            byte[] buffer = new byte[8192];
            try (InputStream source = input; FileOutputStream output = new FileOutputStream(temp)) {
                int n;
                while ((n = source.read(buffer)) != -1) {
                    total += n;
                    if (total > limit) throw new IOException("Shared file exceeds the size limit.");
                    output.write(buffer, 0, n);
                }
            }
            if (total == 0) throw new IOException("Shared file is empty.");
            return processor.process(temp, total);
        } finally {
            if (temp.exists() && !temp.delete()) throw new IOException("Could not clean up temporary shared content.");
        }
    }

    /** Removes abandoned share staging after crashes and caps retained share cache at 50 MiB. */
    static int cleanupAbandoned(File directory, long nowMillis) throws IOException {
        File[] files = directory.listFiles((dir, name) -> name.startsWith(PREFIX) && name.endsWith(SUFFIX));
        if (files == null || files.length == 0) return 0;
        List<File> ordered = new ArrayList<>();
        for (File file : files) if (file.isFile()) ordered.add(file);
        ordered.sort(Comparator.comparingLong(File::lastModified));
        int removed = 0;
        long bytes = 0;
        for (File file : ordered) {
            if (nowMillis - file.lastModified() >= ABANDONED_MAX_AGE_MS) {
                deleteOrThrow(file);
                removed++;
            } else {
                bytes += file.length();
            }
        }
        for (File file : ordered) {
            if (!file.exists() || nowMillis - file.lastModified() >= ABANDONED_MAX_AGE_MS) continue;
            if (bytes <= MAX_RETAINED_BYTES) break;
            bytes -= file.length();
            deleteOrThrow(file);
            removed++;
        }
        return removed;
    }

    private static void deleteOrThrow(File file) throws IOException {
        if (file.exists() && !file.delete()) throw new IOException("Could not remove an abandoned shared-content cache file.");
    }
    private TemporaryShareFile() {}
}
