/*
 * dtmb_jni.c —— DTMB JNI 桥接层
 *
 * Java 侧对应：com.tvbox.desktop.dtmb.DtmbJniBackend
 *
 * 职责：
 *   1) 运行时 dlopen 探测电视厂商的 DTMB 库（libdtmb.so 等），
 *      解析出统一函数表 dtmb_hal_t；
 *   2) 探测不到时使用内置 stub（见 dtmb_hal.h）；
 *   3) 把 Java 的 nativeOpen/nativeTune/... 调用转发给 HAL。
 *
 * ★ 预留接口：换一块电视主板 / 换一家解调方案商时，
 *   只需要在 load_vendor_hal() 里补充库名与符号名即可。
 */

#include <jni.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <unistd.h>
#include <string.h>
#include <pthread.h>

#include "dtmb_hal.h"

#define TAG "DTMB-JNI"
#define jlog(fmt, ...) __android_log_print(ANDROID_LOG_INFO, TAG, fmt, ##__VA_ARGS__)

/* ------------------------------------------------------------------ */
/* 厂商库探测                                                           */
/* ------------------------------------------------------------------ */

/* 常见厂商 DTMB 库名（按探测优先级排列），可按平台增删 */
static const char *VENDOR_LIBS[] = {
    "libdtmb.so",        /* 通用 */
    "libdtmbapi.so",     /* MStar/晨星系常见 */
    "libdttv.so",        /* 部分 Amlogic 方案 */
    "libtvserver.so",    /* 部分海思/联咏方案 */
    "libtvinput.so",
    NULL
};

/* 函数符号名：先查统一前缀 dtmb_*，再查厂商旧式前缀（按需扩展） */
static const char *SYM_OPEN[]  = { "dtmb_open",  "Dtmb_Open",  NULL };
static const char *SYM_CLOSE[] = { "dtmb_close", "Dtmb_Close", NULL };
static const char *SYM_TUNE[]  = { "dtmb_tune",  "Dtmb_Tune",  NULL };
static const char *SYM_SPREVIEW[] = { "dtmb_start_preview", "Dtmb_StartPreview", NULL };
static const char *SYM_SPREVIEW_END[] = { "dtmb_stop_preview", "Dtmb_StopPreview", NULL };
static const char *SYM_SCAN[]  = { "dtmb_scan",  "Dtmb_Scan",  NULL };
static const char *SYM_SIGNAL[] = { "dtmb_get_signal", "Dtmb_GetSignal", NULL };

static void *g_hal_lib = NULL;          /* dlopen 句柄 */
static dtmb_hal_t g_hal;                /* 当前使用的函数表 */
static pthread_once_t g_hal_once = PTHREAD_ONCE_INIT;

static void *resolve(const char **names)
{
    if (!g_hal_lib) return NULL;
    for (int i = 0; names[i]; i++) {
        void *p = dlsym(g_hal_lib, names[i]);
        if (p) return p;
    }
    return NULL;
}

static void load_vendor_hal(void)
{
    memset(&g_hal, 0, sizeof(g_hal));

    for (int i = 0; VENDOR_LIBS[i]; i++) {
        void *lib = dlopen(VENDOR_LIBS[i], RTLD_NOW | RTLD_LOCAL);
        if (!lib) continue;

        void *op = resolve(SYM_OPEN);
        void *cl = resolve(SYM_CLOSE);
        void *tn = resolve(SYM_TUNE);
        if (!op || !cl || !tn) {
            jlog("vendor lib %s found but incomplete, trying next", VENDOR_LIBS[i]);
            dlclose(lib);
            continue;
        }

        g_hal_lib = lib;
        g_hal.name          = VENDOR_LIBS[i];
        g_hal.open          = (int (*)(void)) op;
        g_hal.close         = (int (*)(void)) cl;
        g_hal.tune          = (int (*)(int, int)) tn;
        g_hal.start_preview = resolve(SYM_SPREVIEW)
                                ? (int (*)(void *)) resolve(SYM_SPREVIEW) : NULL;
        g_hal.stop_preview  = resolve(SYM_SPREVIEW_END)
                                ? (int (*)(void)) resolve(SYM_SPREVIEW_END) : NULL;
        g_hal.scan          = resolve(SYM_SCAN) ? (int (*)(int)) resolve(SYM_SCAN) : NULL;
        g_hal.get_signal    = resolve(SYM_SIGNAL)
                                ? (int (*)(dtmb_signal_t *)) resolve(SYM_SIGNAL) : NULL;

        jlog("vendor DTMB HAL loaded: %s", g_hal.name);
        return;
    }

    /* 没找到厂商库 → 内置 stub */
    g_hal.name          = HAL_STUB.name;
    g_hal.open          = HAL_STUB.open;
    g_hal.close         = HAL_STUB.close;
    g_hal.tune          = HAL_STUB.tune;
    g_hal.start_preview = HAL_STUB.start_preview;
    g_hal.stop_preview  = HAL_STUB.stop_preview;
    g_hal.scan          = HAL_STUB.scan;
    g_hal.get_signal    = HAL_STUB.get_signal;
    jlog("vendor DTMB HAL not found, using builtin stub");
}

