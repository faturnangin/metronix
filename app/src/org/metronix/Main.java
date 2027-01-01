package org.metronix;
import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

/** The desktop, one X pixel to one pixel of the phone. */
public class Main extends Activity implements SurfaceHolder.Callback {
    static volatile Main current; static volatile float brightness = -1f; private Screen view; private TextView text; private LinearLayout help; private final Map<Integer, Integer> fingers = new HashMap<>(); private int buttons;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); current = this; if (brightness >= 0f) applyBrightness(brightness); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); view = new Screen(this); view.getHolder().addCallback(this);
        text = new TextView(this); text.setTextColor(0xffffffff); text.setTextSize(18); text.setGravity(Gravity.CENTER);
        FrameLayout f = new FrameLayout(this); f.addView(view); LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER); int pad = (int) (24 * getResources().getDisplayMetrics().density); c.setPadding(pad, pad, pad, pad); c.addView(text);
        help = new LinearLayout(this); help.setGravity(Gravity.CENTER); Button copy = new Button(this), share = new Button(this); copy.setText("Copy report"); share.setText("Share report"); copy.setOnClickListener(v -> Report.copy(this)); share.setOnClickListener(v -> Report.share(this)); help.addView(copy); help.addView(share); c.addView(help);
        f.addView(c); setContentView(f); view.requestFocus();
        getWindow().setDecorFitsSystemWindows(false); hideBars(); Box.onStatus = () -> { text.setText(Box.status); text.setVisibility(Box.status.isEmpty() ? View.GONE : View.VISIBLE); help.setVisibility(Box.trouble && !Box.status.isEmpty() ? View.VISIBLE : View.GONE); }; Box.onStatus.run();
        List<String> want = new ArrayList<>(); for (String p : new String[] { "android.permission.RECORD_AUDIO", "android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS" }) if (checkSelfPermission(p) != 0) want.add(p);
        if (!want.isEmpty()) requestPermissions(want.toArray(new String[0]), 1); else begin();
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::toggleKeyboard);
    }
    /** "Settings" in the notification: the start page, in front of the desktop. */
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (i.getBooleanExtra("settings", false)) startActivity(new Intent(this, Start.class).putExtra("stay", true)); }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { begin(); }
    private void begin() {
        startForegroundService(new Intent(this, Box.class).putExtra("update", getIntent().getBooleanExtra("update", false)));
        if (!Environment.isExternalStorageManager() && !getPreferences(0).getBoolean("asked", false)) { getPreferences(0).edit().putBoolean("asked", true).apply(); try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))); } catch (ActivityNotFoundException e) { } }
    }
    static void setBrightness(float v) {
        brightness = Math.max(0.02f, Math.min(1.0f, v));
        Main m = current;
        if (m != null) m.runOnUiThread(() -> m.applyBrightness(brightness));
    }
    private void applyBrightness(float v) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = v;
        getWindow().setAttributes(lp);
    }
    static void openPanel(Context ctx, String action) {
        Intent i = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { ctx.startActivity(i); } catch (Exception e) {
            try { ctx.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
        }
    }
    @SuppressWarnings("deprecation")
    private void hideBars() {
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        w.setNavigationBarColor(0x00000000);
        w.setStatusBarColor(0x00000000);
        w.setNavigationBarContrastEnforced(false);
        w.getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );
        WindowInsetsController c = w.getInsetsController();
        if (c != null) {
            c.hide(WindowInsets.Type.systemBars() | WindowInsets.Type.navigationBars() | WindowInsets.Type.captionBar());
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }
    @Override protected void onResume() { super.onResume(); hideBars(); }
    @Override public void onWindowFocusChanged(boolean f) { if (f) { hideBars(); Clip.give(this); view.postDelayed(() -> Clip.give(this), 400); } }
    private void toggleKeyboard() { InputMethodManager m = getSystemService(InputMethodManager.class); WindowInsets i = view.getRootWindowInsets(); if (i != null && i.isVisible(WindowInsets.Type.ime())) m.hideSoftInputFromWindow(view.getWindowToken(), 0); else { view.requestFocus(); m.showSoftInput(view, 0); } }
    @Override public void surfaceCreated(SurfaceHolder h) { }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) { Native.surface(h.getSurface(), w, ht, (int) (Settings.rate(this, getDisplay()) * 1000), Settings.divide(this)); }
    @Override public void surfaceDestroyed(SurfaceHolder h) { Native.surface(null, 0, 0, 0, 1); }

    private boolean key(int code, KeyEvent e, boolean down) {
        int s = e.getScanCode() > 0 && e.getDevice() != null && !e.getDevice().isVirtual() ? e.getScanCode() : Keys.linux(code); if (s <= 0) return false;
        boolean soft = e.getDevice() == null || e.getDevice().isVirtual(); if (soft && down && e.isShiftPressed()) Native.send(Native.KEY, 42, 1, 0, 0); if (soft && down && e.isCtrlPressed()) Native.send(Native.KEY, 29, 1, 0, 0);
        Native.send(Native.KEY, s, down ? 1 : 0, 0, 0); if (soft && !down) { if (e.isShiftPressed()) Native.send(Native.KEY, 42, 0, 0, 0); if (e.isCtrlPressed()) Native.send(Native.KEY, 29, 0, 0, 0); } return true;
    }
    private static boolean ours(int c) { return c == KeyEvent.KEYCODE_VOLUME_UP || c == KeyEvent.KEYCODE_VOLUME_DOWN || c == KeyEvent.KEYCODE_VOLUME_MUTE || c == KeyEvent.KEYCODE_POWER || c == KeyEvent.KEYCODE_BACK || c == KeyEvent.KEYCODE_HOME; }
    @Override public boolean dispatchKeyEvent(KeyEvent e) { if (!ours(e.getKeyCode()) && (e.getRepeatCount() > 0 || key(e.getKeyCode(), e, e.getAction() == KeyEvent.ACTION_DOWN))) return true; return super.dispatchKeyEvent(e); }

    private class Screen extends SurfaceView {
        Screen(Context c) { super(c); setFocusable(true); setFocusableInTouchMode(true); setPointerIcon(PointerIcon.getSystemIcon(c, PointerIcon.TYPE_NULL)); }
        @Override public boolean onCheckIsTextEditor() { return true; }
        @Override public InputConnection onCreateInputConnection(EditorInfo i) {
            i.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; i.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN;
            return new BaseInputConnection(this, false) {
                @Override public boolean commitText(CharSequence s, int p) { KeyEvent[] ev = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(s.toString().toCharArray()); if (ev != null) for (KeyEvent e : ev) { int c = Keys.linux(e.getKeyCode()); if (c > 0) Native.send(Native.KEY, c, e.getAction() == KeyEvent.ACTION_DOWN ? 1 : 0, 0, 0); } return true; }
                @Override public boolean deleteSurroundingText(int b, int a) { for (int k = 0; k < b; k++) { Native.send(Native.KEY, 14, 1, 0, 0); Native.send(Native.KEY, 14, 0, 0, 0); } return true; }
            };
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.isFromSource(InputDevice.SOURCE_MOUSE)) return mouse(e);
            int a = e.getActionMasked(), i = e.getActionIndex();
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) touch(0, e, i);
            else if (a == MotionEvent.ACTION_MOVE) for (int k = 0; k < e.getPointerCount(); k++) touch(1, e, k);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_POINTER_UP) touch(2, e, i);
            else if (a == MotionEvent.ACTION_CANCEL) for (int k = 0; k < e.getPointerCount(); k++) touch(2, e, k);
            return true;
        }
        private int flipY(float rawY) { int h = getHeight(); int y = Math.round(rawY); return h > 0 ? Math.max(0, Math.min(h - 1, h - 1 - y)) : y; }
        private void touch(int what, MotionEvent e, int i) {
            int id = e.getPointerId(i), x = Math.round(e.getX(i)), y = flipY(e.getY(i)), at = y << 16 | x & 0xffff; Integer was = fingers.get(id);
            if (what == 1 && was != null && was == at) return; if (what == 2) fingers.remove(id); else fingers.put(id, at); Native.send(Native.TOUCH, what, id, x, y);
        }
        @Override public boolean onGenericMotionEvent(MotionEvent e) { return e.isFromSource(InputDevice.SOURCE_MOUSE) ? mouse(e) : super.onGenericMotionEvent(e); }
        private boolean mouse(MotionEvent e) {
            Native.send(Native.MOVE, Math.round(e.getX()), flipY(e.getY()), 0, 0);
            if (e.getActionMasked() == MotionEvent.ACTION_SCROLL) Native.send(Native.SCROLL, Math.round(e.getAxisValue(MotionEvent.AXIS_HSCROLL) * 120), Math.round(-e.getAxisValue(MotionEvent.AXIS_VSCROLL) * 120), 0, 0);
            int now = e.getButtonState(), ch = now ^ buttons; buttons = now; int[][] m = { { MotionEvent.BUTTON_PRIMARY, 1 }, { MotionEvent.BUTTON_TERTIARY, 2 }, { MotionEvent.BUTTON_SECONDARY, 3 } };
            for (int[] b : m) if ((ch & b[0]) != 0) Native.send(Native.BUTTON, b[1], (now & b[0]) != 0 ? 1 : 0, 0, 0); return true;
        }
    }
}
