package org.metronix;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.util.concurrent.*;

/** One clipboard for the phone and Linux, text and pictures. The other half is rootfs/src/clipboard.c. Each side hands over a file, the type in its first line,
 *  and the reader removes it. As a provider this gives Android's apps the pictures that were copied in Linux. */
public class Clip extends ContentProvider {
    private static final String LABEL = "nixbox"; private static final int MOST = 64 << 20;
    private static final ExecutorService work = Executors.newSingleThreadExecutor(); private static final Handler main = new Handler(Looper.getMainLooper());
    private static FileObserver watch; private static File dir; private static long seen;

    static void start(Context c, String r) {
        dir = new File(r, "run/nixbox/clipboard"); dir.mkdirs(); for (File f : dir.listFiles()) f.delete();
        watch = new FileObserver(dir, FileObserver.MOVED_TO) { @Override public void onEvent(int e, String name) { if ("from-linux".equals(name)) work.execute(() -> take(c)); } }; watch.startWatching();
        main.post(() -> { c.getSystemService(ClipboardManager.class).addPrimaryClipChangedListener(() -> give(c)); give(c); });
    }
    /** Android to Linux. Android shows its clipboard only to the app in front, so this is also called when we come there. Looking at the description first keeps Android from announcing a paste each time. */
    static void give(Context c) {
        if (dir == null) return; ClipboardManager m = c.getSystemService(ClipboardManager.class); ClipDescription d = m.getPrimaryClipDescription();
        if (d == null || d.getTimestamp() == seen || LABEL.contentEquals(d.getLabel() == null ? "" : d.getLabel())) return;
        ClipData p = m.getPrimaryClip(); if (p == null || p.getItemCount() == 0) return; seen = d.getTimestamp(); ClipData.Item i = p.getItemAt(0); Uri u = i.getUri();
        work.execute(() -> { try {
            String t = u == null ? null : c.getContentResolver().getType(u); if (t == null && u != null && d.hasMimeType("image/*")) t = "image/*";
            if (t != null && t.startsWith("image/")) { byte[] b; try (InputStream in = c.getContentResolver().openInputStream(u)) { b = in.readNBytes(MOST); }
                if (!t.equals("image/png")) { Bitmap x = BitmapFactory.decodeByteArray(b, 0, b.length); if (x == null) return; ByteArrayOutputStream o = new ByteArrayOutputStream(); x.compress(Bitmap.CompressFormat.PNG, 100, o); b = o.toByteArray(); } // what Linux programs understand
                put("image/png", b); }
            else { CharSequence s = i.coerceToText(c); if (s != null && s.length() > 0) put("text/plain", s.toString().getBytes(StandardCharsets.UTF_8)); }
        } catch (Exception e) { Log.w(Box.TAG, "clipboard to Linux", e); } });
    }
    private static void put(String type, byte[] b) throws IOException {
        File t = new File(dir, "android.part"); try (FileOutputStream o = new FileOutputStream(t)) { o.write((type + "\n").getBytes()); o.write(b); } if (!t.renameTo(new File(dir, "from-android"))) throw new IOException("rename");
    }
    private static void take(Context c) {
        try {
            java.nio.file.Path f = dir.toPath().resolve("from-linux"); byte[] b = Files.readAllBytes(f); Files.delete(f); int n = 0; while (b[n] != '\n') n++; String t = new String(b, 0, n); ClipData d;
            if (t.startsWith("image/")) {
                File to = new File(c.getCacheDir(), "clip"); to.mkdirs(); for (File old : to.listFiles()) old.delete(); String name = System.currentTimeMillis() + "." + t.substring(6);
                try (FileOutputStream o = new FileOutputStream(new File(to, name))) { o.write(b, n + 1, b.length - n - 1); }
                d = new ClipData(LABEL, new String[] { t }, new ClipData.Item(Uri.parse("content://" + c.getPackageName() + ".clip/" + name)));
            } else d = ClipData.newPlainText(LABEL, new String(b, n + 1, b.length - n - 1, StandardCharsets.UTF_8));
            main.post(() -> { try { c.getSystemService(ClipboardManager.class).setPrimaryClip(d); } catch (RuntimeException e) { Log.w(Box.TAG, "too much for Android's clipboard", e); } });
        } catch (NoSuchFileException e) { } catch (Exception e) { Log.w(Box.TAG, "clipboard from Linux", e); }
    }

    private File file(Uri u) { return new File(new File(getContext().getCacheDir(), "clip"), new File("" + u.getLastPathSegment()).getName()); }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { String n = file(u).getName(); return n.endsWith(".txt") ? "text/plain" : "image/" + n.substring(n.lastIndexOf('.') + 1); }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException { return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY); }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        android.database.MatrixCursor c = new android.database.MatrixCursor(new String[] { "_display_name", "_size" }); c.addRow(new Object[] { file(u).getName(), file(u).length() }); return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
