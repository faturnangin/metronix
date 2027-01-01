package org.metronix;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** What to send when the desktop does not start: the phone, how pictures reach the screen, and the ends of the logs. Nothing of the home folder.
 *  It leaves the phone only when the user shares it. Short enough for a comment on GitHub, which takes 65536 characters. */
final class Report {
    private static String end(String s, int most) { return s.length() <= most ? s : "…" + s.substring(s.length() - most); }
    private static String tail(File f, int most) {
        try (RandomAccessFile a = new RandomAccessFile(f, "r")) { long n = a.length(); int k = (int) Math.min(n, most); a.seek(n - k); byte[] b = new byte[k]; a.readFully(b);
            return new String(b, StandardCharsets.UTF_8).replaceAll("\u001b\\[[0-9;?]*[A-Za-z]|[\\x00-\\x08\\x0b-\\x1f]", "").replace("```", "'''").trim(); } catch (IOException e) { return "not there"; }
    }
    private static String logcat() {
        try { java.lang.Process p = new ProcessBuilder("/system/bin/logcat", "-d", "-t", "400", "-v", "time").redirectErrorStream(true).start(); String s = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8); p.waitFor(); return end(s, 14000).replace("```", "'''"); }
        catch (IOException | InterruptedException e) { return "" + e; }
    }
    /** How Android ended this app the last times, if it did. */
    private static String ends(Context c) {
        StringBuilder s = new StringBuilder(); for (ApplicationExitInfo i : c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(null, 0, 5)) s.append("\n  ").append(new Date(i.getTimestamp())).append(": reason ").append(i.getReason()).append(", status ").append(i.getStatus()).append(i.getDescription() == null ? "" : ", " + i.getDescription()); return s.length() == 0 ? " none" : s.toString();
    }
    static String text(Context c) {
        String v = "?"; try { v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { }
        StringBuilder s = new StringBuilder("MetroNix report\n```\n"); String r = Box.root(c), name = Phone.gpuName(c);
        s.append("App: ").append(v).append(" (").append(c.getPackageName()).append("), Linux ").append(Box.ready(c) ? Box.version(c) : "not installed")
            .append("\nPhone: ").append(Phone.model()).append(", ").append(Phone.chip()).append(", ").append(Phone.cores()).append("\nAndroid: ").append(Build.VERSION.RELEASE).append(" (").append(Build.VERSION.SDK_INT).append("), ").append(Build.DISPLAY).append(", kernel ").append(System.getProperty("os.version"))
            .append("\nGPU: ").append(name).append("; Linux uses ").append(Phone.gpu(c)).append(", chosen: ").append(Settings.of(c).getString("gpu", "auto")).append("\nMemory: ").append(Phone.memory(c)).append(", free storage: ").append(c.getFilesDir().getUsableSpace() / 1000000).append(" MB")
            .append("\nScreen: ").append(Native.how()).append("; pictures: ").append(Native.frames()).append("\nLinux: ").append(Box.linux != null && Box.linux.isAlive() ? "runs" : "does not run").append("; ").append(Box.status.replace('\n', ' ')).append("\nEnds of the app:").append(ends(c)).append("\n\nOpenGL's answer:\n").append(end(Phone.answer.trim(), 1500));
        Object[][] logs = { { "Xorg.log", 9000 }, { "xorg.out", 3000 }, { "wm.log", 4000 }, { "boot.log", 9000 }, { "pulse.log", 1000 } };
        for (Object[] l : logs) s.append("\n\n==== ").append(l[0]).append("\n").append(tail(new File(r + "/var/log/nixbox/" + l[0]), (Integer) l[1]));
        return s.append("\n\n==== log of the app\n").append(logcat()).append("\n```\n").toString();
    }
    static void copy(Activity a) { new Thread(() -> { String s = text(a); a.runOnUiThread(() -> { a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("metronix", s)); android.widget.Toast.makeText(a, "Report copied", android.widget.Toast.LENGTH_SHORT).show(); }); }, "report").start(); }
    static void share(Activity a) {
        new Thread(() -> { try {
            File d = new File(a.getCacheDir(), "clip"), f = new File(d, "metronix-report.txt"); d.mkdirs(); Files.write(f.toPath(), text(a).getBytes(StandardCharsets.UTF_8)); Uri u = Uri.parse("content://" + a.getPackageName() + ".clip/" + f.getName());
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, u).putExtra(Intent.EXTRA_SUBJECT, "MetroNix report").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.setClipData(ClipData.newRawUri("MetroNix report", u));
            a.runOnUiThread(() -> a.startActivity(Intent.createChooser(i, "Share the report")));
        } catch (IOException e) { android.util.Log.w(Box.TAG, "report", e); } }, "report").start();
    }
}
