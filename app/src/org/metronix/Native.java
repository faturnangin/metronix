package org.metronix;
import android.view.Surface;
final class Native {
    static { System.loadLibrary("mxdisplay"); }
    /** Listens for the X server at this socket. */
    static native boolean listen(String path);
    /** The surface to show on, or null while there is none; Linux gets one pixel for this many of it, each way. */
    static native void surface(Surface s, int w, int h, int mhz, int divide);
    static native void send(int type, int a, int b, int c, int d);
    static native long frames();
    /** How pictures reach the screen, or why they do not. */
    static native String how();
    /** Fills in how long each processor has slept since the start, in microseconds; -1 where that is hidden. */
    static native void idle(long[] cpus);
    /** Waits for a program that streams from a camera, and what it wants: 0 which camera, 1 width, 2 height. */
    static native long camera(String path);
    static native int cameraInfo(long s, int what);
    static native boolean cameraLive(long s);
    static native boolean cameraFrame(long s, java.nio.ByteBuffer y, java.nio.ByteBuffer u, java.nio.ByteBuffer v, int yLine, int cLine, int cStep, int w, int h, int turn);
    static native void cameraEnd(long s);
    static final int TOUCH = 2, MOVE = 3, REL = 4, BUTTON = 5, SCROLL = 6, KEY = 7;
}