static const dtmb_hal_t *hal(void)
{
    pthread_once(&g_hal_once, load_vendor_hal);
    return &g_hal;
}

/* ------------------------------------------------------------------ */
/* JNI 导出函数                                                         */
/* ------------------------------------------------------------------ */

static JavaVM *g_vm = NULL;

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *reserved)
{
    g_vm = vm;
    /* 预加载函数表（首次调用时实际探测） */
    pthread_once(&g_hal_once, load_vendor_hal);
    return JNI_VERSION_1_4;
}

JNIEXPORT void JNI_OnUnload(JavaVM *vm, void *reserved)
{
    if (g_hal_lib) { dlclose(g_hal_lib); g_hal_lib = NULL; }
}

/*
 * Class: com.tvbox.desktop.dtmb.DtmbJniBackend
 * 返回当前 HAL 来源描述："libdtmb.so" / "stub"
 */
JNIEXPORT jstring JNICALL
Java_com_tvbox_desktop_dtmb_DtmbJniBackend_nativeBackendName(JNIEnv *env, jclass thiz)
{
    return (*env)->NewStringUTF(env, hal()->name ? hal()->name : "unknown");
}

JNIEXPORT jboolean JNICALL
Java_com_tvbox_desktop_dtmb_DtmbJniBackend_nativeOpen(JNIEnv *env, jclass thiz)
{
    return hal()->open() == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_tvbox_desktop_dtmb_DtmbJniBackend_nativeClose(JNIEnv *env, jclass thiz)
{
    return hal()->close() == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_tvbox_desktop_dtmb_DtmbJniBackend_nativeTune(JNIEnv *env, jclass thiz,
                                                      jint frequencyKhz, jint bandwidth)
{
    return hal()->tune(frequencyKhz, bandwidth) == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_tvbox_desktop_dtmb_DtmbJniBackend_nativeStartPreview(JNIEnv *env, jclass thiz,
                                                              jobject surface)
{
   ANativeWindow *win = NULL;
    if (surface) {
        win = ANativeWindow_fromSurface(env, surface);
    }
    if (!hal()->start_preview) return JNI_FALSE;
    int r = hal()->start_preview(win);
    if (win) ANativeWindow_release(win);
    return r == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_tvbox_desktop_dtmb_DtmbJniBackend_nativeStopPreview(JNIEnv *env, jclass thiz)
{
    if (!hal()->stop_preview) return JNI_FALSE;
    return hal()->stop_preview() == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_tvbox_desktop_dtmb_DtmbJniBackend_nativeScan(JNIEnv *env, jclass thiz, jboolean full)
{
    /* 返回值：>=0 搜到的频道数（stub 返回 0 → Java 层回退内置频道表） */
    int r = hal()->scan(full ? 1 : 0);
    return r < 0 ? 0 : r;
}

/*
 * 信号查询：返回 int[4] = { strength, quality, status, ebno_x10 }
 */
JNIEXPORT jintArray JNICALL
Java_com_tvbox_desktop_dtmb_DtmbJniBackend_nativeGetSignal(JNIEnv *env, jclass thiz)
{
    dtmb_signal_t sig;
    memset(&sig, 0, sizeof(sig));
    hal()->get_signal(&sig);

    jintArray arr = (*env)->NewIntArray(env, 4);
    if (arr) {
        jint elems[4] = { sig.strength, sig.quality, sig.status, sig.ebno_x10 };
        (*env)->SetIntArrayRegion(env, arr, 0, 4, elems);
    }
    return arr;
}