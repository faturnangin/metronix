#include <dlfcn.h>
#include <jni.h>
#include <stdint.h>

static void *sym(const char *name) {
    static void *lib;
    if (!lib) lib = dlopen("libnbdisplay.so", RTLD_NOW | RTLD_LOCAL);
    return lib ? dlsym(lib, name) : NULL;
}

JNIEXPORT jboolean JNICALL Java_org_metronix_Native_listen(JNIEnv *e, jclass c, jstring path) {
    typedef jboolean (JNICALL *fn_t)(JNIEnv *, jclass, jstring);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_listen");
    return fn ? fn(e, c, path) : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_org_metronix_Native_surface(JNIEnv *e, jclass c, jobject s, jint w, jint h, jint mhz, jint divide) {
    typedef void (JNICALL *fn_t)(JNIEnv *, jclass, jobject, jint, jint, jint, jint);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_surface");
    if (fn) fn(e, c, s, w, h, mhz, divide);
}
JNIEXPORT void JNICALL Java_org_metronix_Native_send(JNIEnv *e, jclass c, jint t, jint a, jint b, jint cc, jint d) {
    typedef void (JNICALL *fn_t)(JNIEnv *, jclass, jint, jint, jint, jint, jint);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_send");
    if (fn) fn(e, c, t, a, b, cc, d);
}
JNIEXPORT jlong JNICALL Java_org_metronix_Native_frames(JNIEnv *e, jclass c) {
    typedef jlong (JNICALL *fn_t)(JNIEnv *, jclass);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_frames");
    return fn ? fn(e, c) : 0;
}
JNIEXPORT jstring JNICALL Java_org_metronix_Native_how(JNIEnv *e, jclass c) {
    typedef jstring (JNICALL *fn_t)(JNIEnv *, jclass);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_how");
    return fn ? fn(e, c) : NULL;
}
JNIEXPORT void JNICALL Java_org_metronix_Native_idle(JNIEnv *e, jclass c, jlongArray cpus) {
    typedef void (JNICALL *fn_t)(JNIEnv *, jclass, jlongArray);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_idle");
    if (fn) fn(e, c, cpus);
}
JNIEXPORT jlong JNICALL Java_org_metronix_Native_camera(JNIEnv *e, jclass c, jstring path) {
    typedef jlong (JNICALL *fn_t)(JNIEnv *, jclass, jstring);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_camera");
    return fn ? fn(e, c, path) : 0;
}
JNIEXPORT jint JNICALL Java_org_metronix_Native_cameraInfo(JNIEnv *e, jclass c, jlong s, jint what) {
    typedef jint (JNICALL *fn_t)(JNIEnv *, jclass, jlong, jint);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_cameraInfo");
    return fn ? fn(e, c, s, what) : 0;
}
JNIEXPORT jboolean JNICALL Java_org_metronix_Native_cameraLive(JNIEnv *e, jclass c, jlong s) {
    typedef jboolean (JNICALL *fn_t)(JNIEnv *, jclass, jlong);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_cameraLive");
    return fn ? fn(e, c, s) : JNI_FALSE;
}
JNIEXPORT jboolean JNICALL Java_org_metronix_Native_cameraFrame(JNIEnv *e, jclass c, jlong s, jobject y, jobject u, jobject v, jint yl, jint cl, jint cs, jint w, jint h, jint turn) {
    typedef jboolean (JNICALL *fn_t)(JNIEnv *, jclass, jlong, jobject, jobject, jobject, jint, jint, jint, jint, jint, jint);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_cameraFrame");
    return fn ? fn(e, c, s, y, u, v, yl, cl, cs, w, h, turn) : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_org_metronix_Native_cameraEnd(JNIEnv *e, jclass c, jlong s) {
    typedef void (JNICALL *fn_t)(JNIEnv *, jclass, jlong);
    static fn_t fn; if (!fn) fn = (fn_t)sym("Java_org_nixbox_Native_cameraEnd");
    if (fn) fn(e, c, s);
}
