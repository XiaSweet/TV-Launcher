package com.tvbox.desktop.dtmb;

import android.content.Context;
import android.util.Log;
import android.view.Surface;

import java.util.List;

/**
 * DTMB 管理器（单例门面）。
 *
 * <p>负责选择后端：</p>
 * <ol>
 *   <li>libdtmb_jni.so 加载成功 → {@link DtmbJniBackend}（真实 DTMB 硬件）；</li>
 *   <li>否则 → {@link DtmbSimBackend}（模拟，保证 demo 可跑）。</li>
 * </ol>
 *
 * <p>频道表策略：优先使用底层 scan() 上报的频道；
 * 底层未上报（返回 0）时回退到模拟后端的内置 demo 频道表。</p>
 */
public final class DtmbManager {

    private static final String TAG = "DtmbManager";

    private static volatile DtmbManager sInstance;

    private final IDtmb backend;
    private List<ChannelInfo> channels;

    private DtmbManager(Context context) {
        DtmbJniBackend jni = new DtmbJniBackend();
        if (jni.isLibraryAvailable()) {
            backend = jni;
        } else {
            Log.w(TAG, "JNI backend unavailable, fallback to sim");
            backend = new DtmbSimBackend();
        }
        Log.i(TAG, "DTMB backend = " + backend.backendName());
    }

    public static DtmbManager get(Context context) {
        if (sInstance == null) {
            synchronized (DtmbManager.class) {
                if (sInstance == null) {
                    sInstance = new DtmbManager(context.getApplicationContext());
                }
            }
        }
        return sInstance;
    }

    /** 当前生效的后端名："jni(libdtmb.so)" / "jni(stub)" / "sim" */
    public String backendName() {
        return backend.backendName();
    }

    /** 底层是否为 JNI（真实硬件）后端 */
    public boolean isHardwareBackend() {
        return backend instanceof DtmbJniBackend;
    }

    // ---- 转发 IDtmb ----

    public boolean open() {
        return backend.open();
    }

    public boolean close() {
        return backend.close();
    }

    public boolean isOpen() {
        return backend.isOpen();
    }

    public boolean tune(int frequencyKhz, int bandwidthKhz) {
        return backend.tune(frequencyKhz, bandwidthKhz);
    }

    public boolean setChannel(ChannelInfo channel) {
        return backend.setChannel(channel);
    }

    public ChannelInfo getChannel() {
        return backend.getChannel();
    }

    public boolean startPreview(Surface surface) {
        return backend.startPreview(surface);
    }

    public boolean stopPreview() {
        return backend.stopPreview();
    }

    public IDtmb.SignalInfo getSignalInfo() {
        return backend.getSignalInfo();
    }

    /**
     * 搜台：先问底层；底层没上报频道时回退内置 demo 表。
     */
    public List<ChannelInfo> scan(boolean full) {
        int n = backend.scan(full);
        Log.i(TAG, "scan reported " + n + " channels");
        if (n > 0) {
            List<ChannelInfo> scanned = backend.getChannels();
            if (scanned != null && !scanned.isEmpty()) {
                channels = scanned;
                return channels;
            }
        }
        // 回退：demo 频道表
        channels = new DtmbSimBackend().getChannels();
        return channels;
    }

    /** 频道列表（未搜台时懒加载） */
    public List<ChannelInfo> getChannels() {
        if (channels == null) {
            channels = scan(false);
        }
        return channels;
    }
}