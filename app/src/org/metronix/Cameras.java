package org.metronix;
import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.hardware.display.DisplayManager;
import android.media.*;
import android.os.*;
import android.util.*;
import java.util.*;
import java.util.concurrent.*;

/** The phone's cameras for Linux programs. A camera is on only while a program streams from /dev/video0 or 1. */
final class Cameras implements Runnable {
    private final Context c; private final String path;
    Cameras(Context c, String root) { this.c = c; path = root + "/run/nixbox/camera"; }
    @Override public void run() { for (long s; (s = Native.camera(path)) != -1;) { try { stream(s); } catch (Exception e) { Log.w(Box.TAG, "camera", e); SystemClock.sleep(300); } finally { Native.cameraEnd(s); } } }

    @android.annotation.SuppressLint("MissingPermission") private void stream(long s) throws Exception {
        CameraManager m = c.getSystemService(CameraManager.class); int cam = Native.cameraInfo(s, 0), w = Native.cameraInfo(s, 1), h = Native.cameraInfo(s, 2), face = cam == 0 ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
        String id = null; for (String i : m.getCameraIdList()) if (m.getCameraCharacteristics(i).get(CameraCharacteristics.LENS_FACING) == face) { id = i; break; } if (id == null) throw new Exception("no such camera");
        CameraCharacteristics x = m.getCameraCharacteristics(id); int sensor = x.get(CameraCharacteristics.SENSOR_ORIENTATION), screen = c.getSystemService(DisplayManager.class).getDisplay(0).getRotation() * 90;
        int turn = (cam == 0 ? sensor + screen : sensor - screen + 360) % 360; Size z = size(x, turn % 180 == 0 ? w : h, turn % 180 == 0 ? h : w);
        Log.i(Box.TAG, "camera " + id + ": " + z + " turned " + turn + " to " + w + "x" + h);
        HandlerThread t = new HandlerThread("camera", android.os.Process.THREAD_PRIORITY_DISPLAY); t.start(); Handler hd = new Handler(t.getLooper()); CountDownLatch end = new CountDownLatch(1), closed = new CountDownLatch(1); String[] err = { null }; CameraDevice[] dev = { null };
        ImageReader r = ImageReader.newInstance(z.getWidth(), z.getHeight(), ImageFormat.YUV_420_888, 3);
        r.setOnImageAvailableListener(q -> { try (Image i = q.acquireLatestImage()) { if (i == null || end.getCount() == 0) return; Image.Plane[] p = i.getPlanes();
            if (!Native.cameraFrame(s, p[0].getBuffer(), p[1].getBuffer(), p[2].getBuffer(), p[0].getRowStride(), p[1].getRowStride(), p[1].getPixelStride(), i.getWidth(), i.getHeight(), turn)) end.countDown(); } }, hd);
        try {
            m.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) { dev[0] = d; try {
                    CaptureRequest.Builder b = d.createCaptureRequest(CameraDevice.TEMPLATE_RECORD); b.addTarget(r.getSurface()); Range<Integer> fps = rate(x); if (fps != null) b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fps);
                    d.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR, List.of(new OutputConfiguration(r.getSurface())), hd::post, new CameraCaptureSession.StateCallback() {
                        @Override public void onConfigured(CameraCaptureSession cs) { try { cs.setRepeatingRequest(b.build(), null, hd); } catch (Exception e) { fail(e.toString()); } }
                        @Override public void onConfigureFailed(CameraCaptureSession cs) { fail("not configured"); } })); } catch (Exception e) { fail(e.toString()); } }
                @Override public void onDisconnected(CameraDevice d) { dev[0] = d; fail("taken by another app"); }
                @Override public void onError(CameraDevice d, int e) { dev[0] = d; fail("error " + e); }
                @Override public void onClosed(CameraDevice d) { closed.countDown(); }
                private void fail(String w) { err[0] = w; end.countDown(); } }, hd);
            while (!end.await(200, TimeUnit.MILLISECONDS)) if (!Native.cameraLive(s)) break;
        } finally {
            // the thread of the pictures ends first: they must not be written once the memory is gone
            CountDownLatch done = new CountDownLatch(1); end.countDown(); hd.post(() -> { r.setOnImageAvailableListener(null, null); if (dev[0] != null) dev[0].close(); else closed.countDown(); done.countDown(); });
            done.await(); closed.await(2, TimeUnit.SECONDS); t.quitSafely(); t.join(); r.close(); if (dev[0] != null) dev[0].close(); Log.i(Box.TAG, "camera off");
        }
        if (err[0] != null) throw new Exception(err[0]);
    }
    /** The smallest size that still fills w x h (as the sensor lies), or the largest up to 1920 wide. */
    private static Size size(CameraCharacteristics x, int w, int h) {
        Size best = null, big = null; for (Size s : x.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(ImageFormat.YUV_420_888)) { int a = s.getWidth() * s.getHeight();
            if (s.getWidth() >= w && s.getHeight() >= h && (best == null || a < best.getWidth() * best.getHeight())) best = s; if (s.getWidth() <= 1920 && (big == null || a > big.getWidth() * big.getHeight())) big = s; }
        return best != null && best.getWidth() <= 2560 ? best : big;
    }
    /** Up to 30 pictures a second, and in the dark about 15, not the 7 a photo app would go down to. */
    private static Range<Integer> rate(CameraCharacteristics x) { Range<Integer> b = null; for (Range<Integer> r : x.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)) if (r.getLower() >= 15 && r.getLower() <= 20 && r.getUpper() <= 30 && (b == null || r.getUpper() > b.getUpper() || r.getUpper().equals(b.getUpper()) && r.getLower() < b.getLower())) b = r; return b; }
}
