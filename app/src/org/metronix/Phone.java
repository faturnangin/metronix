package org.metronix;
import android.app.ActivityManager;
import android.content.*;
import android.os.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** What the phone is and how it is doing, from what Android lets an app read. */
final class Phone {
    static String read(String path) { try { return new String(Files.readAllBytes(Paths.get(path))).trim(); } catch (IOException | RuntimeException e) { return ""; } }
    static long number(String path) { try { return Long.parseLong(read(path)); } catch (NumberFormatException e) { return -1; } }
    static String model() { String m = Build.MANUFACTURER; return m.substring(0, 1).toUpperCase(Locale.ROOT) + m.substring(1) + " " + Build.MODEL; }
    static String maker() { return Build.SOC_MANUFACTURER.equals("QTI") ? "Qualcomm" : Build.SOC_MANUFACTURER; }
    static String chip() { return Build.SOC_MODEL.equals(Build.UNKNOWN) ? Build.HARDWARE : maker() + " " + Build.SOC_MODEL; }

    private static final String[][] CORES = { { "0xd03", "A53" }, { "0xd04", "A35" }, { "0xd05", "A55" }, { "0xd07", "A57" }, { "0xd08", "A72" }, { "0xd09", "A73" }, { "0xd0a", "A75" }, { "0xd0b", "A76" }, { "0xd0d", "A77" }, { "0xd41", "A78" }, { "0xd44", "X1" },
        { "0xd46", "A510" }, { "0xd47", "A710" }, { "0xd48", "X2" }, { "0xd4d", "A715" }, { "0xd4e", "X3" }, { "0xd80", "A520" }, { "0xd81", "A720" }, { "0xd82", "X4" }, { "0xd85", "X925" }, { "0xd87", "A725" } };
    /** Such as "4× A78 + 4× A55", the fast ones first. */
    static String cores() {
        Map<String, Integer> n = new LinkedHashMap<>();
        for (String l : read("/proc/cpuinfo").split("\n")) if (l.startsWith("CPU part")) { String id = l.substring(l.indexOf(':') + 1).trim(), name = "cores"; for (String[] c : CORES) if (c[0].equals(id)) name = c[1]; n.merge(name, 1, Integer::sum); }
        List<String> all = new ArrayList<>(); n.forEach((k, v) -> all.add(0, v + "× " + k)); return all.isEmpty() ? Runtime.getRuntime().availableProcessors() + " cores" : String.join(" + ", all);
    }
    /** The highest clock among the processors right now, in MHz. */
    static long clock() { long top = -1; for (int i = 0; i < 32; i++) { long v = number("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq"); if (v < 0 && i >= Runtime.getRuntime().availableProcessors()) break; top = Math.max(top, v / 1000); } return top; }
    private static long[] idle; private static long at;
    /** How busy the processors were since the last call, in percent; -1 at first. */
    static synchronized int load() {
        long[] now = new long[Runtime.getRuntime().availableProcessors()]; Native.idle(now); long t = SystemClock.elapsedRealtimeNanos() / 1000, sum = 0; int n = 0;
        if (idle != null) for (int i = 0; i < now.length; i++) if (now[i] >= 0 && idle[i] >= 0) { sum += Math.max(0, Math.min(t - at, now[i] - idle[i])); n++; }
        int r = n == 0 ? -1 : (int) (100 - sum * 100 / n / Math.max(1, t - at)); idle = now; at = t; return r;
    }
    /** The hottest sensor whose name starts with one of these, in degrees; -1 without one. */
    static int heat(String... names) {
        int top = -1; for (int i = 0; i < 120; i++) { String z = "/sys/class/thermal/thermal_zone" + i, type = read(z + "/type"); if (type.isEmpty()) { if (!new File(z).exists()) break; continue; }
            for (String n : names) if (type.toLowerCase(Locale.ROOT).startsWith(n)) { long v = number(z + "/temp"); if (v > 1000 && v < 150000) top = Math.max(top, (int) (v / 1000)); } } return top;
    }

