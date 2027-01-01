package org.metronix;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.media.*;
import android.net.*;
import android.os.*;
import android.app.Service;
import java.lang.Process;
import android.system.Os;
import android.util.Log;
import java.io.*;
import java.net.InetAddress;
import java.nio.file.*;

/** Keeps the Linux system running: unpacks it once, starts it, and gives it the phone's sound, microphone and DNS. */
public class Box extends Service {
    static final String TAG = "metronix";
    static volatile String status = ""; static volatile Runnable onStatus; static volatile Process linux; static volatile Process venusProc; static volatile boolean trouble;   // something went wrong that is worth a report
    static String root(Context c) { return "/data/data/" + c.getPackageName() + "/r"; }
    static void say(String s) { status = s; Log.i(TAG, s); Runnable r = onStatus; if (r != null) new Handler(Looper.getMainLooper()).post(r); }
    private String lib(String n) { return getApplicationInfo().nativeLibraryDir + "/lib" + n + ".so"; }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && "stop".equals(i.getAction())) { stop(); return START_NOT_STICKY; }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("run", "Linux is running", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, Main.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent set = PendingIntent.getActivity(this, 3, new Intent(this, Main.class).putExtra("settings", true), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent end = PendingIntent.getService(this, 1, new Intent(this, Box.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "run").setSmallIcon(R.drawable.icon).setContentTitle("MetroNix").setContentText("Linux is running").setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null, "Settings", set).build()).addAction(new Notification.Action.Builder(null, "Shut down", end).build()).build();
        int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
        if (checkSelfPermission("android.permission.RECORD_AUDIO") == PackageManager.PERMISSION_GRANTED) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        if (checkSelfPermission("android.permission.CAMERA") == PackageManager.PERMISSION_GRANTED) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
        try { startForeground(1, n, type); } catch (RuntimeException e) { startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); }
        if (thread == null) { update = i != null && i.getBooleanExtra("update", false); trouble = false; thread = new Thread(this::run, "linux"); thread.start(); }
        return START_NOT_STICKY;
    }
    private static Thread thread; private boolean update;
    /** Whether Linux is installed. */
    static boolean ready(Context c) { return new File(root(c), ".complete").exists() || new File(root(c) + ".old/.complete").exists(); }
    static String version(Context c) { String v = Phone.read(root(c) + "/usr/lib/nixbox/version"); return v.isEmpty() ? "before 0.2" : v; }
    private void shutdownToStart() {
        Process vp = venusProc; venusProc = null;
        if (vp != null) vp.destroy();
        Process p = linux; linux = null;
        if (p != null) p.destroy();
        stopForeground(STOP_FOREGROUND_REMOVE);
        Intent i = new Intent(this, Start.class);
        i.putExtra("stay", true);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        stopSelf();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            killAll();
            thread = null;
        }, 250);
    }
    private void stop() { Process vp = venusProc; venusProc = null; if (vp != null) vp.destroy(); Process p = linux; linux = null; if (p != null) p.destroy(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); new Handler(Looper.getMainLooper()).postDelayed(() -> { killAll(); android.os.Process.killProcess(android.os.Process.myPid()); }, 300); }
    /** Everything Linux started runs as this app; end all of it but ourselves, and look again: a program can start another one meanwhile. */
    private static void killAll() {
        int me = android.os.Process.myPid(); for (int i = 0; i < 40; i++) {
            File[] all = new File("/proc").listFiles(); if (all == null) return; int left = 0;
            for (File f : all) try { int pid = Integer.parseInt(f.getName()); if (pid != me && Os.stat(f.getPath()).st_uid == android.os.Process.myUid() && !Phone.read(f + "/stat").matches("(?s).*\\) [ZX] .*")) { left++; Os.kill(pid, 9); } } catch (Exception e) { }
            if (left == 0) return; SystemClock.sleep(25); }
        Log.w(TAG, "some programs of Linux do not end");
    }

    private void run() {
        try {
            String r = root(this); killAll();
            Swap.settle(new File(r)); if (update && new File(r, ".complete").exists()) replace(r); else if (!new File(r, ".complete").exists()) unpack(r);
            dns(r); say("Starting Linux");
            for (String d : new String[] { "run/nixbox", "var/log/nixbox" }) new File(r, d).mkdirs();
            for (String f : new String[] { "speaker", "mic-wanted" }) { File p = new File(r + "/run/nixbox/" + f); if (!p.exists()) Os.mkfifo(p.getPath(), 0600); }
            File ctl = new File(r + "/run/nixbox/ctl"); if (!ctl.exists()) Os.mkfifo(ctl.getPath(), 0666); try { Os.chmod(ctl.getPath(), 0666); } catch (Exception ignored) { }
            installControlWrappers(r);
            for (String f : new String[] { "video0", "video1" }) new File(r + "/dev/" + f).createNewFile();
            chip(r); Phone.batteryFiles(this, r); String gpu = Phone.gpu(this);
            String uiScale = Settings.uiScale(this);
            int resDivide = Settings.divide(this);
            try { Files.write(Paths.get(r, "run/nixbox/gpu-mode"), (gpu + "\n").getBytes()); } catch (IOException ignored) { }
            try { Files.write(Paths.get(r, "run/nixbox/ui-scale"), (uiScale + "\n").getBytes()); } catch (IOException ignored) { }
            try { Files.write(Paths.get(r, "run/nixbox/res-divide"), (resDivide + "\n").getBytes()); } catch (IOException ignored) { }
            if (gpu.equals("vulkan")) venus(r);
            if (!Native.listen(r + "/run/nixbox/display")) throw new IOException("cannot listen for the desktop");
            Clip.start(getApplicationContext(), r);
            new Thread(() -> control(r), "ctl").start();
        new Thread(() -> syncAndroidState(r), "sync").start(); new Thread(() -> speaker(r), "speaker").start(); new Thread(() -> mic(r), "mic").start(); new Thread(() -> { for (;;) { SystemClock.sleep(10000); Phone.batteryFiles(this, r); } }, "battery").start(); new Thread(new Cameras(this, r), "cameras").start();
            ProcessBuilder b = new ProcessBuilder(lib("nixbox"), r, "0", "/", "/usr/lib/nixbox/init"); b.redirectErrorStream(true); b.environment().clear();
            b.environment().put("NIXBOX_DPI", "" + Settings.dpi(this)); b.environment().put("NIXBOX_GPU", gpu); b.environment().put("NIXBOX_UI_SCALE", uiScale); b.environment().put("NIXBOX_RES_DIVIDE", "" + resDivide); if (new File(r, "debug").exists()) b.environment().put("NIXBOX_DEBUG", "1");
            Process p = b.start(); linux = p; say("Starting the desktop"); long before = Native.frames(); new Thread(() -> picture(p, before), "picture").start();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream()))) { for (String l; (l = in.readLine()) != null;) Log.i(TAG, l); }
            int code = p.waitFor(); if (linux == p) { trouble = true; say(ended(code)); }
        } catch (Exception e) { Log.e(TAG, "start", e); trouble = true; say("Could not start: " + e.getMessage()); }
        thread = null;
    }
    /** Until the first picture of the desktop there is something to read, and later the reason why none came. */
    private static void picture(Process p, long before) {
        for (int i = 0; linux == p && p.isAlive(); i++) {
            if (Native.frames() > before) { trouble = false; say(""); return; }
            if (i == 240) { trouble = true; say("Linux runs, but its desktop has shown nothing for a minute.\n\nA slow phone may need longer the first time. If nothing comes, please send a report: it says what is missing." + old()); }
            SystemClock.sleep(250); }
    }
    /** systemd needs process handles, which kernels before 5.4 have only in part. The core fills in the rest where there is pidfd_open: 4.9 of a Mi 8 works. */
    private static String old() {
        String k = "" + System.getProperty("os.version"); java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\.(\\d+).*").matcher(k); if (!m.matches()) return ""; int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
        return a > 5 || a == 5 && b >= 4 ? "" : "\n\nThe kernel of this phone, " + m.group(1) + "." + m.group(2) + ", is older than 5.4 and may lack something that Linux needs.";
    }
    private static String ended(int code) {
        return "Linux ended with code " + code + (code != 137 ? "" : ".\n\nThat is Android or the phone's maker ending its programs. What helps: in Android's Developer options turn on “Disable child process restrictions”, and in the settings of this app allow it to use the battery without restriction. Then start MetroNix again.") + old();
    }
    /** The names of the chip and of the phone, where Linux programs look for them; Android hides the real files. */
    private static void chip(String r) throws IOException {
        String[][] all = { { "sys/devices/soc0/family", Phone.maker() }, { "sys/devices/soc0/machine", android.os.Build.SOC_MODEL }, { "proc/device-tree/model", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL } };
        for (String[] f : all) if (!f[1].equals(android.os.Build.UNKNOWN)) { File p = new File(r + "/usr/lib/nixbox/" + f[0]); p.getParentFile().mkdirs(); Files.write(p.toPath(), (f[1] + "\n").getBytes()); }
    }
    private void unpack(String r) throws Exception { unpack(r, false); }
    private void unpack(String r, boolean keep) throws Exception {
        say("Unpacking Linux"); File f = new File(getFilesDir(), "rootfs.tar.zst"); if (!f.canRead()) f = new File(getExternalFilesDir(null), "rootfs.tar.zst"); long total; InputStream in;
        if (f.canRead()) { in = new FileInputStream(f); total = f.length(); }
        else { InputStream a; long n0; try { android.content.res.AssetFileDescriptor d = getAssets().openFd("rootfs.tar.zst"); n0 = d.getLength(); a = d.createInputStream(); } catch (FileNotFoundException e) { f = download(); n0 = f.length(); a = new FileInputStream(f); } total = n0; in = a; }
        new File(r).mkdirs(); Process p = new ProcessBuilder(lib("unpack"), "-", r).redirectErrorStream(true).start(); byte[] buf = new byte[1 << 20]; long done = 0; int n, last = -1;
        try (OutputStream out = p.getOutputStream()) { while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); done += n; int c = (int) (done * 100 / total); if (c != last) say("Unpacking Linux: " + (last = c) + "%"); } } catch (IOException e) { Log.e(TAG, "unpack", e); }
        in.close(); String err = new String(p.getInputStream().readAllBytes()); int code = p.waitFor(); if (code != 0) throw new IOException("unpacking Linux failed with code " + code + (err.isBlank() ? "" : "\n" + err.trim()));
        new File(getFilesDir(), "rootfs.tar.zst").delete(); if (!keep) new File(r, ".complete").createNewFile();
    }
    /** The latest Linux from GitHub, into the app's own files. */
    private File download() throws IOException {
        say("Looking for Linux on GitHub"); Release l = Release.latest(this, "rootfs"); long free = getFilesDir().getUsableSpace(); if (free < l.size * 5 + 900_000_000L) throw new IOException("Linux needs " + (l.size * 5 / 1000_000 + 900) + " MB of free storage, and " + free / 1000_000 + " MB are free");
        File f = new File(getFilesDir(), "rootfs.tar.zst"); l.get(f, p -> say("Downloading Linux: " + p + "% of " + Math.round(l.size / 1e6) + " MB")); return f;
    }
    private void replace(String r) throws Exception {
        File old = new File(r + ".old"); download(); Swap.move(new File(r), old, "cannot put the old system aside");
        try {
            unpack(r, true); say("Keeping your files"); for (String s : new String[] { "etc/passwd", "etc/shadow", "etc/group", "etc/gshadow", "etc/hostname", "etc/machine-id", "etc/localtime" }) copy(old, r, s);
            String[] keys = new File(old, "etc/ssh").list((d, n) -> n.startsWith("ssh_host_")); if (keys != null) for (String s : keys) copy(old, r, "etc/ssh/" + s);
            killAll(); Swap.home(old, new File(r), m -> Log.w(TAG, m)); new File(r, ".complete").createNewFile();
        } catch (Exception e) { Log.e(TAG, "replace", e); killAll(); Swap.settle(new File(r)); throw e; }
        Swap.settle(new File(r));
    }
    private static void copy(File from, String to, String name) throws IOException { Path a = new File(from, name).toPath(), b = Paths.get(to, name); if (Files.exists(a, LinkOption.NOFOLLOW_LINKS)) Files.copy(a, b, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES, LinkOption.NOFOLLOW_LINKS); }
    /** Android's built-in Vulkan for Linux via Mesa Venus (virglrenderer + AHardwareBuffer zero-copy DMA-BUF). */
    private void venus(String r) {
        new Thread(() -> {
            try {
                File sock = new File(r + "/run/nixbox/venus.sock");
                for (int i = 0; i < 5; i++) {
                    sock.delete();
                    Process p = new ProcessBuilder(lib("venus"), "--venus", "--no-virgl", "--multi-clients", "--no-fork", "--socket-path", sock.getPath()).redirectErrorStream(true).start();
                    venusProc = p;
                    try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                        for (String l; (l = in.readLine()) != null;) Log.i(TAG, "venus: " + l);
                    }
                    int rc = p.waitFor();
                    if (venusProc != p) return;
                    Log.w(TAG, "venus ended with " + rc);
                    SystemClock.sleep(1000);
                }
            } catch (IOException | InterruptedException e) { Log.w(TAG, "venus", e); }
        }, "venus").start();
    }
    private void dns(String r) {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() { @Override public void onLinkPropertiesChanged(Network n, LinkProperties p) {
            StringBuilder s = new StringBuilder(); for (InetAddress a : p.getDnsServers()) if (!a.isLinkLocalAddress()) s.append("nameserver ").append(a.getHostAddress()).append('\n');
            if (s.length() == 0) s.append("nameserver 1.1.1.1\n"); try { Files.write(Paths.get(r, "etc/resolv.conf"), s.toString().getBytes()); NetworkCapabilities nc = cm.getNetworkCapabilities(n); boolean wifi = nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI); Files.write(Paths.get(r, "run/nixbox/net-state"), ((wifi ? "wifi:connected" : "net:connected") + "\n").getBytes()); } catch (IOException e) { Log.w(TAG, "dns", e); } } });
    }
    /** Media speaker pipe needs headroom (64 KB ~ 340 ms) so video/browser CPU spikes never underrun. */
    private static void small(FileDescriptor f) { try { Os.fcntlInt(f, 1031 /* F_SETPIPE_SZ */, 8192); } catch (Exception e) { Log.w(TAG, "pipe", e); } }
    private static void mediaPipe(FileDescriptor f) { try { Os.fcntlInt(f, 1031 /* F_SETPIPE_SZ */, 131072); } catch (Exception e) { Log.w(TAG, "pipe", e); } }
    private void speaker(String r) {
        int rate = 48000, min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack t = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(Math.max(min * 6, 65536)).build();
        byte[] b = new byte[3840]; long quiet = 0; boolean playing = false; android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
        // read-write, so that the pipe never ends when PulseAudio restarts
        try (RandomAccessFile f = new RandomAccessFile(r + "/run/nixbox/speaker", "rw")) { mediaPipe(f.getFD()); for (;;) {
            f.readFully(b); boolean silent = true; for (byte x : b) if (x != 0) { silent = false; break; }
            quiet = silent ? quiet + b.length : 0; if (quiet > rate * 4 * 2L) { if (playing) { t.pause(); t.flush(); playing = false; } continue; }
            if (!playing) { t.play(); playing = true; } t.write(b, 0, b.length); } } catch (IOException e) { Log.w(TAG, "speaker", e); }
    }
    private void control(String r) {
        try (RandomAccessFile f = new RandomAccessFile(r + "/run/nixbox/ctl", "rw")) {
            byte[] buf = new byte[512]; StringBuilder line = new StringBuilder();
            for (;;) {
                int n = f.read(buf); if (n <= 0) continue;
                for (int i = 0; i < n; i++) {
                    char c = (char) buf[i];
                    if (c == '\n') { handleControl(r, line.toString().trim()); line.setLength(0); }
                    else if (line.length() < 256) line.append(c);
                }
            }
        } catch (IOException e) { Log.w(TAG, "ctl", e); }
    }
    private void syncAndroidState(String r) {
        AudioManager am = getSystemService(AudioManager.class);
        int lastBr = -1;
        String lastVol = "";
        while (linux != null) {
            try {
                int rawBr = android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, -1);
                if (rawBr >= 0) {
                    int pct = Math.max(1, Math.min(100, Math.round(rawBr * 100f / 255f)));
                    if (pct != lastBr) {
                        lastBr = pct;
                        Files.write(Paths.get(r, "run/nixbox/brightness"), (pct + "\n").getBytes());
                    }
                }
            } catch (Exception e) { }
            try {
                if (am != null) {
                    int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                    int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                    boolean muted = am.isStreamMute(AudioManager.STREAM_MUSIC) || cur == 0;
                    String vs = muted ? "mute" : String.valueOf(Math.round(cur * 100f / max));
                    if (!vs.equals(lastVol)) {
                        lastVol = vs;
                        Files.write(Paths.get(r, "run/nixbox/volume"), (vs + "\n").getBytes());
                    }
                }
            } catch (Exception e) { }
            SystemClock.sleep(1200);
        }
    }
    private void handleVolume(String r, String arg) {
        try {
            AudioManager am = getSystemService(AudioManager.class);
            if (am == null) return;
            int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            if (arg.equals("mute") || arg.equals("toggle")) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0);
            } else if (arg.startsWith("+") || arg.startsWith("-")) {
                int deltaPct = Integer.parseInt(arg);
                int step = Math.max(1, Math.round(Math.abs(deltaPct) * max / 100f));
                int next = deltaPct > 0 ? Math.min(max, cur + step) : Math.max(0, cur - step);
                am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0);
            } else {
                int pct = Math.max(0, Math.min(100, Integer.parseInt(arg.replace("%", ""))));
                am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(pct * max / 100f), 0);
            }
            int now = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            boolean muted = am.isStreamMute(AudioManager.STREAM_MUSIC) || now == 0;
            String vs = muted ? "mute" : String.valueOf(Math.round(now * 100f / max));
            Files.write(Paths.get(r, "run/nixbox/volume"), (vs + "\n").getBytes());
        } catch (Exception e) { Log.w(TAG, "volume", e); }
    }
    private void handleControl(String r, String cmd) {
        if (cmd.startsWith("brightness ")) {
            try {
                int pct = Math.max(1, Math.min(100, Math.round(Float.parseFloat(cmd.substring(11).trim()))));
                Files.write(Paths.get(r, "run/nixbox/brightness"), (pct + "\n").getBytes());
                Main.setBrightness(pct / 100f);
            } catch (Exception e) { Log.w(TAG, "brightness", e); }
        } else if (cmd.equals("wifi")) {
            Main.openPanel(getApplicationContext(), android.provider.Settings.Panel.ACTION_WIFI);
        } else if (cmd.equals("bluetooth")) {
            Main.openPanel(getApplicationContext(), android.provider.Settings.ACTION_BLUETOOTH_SETTINGS);
        } else if (cmd.startsWith("volume ")) {
            handleVolume(r, cmd.substring(7).trim());
        } else if (cmd.equals("shutdown")) {
            shutdownToStart();
        }
    }
    private static void installControlWrappers(String r) {
        try {
            File bin = new File(r, "usr/local/bin"); bin.mkdirs();
            writeExec(new File(bin, "brightnessctl"),
                "#!/bin/sh\n" +
                "F=/run/nixbox/brightness; CTL=/run/nixbox/ctl\n" +
                "cur=$(cat \"$F\" 2>/dev/null || echo 50)\n" +
                "case \"$1\" in\n" +
                "  get|g) echo \"$cur\" ;;\n" +
                "  max|m) echo 100 ;;\n" +
                "  set|s)\n" +
                "    v=$(echo \"$2\" | tr -d '%')\n" +
                "    case \"$v\" in +*) pct=$((cur + ${v#+})) ;; -*) pct=$((cur - ${v#-})) ;; *) pct=$v ;; esac\n" +
                "    [ \"$pct\" -lt 1 ] && pct=1; [ \"$pct\" -gt 100 ] && pct=100\n" +
                "    echo \"brightness $pct\" > \"$CTL\" 2>/dev/null || true\n" +
                "    echo \"$pct\" > \"$F\" 2>/dev/null || true\n" +
                "    ;;\n" +
                "  *) echo \"nixbox-backlight backlight $cur%\" ;;\n" +
                "esac\n");
            writeExec(new File(bin, "nmcli"),
                "#!/bin/sh\n" +
                "st=$(cat /run/nixbox/net-state 2>/dev/null || echo wifi:connected)\n" +
                "case \"$*\" in\n" +
                "  *\"dev status\"*|*\"device status\"*)\n" +
                "    case \"$st\" in wifi:connected*) echo \"wlan0:wifi:connected\" ;; net:connected*) echo \"wlan0:wifi:connected\" ;; *) echo \"wlan0:wifi:disconnected\" ;; esac ;;\n" +
                "  *\"ACTIVE,SSID\"*)\n" +
                "    case \"$st\" in *connected*) echo \"yes:Android Wi-Fi\" ;; *) echo \"no:\" ;; esac ;;\n" +
                "  *\"radio wifi\"*|*\"connect\"*|*\"disconnect\"*|*\"rescan\"*|*\"wifi\"*)\n" +
                "    echo wifi > /run/nixbox/ctl 2>/dev/null || true ;;\n" +
                "  *) echo \"wifi: connected (Android)\" ;;\n" +
                "esac\n");
            writeExec(new File(bin, "bluetoothctl"),
                "#!/bin/sh\n" +
                "echo bluetooth > /run/nixbox/ctl 2>/dev/null || true\n");
        } catch (IOException e) { Log.w(TAG, "wrappers", e); }
    }
    private static void writeExec(File f, String body) throws IOException {
        Files.write(f.toPath(), body.getBytes()); f.setExecutable(true, false);
    }
    private volatile boolean micOn;
    /** The microphone is on only while a Linux program records. */
    private void mic(String r) {
        try (RandomAccessFile f = new RandomAccessFile(r + "/run/nixbox/mic-wanted", "rw")) { for (int c; (c = f.read()) >= 0;) {
            if (c == '0') micOn = false; else if (c == '1' && !micOn) { micOn = true; new Thread(() -> record(r), "record").start(); } } } catch (IOException e) { Log.w(TAG, "mic", e); }
    }
    @android.annotation.SuppressLint("MissingPermission") private void record(String r) {
        int rate = 48000, size = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT) * 2; byte[] b = new byte[1920]; AudioRecord a = null;
        try (FileOutputStream f = new FileOutputStream(r + "/run/nixbox/mic")) { small(f.getFD()); a = new AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size); a.startRecording(); while (micOn) { int n = a.read(b, 0, b.length); if (n > 0) f.write(b, 0, n); } } catch (Exception e) { Log.w(TAG, "record", e); } finally { if (a != null) a.release(); micOn = false; }
    }
}
