package org.metronix;
import android.app.PendingIntent;
import android.content.*;
import android.content.pm.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.function.IntConsumer;
import org.json.*;

/** The latest release on GitHub, or for MetroNix Beta the one named nixbox-beta: latest.json names the app and the two editions of Linux, their versions, sizes and checksums. */
final class Release {
    private static final String URL = "https://github.com/metronix/releases/";
    final String base, version, file, sha; final int code; final long size;
    private Release(String from, JSONObject o) throws JSONException { base = from; version = o.getString("version"); file = o.getString("file"); sha = o.getString("sha256"); size = o.getLong("size"); code = o.optInt("code"); if (!file.matches("[A-Za-z0-9._-]+")) throw new JSONException("file name"); }
    private static HttpURLConnection open(String url, long from) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(15000); c.setReadTimeout(30000); if (from > 0) c.setRequestProperty("Range", "bytes=" + from + "-");
        int r = c.getResponseCode(); if (r != 200 && r != 206) { c.disconnect(); throw new IOException(r == 404 ? "no release found" : "GitHub answers " + r); } return c;
    }
    /** "apk", or "rootfs" in the chosen edition */
    static Release latest(Context x, String what) throws IOException {
        String base = URL + (!x.getPackageName().equals("org.metronix") ? "download/nixbox-beta/" : "latest/download/"); HttpURLConnection c = open(base + "latest.json", 0); try (InputStream in = c.getInputStream()) { JSONObject o = new JSONObject(new String(in.readAllBytes())).getJSONObject(what); return new Release(base, what.equals("rootfs") ? o.getJSONObject(Settings.edition(x)) : o); } catch (JSONException e) { throw new IOException("latest.json: " + e.getMessage()); } finally { c.disconnect(); }
    }
    /** Downloads to this file, going on where a broken download ended, and checks it. */
    void get(File to, IntConsumer percent) throws IOException {
        File part = new File(to.getPath() + "." + sha.substring(0, 12)); File[] old = to.getParentFile().listFiles((d, n) -> n.startsWith(to.getName() + ".") && !n.equals(part.getName())); if (old != null) for (File f : old) f.delete();
        for (int tries = 0; part.length() < size; ) {
            long had = part.length(); HttpURLConnection c = null;
            try { c = open(base + file, had); if (c.getResponseCode() == 200) had = 0; long done = had; byte[] b = new byte[1 << 18]; int last = -1;
                try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(part, had > 0)) { for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); done += n; int p = (int) (done * 100 / size); if (p != last) percent.accept(last = p); } }
                if (part.length() < size) throw new IOException("the download ended early");
            } catch (IOException e) { if (part.length() > had) tries = 0; if (++tries > 4) throw e; try { Thread.sleep(1500L * tries); } catch (InterruptedException x) { throw e; } } finally { if (c != null) c.disconnect(); }
        }
        if (!sum(part).equalsIgnoreCase(sha)) { part.delete(); throw new IOException("the download is damaged, please try again"); }
        if (!part.renameTo(to)) throw new IOException("cannot save " + to.getName());
    }
    private static String sum(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { MessageDigest d = MessageDigest.getInstance("SHA-256"); byte[] b = new byte[1 << 20]; for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n); StringBuilder s = new StringBuilder(); for (byte x : d.digest()) s.append(String.format("%02x", x)); return s.toString(); }
        catch (NoSuchAlgorithmException e) { throw new IOException(e); }
    }
    /** Hands a downloaded app to Android, which asks the user and takes only one signed like this one. */
    static void install(Context c, File apk) throws IOException {
        PackageInstaller i = c.getPackageManager().getPackageInstaller(); PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL); p.setAppPackageName(c.getPackageName());
        int id = i.createSession(p); try (PackageInstaller.Session s = i.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("app", 0, apk.length())) { byte[] b = new byte[1 << 18]; for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n); s.fsync(out); }
            s.commit(PendingIntent.getActivity(c, 2, new Intent(c, Start.class).setAction("installed"), PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender()); }
    }
}
