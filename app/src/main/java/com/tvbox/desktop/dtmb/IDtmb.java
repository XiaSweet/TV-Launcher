package com.tvbox.desktop.dtmb;

import android.view.Surface;

import java.util.List;

/**
 * DTMB 地面数字电视 —— 统一预留接口
 *
 * <p>桌面/直播应用只依赖本接口，不关心底层实现：</p>
 * <ul>
 *   <li>{@link DtmbJniBackend}：通过 JNI(libdtmb_jni.so) → dlopen 厂商 DTMB 库
 *       （libdtmb.so / libdtmbapi.so / libdttv.so ...），调用电视自身解调能力；</li>
 *   <li>{@link DtmbSimBackend}：模拟实现，用于开发调试 / 无 DTMB 硬件的设备。</li>
 * </ul>
 *
 * <p>典型使用流程：</p>
 * <pre>
 *   DtmbManager tv = DtmbManager.get(context);
 *   tv.open();                                  // 打开解调器
 *   tv.startPreview(surface);                  // 视频输出到 Surface
 *   tv.setChannel(channel);                    // 调谐到某频道
 *   SignalInfo sig = tv.getSignalInfo();       // 查询信号强度
 *   tv.stopPreview(); tv.close();
 * </pre>
 */
public interface IDtmb {

    /** 实现来源名："jni" / "sim" */
    String backendName();

    /** 打开 DTMB 解调器（设备节点/厂商服务） */
    boolean open();

    /** 关闭 DTMB 解调器 */
    boolean close();

    boolean isOpen();

    /**
     * 调谐到一个频点。
     *
     * @param frequencyKhz 中心频率，单位 kHz（如 506000 = 506 MHz）
     * @param bandwidthKhz 带宽，单位 kHz（DTMB 常用 8000 / 7000 / 6000）
     * @return 是否调谐成功
     */
    boolean tune(int frequencyKhz, int bandwidthKhz);

    /** 调谐到指定频道 */
    boolean setChannel(ChannelInfo channel);

    /** 当前频道，未调谐时可能为 null */
    ChannelInfo getChannel();

    /** 视频预览输出到 Surface（SurfaceView.getHolder().getSurface()） */
    boolean startPreview(Surface surface);

    /** 停止视频预览 */
    boolean stopPreview();

    /**
     * 自动搜台。
     *
     * @param full true=全频段盲扫，false=快速搜台
     * @return 搜到的频道数；0 表示底层未上报（调用方可回退内置频道表）
     */
    int scan(boolean full);

    /** 频道列表（scan 之后或内置 demo 表） */
    List<ChannelInfo> getChannels();

    /** 查询当前信号状态 */
    SignalInfo getSignalInfo();

    /** 信号信息 */
    class SignalInfo {
        /** 0~100 */
        public int strength;
        /** 0~100 */
        public int quality;
        /** 0=未锁定 1=有载波无数据 2=锁定出流 */
        public int status;
        /** Eb/N0 × 10（125 = 12.5 dB） */
        public int ebnoX10;

        public SignalInfo(int strength, int quality, int status, int ebnoX10) {
            this.strength = strength;
            this.quality = quality;
            this.status = status;
            this.ebnoX10 = ebnoX10;
        }

        /** 0=未锁定 1=无载波 2=已锁定 */
        public String statusText() {
            switch (status) {
                case 2: return "已锁定";
                case 1: return "有载波/无数据";
                default: return "未锁定";
            }
        }
    }
}