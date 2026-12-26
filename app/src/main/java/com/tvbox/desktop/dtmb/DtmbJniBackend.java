package com.tvbox.desktop.dtmb;

import android.util.Log;
import android.view.Surface;

import java.util.ArrayList;
import java.util.List;

/**
 * DTMB JNI 后端：libdtmb_jni.so → dlopen 厂商 DTMB 库。
 *
 * <p>native 方法一一对应 {@link IDtmb}，C 实现见
 * app/src/main/cpp/dtmb_jni.c + dtmb_hal.h。</p>
 */
public class DtmbJniBackend implements IDtmb {

    private static final String TAG = "DtmbJni";

    static {
        boolean loaded;
        try {
            System.loadLibrary("dtmb_jni");
            loaded = true;
        } catch (Throwable t) {
            Log.w(TAG, "libdtmb_jni.so not available: " + t);
            loaded = false;
        }
        Log.i(TAG, "backend loaded = " + loaded);
    }

    private boolean libraryAvailable = true;
    private boolean opened;
    private ChannelInfo current;

    // ---- native 方法（对应 dtmb_jni.c）----
    private static native String nativeBackendName();
    private static native boolean nativeOpen();
    private static native boolean nativeClose();
    private static native boolean nativeTune(int frequencyKhz, int bandwidthKhz);
    private static native boolean nativeStartPreview(Surface surface);
    private static native boolean nativeStopPreview();
    private static native int nativeScan(boolean full);
    private static native int[] nativeGetSignal();

    /** HAL 来源描述："libdtmb.so" / "stub" */
    public String halName() {
        try {
            return nativeBackendName();
        } catch (Throwable t) {
            return "unknown";
        }
    }

    @Override
    public String backendName() {
        return "jni(" + halName() + ")";
    }

    @Override
    public boolean open() {
        try {
            opened = nativeOpen();
        } catch (Throwable t) {
            Log.w(TAG, "nativeOpen failed", t);
            libraryAvailable = false;
            opened = false;
        }
        Log.i(TAG, "open = " + opened);
        return opened;
    }

    @Override
    public boolean close() {
        try {
            boolean ok = nativeClose();
            opened = !ok;
            return ok;
        } catch (Throwable t) {
            libraryAvailable = false;
            return false;
        }
    }

    @Override
    public boolean isOpen() {
        return opened;
    }

    @Override
    public boolean tune(int frequencyKhz, int bandwidthKhz) {
        try {
            boolean ok = nativeTune(frequencyKhz, bandwidthKhz);
            if (ok) current = new ChannelInfo(current != null ? current.number : 0,
                    current != null ? current.name : "", frequencyKhz, bandwidthKhz, false);
            return ok;
        } catch (Throwable t) {
            libraryAvailable = false;
            return false;
        }
    }

    @Override
    public boolean setChannel(ChannelInfo channel) {
        if (channel == null) return false;
        boolean ok = tune(channel.frequencyKhz, channel.bandwidthKhz);
        if (ok) current = channel;
        return ok;
    }

    @Override
    public ChannelInfo getChannel() {
        return current;
    }

    @Override
    public boolean startPreview(Surface surface) {
        try {
            return surface != null && nativeStartPreview(surface);
        } catch (Throwable t) {
            libraryAvailable = false;
            return false;
        }
    }

    @Override
    public boolean stopPreview() {
        try {
            return nativeStopPreview();
        } catch (Throwable t) {
            libraryAvailable = false;
            return false;
        }
    }

    @Override
    public int scan(boolean full) {
        try {
            return nativeScan(full);
        } catch (Throwable t) {
            libraryAvailable = false;
            return 0;
        }
    }

    @Override
    public List<ChannelInfo> getChannels() {
        // 厂商库上报的频道表在此解析（demo 阶段由 Java 层内置表提供）
        return new ArrayList<ChannelInfo>();
    }

    @Override
    public SignalInfo getSignalInfo() {
        try {
            int[] s = nativeGetSignal();
            if (s != null && s.length >= 4) {
                return new SignalInfo(s[0], s[1], s[2], s[3]);
            }
        } catch (Throwable t) {
            libraryAvailable = false;
        }
        return new SignalInfo(0, 0, 0, 0);
    }

    /** JNI 库是否可用（DtmbManager 用于决定回退策略） */
    public boolean isLibraryAvailable() {
        return libraryAvailable;
    }
}