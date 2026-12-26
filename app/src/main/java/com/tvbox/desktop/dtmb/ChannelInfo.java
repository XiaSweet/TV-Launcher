package com.tvbox.desktop.dtmb;

import android.os.Parcel;
import android.os.Parcelable;

/**
 * DTMB 频道信息（同时用于 JNI 传参与界面展示）。
 */
public class ChannelInfo implements Parcelable {

    /** 频道序号（LCN，界面显示用） */
    public final int number;
    /** 频道名称，如 "CCTV-1 综合" */
    public final String name;
    /** 中心频率 kHz */
    public final int frequencyKhz;
    /** 带宽 kHz：8000 / 7000 / 6000 */
    public final int bandwidthKhz;
    /** 是否广播频道（音频） */
    public final boolean radio;

    public ChannelInfo(int number, String name, int frequencyKhz, int bandwidthKhz, boolean radio) {
        this.number = number;
        this.name = name;
        this.frequencyKhz = frequencyKhz;
        this.bandwidthKhz = bandwidthKhz;
        this.radio = radio;
    }

    protected ChannelInfo(Parcel in) {
        number = in.readInt();
        name = in.readString();
        frequencyKhz = in.readInt();
        bandwidthKhz = in.readInt();
        radio = in.readByte() != 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(number);
        dest.writeString(name);
        dest.writeInt(frequencyKhz);
        dest.writeInt(bandwidthKhz);
        dest.writeByte((byte) (radio ? 1 : 0));
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Creator<ChannelInfo> CREATOR = new Creator<ChannelInfo>() {
        @Override
        public ChannelInfo createFromParcel(Parcel in) {
            return new ChannelInfo(in);
        }

        @Override
        public ChannelInfo[] newArray(int size) {
            return new ChannelInfo[size];
        }
    };

    /** 频率的 MHz 字符串，如 "506.0 MHz" */
    public String frequencyText() {
        return (frequencyKhz / 1000) + "." + (frequencyKhz % 1000 / 100) + " MHz";
    }

    @Override
    public String toString() {
        return number + " " + name + "  " + frequencyText();
    }
}