package org.metronix;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.ConnectivityManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/** MetroNix start screen: Metro UI dark dashboard, hardware status, settings, and Linux launch. */
public class Start extends Activity {
    // Exact metro/ui dark tokens
    static final int BACK = 0xff0b1220;
    private static final int TOP = 0xff0e1628, CARD = 0xff151f35, SUNKEN = 0xff1a2640, LINE = 0xff263450;
    private static final int INK = 0xffe8eefb, INK2 = 0xffa9b6cf, INK3 = 0xff8b99b5, ACCENT = 0xff4c86f7, WHITE = 0xffffffff, OK = 0xff34d399, WARN = 0xfff59e0b;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private int left = 4;
    private boolean waiting = true, seen;
    private TextView go, note, cpu, gpu, gpuName, memory, battery, news, vkStatus;
    private ProgressBar cpuBar, batteryBar;
    private ScrollView scroll;
    private LinearLayout advanced, drivers, vkToggle;
    private TextView stopBtn;
    private volatile String use = "";
    private final Runnable again = () -> new Thread(this::use, "gpu").start();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        boolean stay = getIntent().getBooleanExtra("stay", false);
        if (Box.linux != null && !stay) { enter(); return; }
        if (stay) waiting = false;
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(TOP);
        getWindow().setNavigationBarColor(BACK);
        setContentView(page());
        getWindow().getInsetsController().setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        if (!Box.ready(this) && getSystemService(ConnectivityManager.class).isActiveNetworkMetered()) waiting = false;
        label();
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); }
    @Override protected void onStart() { super.onStart(); seen = true; ui.post(tick); new Thread(this::watch, "status").start(); }
    @Override protected void onStop() { seen = false; ui.removeCallbacks(tick); super.onStop(); }
    @Override public void onUserInteraction() { if (waiting && go != null) { waiting = false; label(); } }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!waiting || !seen) return;
            label();
            if (left-- <= 0) { waiting = false; enter(); }
            else ui.postDelayed(this, 1000);
        }
    };
    private void label() {
        boolean there = Box.ready(this);
        boolean running = Box.linux != null;
        go.setText((running ? "Resume desktop" : "Start desktop") + (waiting ? "  " + left : ""));
        go.setContentDescription(there ? "Launch MetroNix desktop" : "Install and launch MetroNix desktop");
        note.setText(!there ? "Linux rootfs is not installed yet." : running ? "Linux desktop is running in background." : waiting ? "Auto-starting. Tap anywhere to stay here." : "Ready to launch.");
        if (stopBtn != null) {
            stopBtn.setAlpha(running ? 1f : 0.45f);
            stopBtn.setEnabled(running);
        }
    }
    private void enter() {
        startActivity(new Intent(this, Main.class).putExtra("update", false));
        finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    // ---- Live hardware stats ----
    private void use() {
        String how = Phone.gpu(this);
        use = "Driver: " + (how.equals("cpu") ? "CPU (SwiftShader)" : Phone.driverName(how) + ", Vulkan & OpenGL");
    }
    private void watch() {
        use();
        String name = Phone.gpuName(this), best = Phone.best(this);
        boolean kgsl = Phone.has(this, "kgsl"), vulkan = Phone.has(this, "vulkan");
        ui.post(() -> { drivers(best, kgsl, vulkan); renderVkToggle(); });
        while (seen) {
            int load = Phone.load(), hot = Phone.heat("cpu", "mtktscpu", "tscpu", "big", "little"), ghot = Phone.heat("gpu", "mtktsgpu", "g3d");
            long mhz = Phone.clock();
            String mem = Phone.memory(this);
            Intent b = Phone.battery(this);
            String r = Box.root(this);
            boolean venusUp = new File(r + "/run/nixbox/venus.sock").exists();
            ui.post(() -> {
                cpu.setText((load < 0 ? "…" : load + "% load") + (mhz > 0 ? "  ·  " + mhz + " MHz" : "") + (hot > 0 ? "  ·  " + hot + " °C" : ""));
                cpuBar.setProgress(Math.max(load, 0), true);
                gpuName.setText(name);
                gpu.setText(use + (ghot > 0 ? "  ·  " + ghot + " °C" : ""));
                memory.setText(mem);
                if (vkStatus != null) {
                    vkStatus.setText("Mesa Venus: " + (venusUp ? "UP" : "idle") + "   ·   Turnip: " + (kgsl ? "available" : "n/a") + "   ·   Zero-copy AHB DMA-BUF");
                    vkStatus.setTextColor(venusUp ? OK : INK3);
                }
                if (b != null) {
                    battery.setText(Phone.percent(b) + "%  ·  " + Phone.state(b).toLowerCase(Locale.ROOT) + "  ·  " + b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10 + " °C");
                    batteryBar.setProgress(Phone.percent(b));
                }
                label();
            });
            SystemClock.sleep(1000);
        }
    }

    // ---- Metro UI Helpers ----
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private GradientDrawable card(int fill, int stroke, float r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(r));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }
    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(LINE);
        return v;
    }
    private TextView text(String s, float size, int color, boolean medium) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return t;
    }
    private TextView sectionLabel(String s) {
        TextView t = text(s.toUpperCase(Locale.ROOT), 11, INK3, true);
        t.setLetterSpacing(0.08f);
        return t;
    }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private static LinearLayout.LayoutParams wide(int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = top; return p; }
    private ProgressBar bar(int tint) {
        ProgressBar p = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        p.setMax(100);
        p.setProgressTintList(ColorStateList.valueOf(tint));
        p.setProgressBackgroundTintList(ColorStateList.valueOf(SUNKEN));
        return p;
    }
    private TextView button(String s) {
        TextView b = text(s, 13.5f, INK, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(44));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x284c86f7), card(SUNKEN, LINE, 4), null));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }
    private LinearLayout row(View... v) {
        LinearLayout r = new LinearLayout(this);
        for (int i = 0; i < v.length; i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            if (i > 0) p.leftMargin = dp(8);
            r.addView(v[i], p);
        }
        return r;
    }
    private LinearLayout tile(String eyebrow, View... body) {
        LinearLayout c = column();
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(card(CARD, LINE, 4));
        TextView e = sectionLabel(eyebrow);
        c.addView(e);
        for (View v : body) c.addView(v, wide(dp(6)));
        return c;
    }
    private TextView launch() {
        TextView b = text("", 14, WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(44));
        b.setPadding(dp(16), 0, dp(18), 0);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40ffffff), card(ACCENT, 0, 4), null));
        b.setFontFeatureSettings("tnum");
        Drawable i = getDrawable(R.drawable.launch);
        i.setBounds(0, 0, dp(18), dp(18));
        b.setCompoundDrawablesRelative(i, null, null, null);
        b.setCompoundDrawablePadding(dp(8));
        b.setOnClickListener(v -> enter());
        return b;
    }

    private View page() {
        String version = "";
        try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { }

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setBackgroundColor(TOP);
        nav.setPadding(dp(24), dp(12), dp(24), dp(12));

        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.icon);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(28), dp(28));
        mp.rightMargin = dp(10);
        nav.addView(mark, mp);

        TextView brand = text("MetroNix", 16, INK, true);
        nav.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        go = launch();
        nav.addView(go, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout p = column();
        p.setPadding(dp(24), dp(24), dp(24), dp(36));

        TextView ey = text("WAYLAND DESKTOP  ·  NIRI  ·  MESA VENUS", 11, INK3, true);
        ey.setLetterSpacing(0.09f);
        p.addView(ey);
        TextView h1 = text("Linux desktop on " + Phone.model(), 30, INK, false);
        h1.setLetterSpacing(-0.03f);
        p.addView(h1, wide(dp(6)));
        note = text("", 14, INK2, false);
        p.addView(note, wide(dp(4)));

        LinearLayout r1 = row(
            tile("Device", text(Phone.model(), 16, INK, true), text("Android " + Build.VERSION.RELEASE + " · " + Phone.chip(), 13, INK2, false)),
            tile("Processor", text(Phone.cores(), 16, INK, true), cpu = text("…", 13, INK2, false), cpuBar = bar(ACCENT))
        );
        LinearLayout r2 = row(
            tile("GPU & Backend", gpuName = text("…", 16, INK, true), gpu = text("…", 13, INK2, false)),
            tile("Memory & Battery", memory = text("…", 14, INK, false), battery = text("…", 13, INK2, false), batteryBar = bar(OK))
        );
        p.addView(r1, wide(dp(20)));
        p.addView(r2, wide(dp(10)));

        // Settings toggle (no GitHub update checks)
        TextView more = text("Settings  ＋", 14, INK, true);
        more.setGravity(Gravity.CENTER_VERTICAL);
        more.setMinHeight(dp(50));
        more.setPadding(dp(16), 0, dp(16), 0);
        more.setBackground(card(CARD, LINE, 4));
        more.setOnClickListener(v -> {
            boolean open = advanced.getVisibility() != View.VISIBLE;
            advanced.setVisibility(open ? View.VISIBLE : View.GONE);
            more.setText(open ? "Settings  －" : "Settings  ＋");
            if (open) scroll.post(() -> scroll.smoothScrollTo(0, advanced.getTop()));
        });
        p.addView(more, wide(dp(16)));

        advanced = settings();
        advanced.setVisibility(View.GONE);
        p.addView(advanced, wide(dp(8)));

        TextView foot = text("MetroNix " + version + "  ·  niri + Waybar + Mesa Venus / Turnip", 12, INK3, false);
        p.addView(foot, wide(dp(20)));

        LinearLayout mid = column();
        mid.addView(p, new LinearLayout.LayoutParams(-1, -2));
        FrameLayout center = new FrameLayout(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL);
        center.addView(mid, lp);

        scroll = new ScrollView(this);
        scroll.addView(center);

        LinearLayout root = column();
        root.setBackgroundColor(BACK);
        root.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        root.addView(divider(), new LinearLayout.LayoutParams(-1, dp(1)));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        root.setOnApplyWindowInsetsListener((v, i) -> {
            Insets x = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            nav.setPadding(x.left + dp(20), x.top + dp(12), x.right + dp(20), dp(12));
            mid.setPadding(x.left, 0, x.right, x.bottom);
            return i;
        });
        return root;
    }

    private void choice(LinearLayout in, String title, String key, Object[] values, String[] names, Object def) {
        in.addView(sectionLabel(title), wide(dp(16)));
        TextView[] all = new TextView[names.length];
        Object now = Settings.of(this).getAll().get(key);
        if (now == null) now = def;
        for (int i = 0; i < names.length; i++) {
            int k = i;
            all[i] = button(names[i]);
            all[i].setTextSize(12.5f);
            all[i].setOnClickListener(v -> {
                SharedPreferences.Editor e = Settings.of(this).edit();
                if (values[k] instanceof Integer) e.putInt(key, (Integer) values[k]);
                else e.putString(key, (String) values[k]);
                e.apply();
                mark(all, k);
                if (Box.linux != null) news.setText("Applied on next Linux start.");
                label();
            });
        }
        for (int i = 0; i < names.length; i++) if (values[i].equals(now)) mark(all, i);
        in.addView(row(all), wide(dp(8)));
    }

    private void renderVkToggle() {
        if (vkToggle == null) return;
        vkToggle.removeAllViews();
        TextView desc = text(
            "Default Android (Vulkan) uses upstream Mesa Venus + AHardwareBuffer zero-copy DMA-BUF across Adreno, Mali, and other GPUs. Turnip remains optional for Snapdragon.",
            12, INK2, false);
        vkToggle.addView(desc, wide(dp(4)));
    }

    private void drivers(String best, boolean kgsl, boolean vulkan) {
        String[] key = { "auto", "cpu", "vulkan", "kgsl" };
        String[] name = { "Automatic  ·  " + Phone.driverName(best), "CPU", "Default Android (Vulkan)", "Turnip" };
        String[] about = {
            "Picks Default Android (Vulkan) when available for cross-device stability.",
            "Software rendering on CPU (SwiftShader). Fallback if GPU rendering shows artifacts.",
            vulkan ? "Android built-in Vulkan via Mesa Venus + zero-copy AHB DMA-BUF. Works without Turnip." : "Requires bundled libvenus.so.",
            kgsl ? "Optional native Snapdragon/Adreno driver via /dev/kgsl-3d0." : "Unavailable on this chip."
        };
        boolean[] can = { true, true, vulkan, kgsl };
        String now = Settings.of(this).getString("gpu", "auto");
        if (now.equals("virgl")) now = "vulkan";
        drivers.removeAllViews();
        for (int i = 0; i < key.length; i++) {
            String k = key[i];
            boolean on = k.equals(now);
            LinearLayout r = column();
            r.setPadding(dp(14), dp(10), dp(14), dp(10));
            r.setBackground(card(on ? ACCENT : SUNKEN, on ? 0 : LINE, 4));
            r.setAlpha(can[i] ? 1f : 0.45f);
            r.setEnabled(can[i]);
            r.addView(text(name[i], 13.5f, on ? WHITE : INK, true));
            r.addView(text(about[i], 12, on ? 0xffdbeafe : INK2, false));
            if (can[i]) r.setOnClickListener(v -> {
                Settings.of(this).edit().putString("gpu", k).apply();
                drivers(best, kgsl, vulkan);
                again.run();
                if (Box.linux != null) news.setText("Applied on next Linux start.");
            });
            drivers.addView(r, wide(dp(6)));
        }
    }

    private void mark(TextView[] all, int on) {
        for (int i = 0; i < all.length; i++) {
            all[i].setTextColor(i == on ? WHITE : INK);
            all[i].setBackground(card(i == on ? ACCENT : SUNKEN, i == on ? 0 : LINE, 4));
            all[i].setSelected(i == on);
        }
    }

    private LinearLayout settings() {
        LinearLayout c = column();
        c.setPadding(dp(18), dp(4), dp(18), dp(18));
        c.setBackground(card(CARD, LINE, 4));

        android.util.DisplayMetrics d = new android.util.DisplayMetrics();
        getDisplay().getRealMetrics(d);
        int w = d.widthPixels, h = d.heightPixels;
        choice(c, "Resolution", "scale", new Object[] { 1, 2 }, new String[] { "0.5×  " + w / 2 + " × " + h / 2 + " (Fast)", "1×  " + w + " × " + h + " (Sharp)" }, 2);
        choice(c, "UI Scaling", "ui_scale", new Object[] { "1.0", "1.25", "1.5", "2.0" }, new String[] { "1.0×", "1.25×", "1.5×", "2.0×" }, Settings.uiScale(this));

        List<Object> v = new ArrayList<>(List.of(0));
        List<String> n = new ArrayList<>(List.of("Max"));
        for (float r : Settings.rates(getDisplay())) if (r >= 59f && !v.contains(Math.round(r))) { v.add(Math.round(r)); n.add(Math.round(r) + " Hz"); }
        choice(c, "Refresh rate", "fps", v.toArray(), n.toArray(new String[0]), 0);

        c.addView(divider(), wide(dp(16)));
        c.addView(sectionLabel("Native Vulkan Backend (PocketNT-style)"), wide(dp(14)));
        vkToggle = column();
        c.addView(vkToggle);
        vkStatus = text("Mesa Venus: …   ·   Turnip: …   ·   niri scrollable-tiling", 12, INK3, false);
        c.addView(vkStatus, wide(dp(6)));

        c.addView(divider(), wide(dp(16)));
        c.addView(sectionLabel("Desktop GPU Driver (Wayland / Chromium)"), wide(dp(14)));
        drivers = column();
        c.addView(drivers, wide(dp(2)));

        c.addView(divider(), wide(dp(16)));
        c.addView(sectionLabel("Session & Diagnostics"), wide(dp(14)));
        TextView copy = button("Copy log report"), send = button("Share log report");
        stopBtn = button("Stop Linux");
        stopBtn.setTextColor(0xfffca5a5);
        copy.setOnClickListener(x -> Report.copy(this));
        send.setOnClickListener(x -> Report.share(this));
        stopBtn.setOnClickListener(x -> {
            startService(new Intent(this, Box.class).setAction("stop"));
            news.setText("Stopping Linux session…");
        });
        c.addView(row(copy, send, stopBtn), wide(dp(8)));

        news = text("Linux rootfs: " + (Box.ready(this) ? "installed (" + Box.version(this) + ")" : "not installed") + "  ·  Display: nixbox-wl v7 (4T NEON-64)", 12, INK3, false);
        c.addView(news, wide(dp(10)));
        return c;
    }
}