    /** kgsl: Linux drives a Qualcomm GPU itself. vulkan: Android's Vulkan draws for Linux via Mesa Venus. cpu: software. */
    static String gpu(Context c) {
        String want = Settings.of(c).getString("gpu", "auto");
        if (want.equals("virgl")) want = "vulkan";
        return want.equals("cpu") || want.equals("vulkan") && has(c, want) || want.equals("kgsl") && has(c, want) ? want : best(c);
    }
    /** Default to Android Vulkan (Mesa Venus) for cross-device stability; Turnip (kgsl) and CPU remain selectable. */
    static String best(Context c) { return has(c, "vulkan") ? "vulkan" : has(c, "kgsl") ? "kgsl" : "cpu"; }
    static boolean has(Context c, String driver) {
        if (driver.equals("vulkan")) return new File(c.getApplicationInfo().nativeLibraryDir, "libvenus.so").exists();
        if (!driver.equals("kgsl")) return true;
        try (RandomAccessFile f = new RandomAccessFile("/dev/kgsl-3d0", "rw")) { return true; } catch (IOException e) { return false; }
    }
    static String driverName(String driver) { return driver.equals("kgsl") ? "Turnip" : driver.equals("vulkan") ? "Default Android (Vulkan)" : "CPU"; }
    private static String android; static volatile String answer = "";
    /** Android Vulkan availability probe (via bundled libvenus.so). */
    static synchronized String androidGpu(Context c) {
        if (android == null) {
            File venus = new File(c.getApplicationInfo().nativeLibraryDir, "libvenus.so");
            if (venus.exists()) { android = "Android Vulkan (Venus)"; answer = "libvenus.so present"; }
            else { android = ""; answer = "libvenus.so missing"; }
        }
        return android;
    }
    static String gpuName(Context c) { String m = read("/sys/class/kgsl/kgsl-3d0/gpu_model"); if (!m.isEmpty()) return m.replaceFirst("(?i)^Adreno(\\d{3}).*", "Qualcomm Adreno $1"); String n = androidGpu(c); return n.isEmpty() ? "Unknown GPU" : n; }

    static String memory(Context c) { ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo(); c.getSystemService(ActivityManager.class).getMemoryInfo(m); return String.format(Locale.ROOT, "%.1f of %.1f GB used", (m.totalMem - m.availMem) / 1e9, m.totalMem / 1e9); }

    static Intent battery(Context c) { return c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); }
    static int percent(Intent b) { return b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)); }
    static String state(Intent b) { switch (b.getIntExtra(BatteryManager.EXTRA_STATUS, 1)) { case 2: return "Charging"; case 3: return "Discharging"; case 4: return "Not charging"; case 5: return "Full"; default: return "Unknown"; } }
    private static final Map<String, String> written = new HashMap<>();
    /** The battery where Linux programs look for it, /sys/class/power_supply; Android hides the real files. */
    static void batteryFiles(Context c, String root) {
        Intent b = battery(c); if (b == null) return; BatteryManager m = c.getSystemService(BatteryManager.class); String d = root + "/usr/lib/nixbox/sys/class/power_supply/";
        long amps = m.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW), charge = m.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        Object[][] f = { { "BAT0/type", "Battery" }, { "BAT0/scope", "System" }, { "BAT0/present", b.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ? 1 : 0 }, { "BAT0/capacity", percent(b) }, { "BAT0/status", state(b) },
            { "BAT0/technology", b.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) }, { "BAT0/voltage_now", b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) * 1000L }, { "BAT0/temp", b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) },
            { "BAT0/current_now", amps == Long.MIN_VALUE ? null : amps }, { "BAT0/charge_now", charge > 0 ? charge : null }, { "BAT0/manufacturer", Build.MANUFACTURER }, { "BAT0/model_name", Build.MODEL },
            { "AC/type", "Mains" }, { "AC/online", b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0 ? 1 : 0 } };
        for (Object[] x : f) { String v = "" + x[1]; if (x[1] == null || v.equals(written.get(x[0]))) continue;
            File p = new File(d + x[0]), t = new File(root + "/run/nixbox/battery.tmp"); p.getParentFile().mkdirs();
            try { Files.write(t.toPath(), (v + "\n").getBytes()); if (t.renameTo(p)) written.put((String) x[0], v); } catch (IOException e) { } }
    }
}
