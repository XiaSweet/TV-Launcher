package com.tvbox.desktop.dtmb;

import android.util.Log;
import android.view.Surface;

import java.util.ArrayList;
import java.util.List;

/**
 * DTMB 模拟后端：无 JNI 库 / 无 DTMB 硬件时的兜底实现。
 *
 * <p>提供内置 demo 频道表与缓慢变化的伪信号值，
 * 保证桌面 Demo 在任何设备（包括模拟器）上都能完整演示。</p>
 */
public class DtmbSimBackend implements IDtmb {

    private static final String TAG = "DtmbSim";

    private boolean opened;
    private ChannelInfo current;
    private Surface previewSurface;
    private int phase;

    /** 内置 demo 频道表（DTMB UHF 频段，8MHz 带宽） */
    private static ChannelInfo[] demoChannels() {
        return new ChannelInfo[] {
            new ChannelInfo(101, "CCTV-1 综合",   474000, 8000, false),
            new ChannelInfo(102, "CCTV-2 财经",   482000, 8000, false),
            new ChannelInfo(103, "CCTV-4 国际",   490000, 8000, false),
            new ChannelInfo(104, "CCTV-7 军事农业", 498000, 8000, false),
            new ChannelInfo(105, "CCTV-10 科教",  514000, 8000, false),
            new ChannelInfo(106, "CCTV-12 社会",  522000, 8000, false),
            new ChannelInfo(107, "CCTV-13 新闻",  530000, 8000, false),
            new ChannelInfo(108, "CCTV-14 少儿",  538000, 8000, false),
            new ChannelInfo(109, "CCTV-15 音乐",  546000, 8000, false),
            new ChannelInfo(110, "省卫视频道",     554000, 8000, false),
            new ChannelInfo(111, "市台综合",       562000, 8000, false),
            new ChannelInfo(120, "交通广播",       570000, 8000, true),
            new ChannelInfo(121, "音乐广播",       578000, 8000, true),
            new ChannelInfo(199, "测试卡",         586000, 8000, false),
        };
    }

    @Override
    public String backendName() {
        return "sim";
    }

    @Override
    public boolean open() {
        opened = true;
        Log.i(TAG, "open (sim)");
        return true;
    }

    @Override
    public boolean close() {
        opened = false;
        previewSurface = null;
        Log.i(TAG, "close (sim)");
        return true;
    }

    @Override
    public boolean isOpen() {
        return opened;
    }

    @Override
    public boolean tune(int frequencyKhz, int bandwidthKhz) {
        Log.i(TAG, "tune " + frequencyKhz + " kHz bw=" + bandwidthKhz);
        return opened;
    }

    @Override
    public boolean setChannel(ChannelInfo channel) {
        if (channel == null) return false;
        current = channel;
        Log.i(TAG, "setChannel #" + channel.number + " " + channel.name);
        return opened;
    }

    @Override
    public ChannelInfo getChannel() {
        return current;
    }

    @Override
    public boolean startPreview(Surface surface) {
        previewSurface = surface;
        Log.i(TAG, "startPreview (sim)");
        return opened;
    }

    @Override
    public boolean stopPreview() {
        previewSurface = null;
        Log.i(TAG, "stopPreview (sim)");
        return true;
    }

    @Override
    public int scan(boolean full) {
        Log.i(TAG, "scan full=" + full + " -> " + demoChannels().length + " channels");
        return demoChannels().length;
    }

    @Override
    public List<ChannelInfo> getChannels() {
        List<ChannelInfo> list = new ArrayList<ChannelInfo>();
        for (ChannelInfo c : demoChannels()) list.add(c);
        return list;
    }

    @Override
    public SignalInfo getSignalInfo() {
        phase = (phase + 7) % 100;
        int strength = 40 + phase % 55;
        return new SignalInfo(
                strength,
                strength,
                previewSurface != null ? 2 : 0,   // 2 = 锁定
                100 + phase % 80);
    }
}