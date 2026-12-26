/*
 * dtmb_hal.h —— DTMB 硬件抽象层（HAL）预留接口
 *
 * 背景：
 *   国内很多电视/机顶盒 SoC（Amlogic / MStar / Mediatek / 海思等）的
 *   DTMB 解调能力由厂商私有库提供（常见库名 libdtmb.so / libdtmbapi.so /
 *   libdttv.so / libtvserver.so ...），并通过 /dev/dtv* 设备节点访问解调器。
 *
 * 本文件定义统一的 HAL 函数表 dtmb_hal_t：
 *   1) DtmbJniBackend 通过 dlopen 在运行时探测厂商库；
 *   2) 探测不到时退化为内置 stub（打开 /dev/dtv0，仅记录日志），
 *      保证 JNI 层在开发机上也能正常加载、不崩溃。
 *
 * ★ 对接真实电视时：只需让厂商库实现下面这组符号（或修改 load_vendor_hal
 *   中的符号名/加载顺序），Java 层完全不用动。
 */
#ifndef DTMB_HAL_H
#define DTMB_HAL_H

#include <android/log.h>

#define HAL_TAG "DTMB-HAL"
#define hal_log(fmt, ...) \
    __android_log_print(ANDROID_LOG_INFO, HAL_TAG, fmt, ##__VA_ARGS__)

/* DTMB 频道带宽（MHz） */
#define DTMB_BW_4M96   0
#define DTMB_BW_6M00   1
#define DTMB_BW_7M60   2
#define DTMB_BW_8M00   3

/* DTMB 信号状态 */
#define DTMB_SIG_NO_LOCK   0   /* 未锁定 */
#define DTMB_SIG_NO_CARRIER 1  /* 有载波无数据（空流） */
#define DTMB_SIG_LOCKED    2   /* 锁定，正常出流 */

/* 查询结果：信号强度 0~100，质量 0~100 */
typedef struct {
    int strength;
    int quality;
    int status;         /* DTMB_SIG_* */
    int ebno_x10;       /* Eb/N0 * 10，例如 125 表示 12.5dB */
} dtmb_signal_t;

/* DTMB 调谐参数 */
typedef struct {
    int frequency_khz;  /* 频点，kHz，例如 506000 = 506MHz */
    int bandwidth;      /* DTMB_BW_* */
} dtmb_tune_t;

/*
 * 统一 HAL 函数表。
 * 厂商库若实现本表，符号名即为下列字段名（dtmb_open / dtmb_close / ...）。
 */
typedef struct dtmb_hal_s {
    const char *name;   /* 来源库名，如 "libdtmb.so" 或 "stub" */

    int (*open)(void);
    int (*close)(void);

    /* 调谐：frequency_khz 见 dtmb_tune_t */
    int (*tune)(int frequency_khz, int bandwidth);

    /* 预览：surface 为 ANativeWindow（Java Surface 传入） */
    int (*start_preview)(void *surface);
    int (*stop_preview)(void);

    /* 自动搜台，结果通过回调上报（厂商库自定义回调形式时在此适配） */
    int (*scan)(int full);

    /* 信号查询 */
    int (*get_signal)(dtmb_signal_t *out);

} dtmb_hal_t;

/* ------------------------------------------------------------------ */
/* 内置 stub：厂商库不存在时的兜底实现                                   */
/* ------------------------------------------------------------------ */

typedef struct {
    int fd;             /* /dev/dtv* 设备描述符 */
    int opened;
    dtmb_tune_t tune;
    int previewing;
} dtmb_stub_state_t;

static dtmb_stub_state_t g_stub;

static int stub_open(void)
{
    /* 依次尝试常见的 DTMB 设备节点 */
    static const char *nodes[] = {
        "/dev/dtv0", "/dev/dtv", "/dev/DTMB0", "/dev/tvinput0", NULL
    };
    for (int i = 0; nodes[i]; i++) {
        g_stub.fd = open(nodes[i], O_RDWR | O_NONBLOCK);
        if (g_stub.fd >= 0) {
            hal_log("stub: opened %s (fd=%d)", nodes[i], g_stub.fd);
            g_stub.opened = 1;
            return 0;
        }
    }
    hal_log("stub: no /dev/dtv* node found, running in SIM mode");
    g_stub.opened = 1;   /* 没有设备也视为打开成功（模拟模式） */
    return 0;
}

static int stub_close(void)
{
    if (g_stub.fd >= 0) { close(g_stub.fd); g_stub.fd = -1; }
    g_stub.opened = 0;
    hal_log("stub: closed");
    return 0;
}

static int stub_tune(int frequency_khz, int bandwidth)
{
    g_stub.tune.frequency_khz = frequency_khz;
    g_stub.tune.bandwidth = bandwidth;
    hal_log("stub: tune %d kHz, bw=%d", frequency_khz, bandwidth);
    return 0;
}

static int stub_start_preview(void *surface)
{
    g_stub.previewing = 1;
    hal_log("stub: start preview (surface=%p)", surface);
    return 0;
}

static int stub_stop_preview(void)
{
    g_stub.previewing = 0;
    hal_log("stub: stop preview");
    return 0;
}

static int stub_scan(int full)
{
    hal_log("stub: scan (full=%d) -> no channels reported", full);
    return 0;   /* 0 个频道：Java 层回退到内置频道表 */
}

static int stub_get_signal(dtmb_signal_t *out)
{
    /* 模拟一个缓慢变化的信号值，方便 demo 观察 */
    static int phase = 0;
    phase = (phase + 7) % 100;
    out->strength = 40 + phase % 55;
    out->quality  = out->strength;
    out->status   = g_stub.previewing ? DTMB_SIG_LOCKED : DTMB_SIG_NO_LOCK;
    out->ebno_x10 = 100 + phase % 80;
    return 0;
}

static const dtmb_hal_t HAL_STUB = {
    .name          = "stub",
    .open          = stub_open,
    .close         = stub_close,
    .tune          = stub_tune,
    .start_preview = stub_start_preview,
    .stop_preview  = stub_stop_preview,
    .scan          = stub_scan,
    .get_signal    = stub_get_signal,
};

#endif /* DTMB_HAL_H */