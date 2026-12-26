package com.tvbox.desktop;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.tvbox.desktop.dtmb.ChannelInfo;
import com.tvbox.desktop.dtmb.DtmbManager;
import com.tvbox.desktop.dtmb.IDtmb;

import java.util.List;

/**
 * DTMB 直播电视演示页。
 *
 * <p>遥控器按键：</p>
 * <ul>
 *   <li>OK —— 打开/关闭频道列表（列表内 OK 切台）</li>
 *   <li>MENU —— 同上</li>
 *   <li>UP/DOWN（列表关闭时）—— 频道 +/-</li>
 *   <li>CHANNEL_UP/DOWN —— 频道 +/-</li>
 *   <li>数字键 0-9 —— 直接输入频道号切台</li>
 *   <li>BACK —— 关列表 / 回桌面</li>
 * </ul>
 */
public class LiveTvActivity extends AppCompatActivity
        implements SurfaceHolder.Callback {

    private static final String TAG = "LiveTv";

    /** 数字键输入超时（ms） */
    private static final long DIGIT_TIMEOUT = 1500L;
    /** 信号轮询周期（ms） */
    private static final long SIGNAL_PERIOD = 2000L;

    private DtmbManager dtmb;
    private SurfaceView surfaceView;
    private SurfaceHolder surfaceHolder;

    private TextView chNumberView;
    private TextView chNameView;
    private TextView chFreqView;
    private TextView signalView;
    private TextView hintView;
    private View channelPanel;
    private RecyclerView channelList;

    private ChannelInfo current;
    private List<ChannelInfo> channels;
    private ChannelAdapter channelAdapter;

    private StringBuilder digitBuffer = new StringBuilder();
    private long lastDigitTime;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable signalTick = new Runnable() {
        @Override
        public void run() {
            updateSignal();
            handler.postDelayed(this, SIGNAL_PERIOD);
        }
    };
    private final Runnable digitTimeout = new Runnable() {
        @Override
        public void run() {
            applyDigitBuffer();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live_tv);

        dtmb = DtmbManager.get(this);

        surfaceView = findViewById(R.id.tv_surface);
        surfaceHolder = surfaceView.getHolder();
        surfaceHolder.addCallback(this);

        chNumberView = findViewById(R.id.ch_number);
        chNameView = findViewById(R.id.ch_name);
        chFreqView = findViewById(R.id.ch_freq);
        signalView = findViewById(R.id.signal_text);
        hintView = findViewById(R.id.hint_bar);
        channelPanel = findViewById(R.id.channel_panel);
        channelList = findViewById(R.id.channel_list);

        channels = dtmb.getChannels();
        current = channels.isEmpty() ? null : channels.get(0);

        channelAdapter = new ChannelAdapter();
        channelList.setLayoutManager(new LinearLayoutManager(this));
        channelList.setAdapter(channelAdapter);

        updateChannelUi();
        Log.i(TAG, "backend=" + dtmb.backendName()
                + " channels=" + channels.size());
    }

    // ------------------------------------------------------------------
    // DTMB 生命周期
    // ------------------------------------------------------------------

    @Override
    protected void onResume() {
        super.onResume();
        dtmb.open();
        if (surfaceHolder.getSurface().isValid()) {
            dtmb.startPreview(surfaceHolder.getSurface());
            if (current != null) dtmb.setChannel(current);
        }
        handler.post(signalTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(signalTick);
        dtmb.stopPreview();
        dtmb.close();
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        dtmb.startPreview(holder.getSurface());
        if (current != null) dtmb.setChannel(current);
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        dtmb.stopPreview();
    }

    // ------------------------------------------------------------------
    // 切台
    // ------------------------------------------------------------------

    private void tuneTo(ChannelInfo ch) {
        if (ch == null) return;
        current = ch;
        dtmb.setChannel(ch);
        updateChannelUi();
        Log.i(TAG, "tune -> " + ch);
    }

    private void channelStep(int delta) {
        if (channels.isEmpty()) return;
        int idx = channels.indexOf(current);
        if (idx < 0) idx = 0;
        idx = (idx + delta) % channels.size();
        if (idx < 0) idx += channels.size();
        tuneTo(channels.get(idx));
    }

    private void updateChannelUi() {
        if (current == null) {
            chNumberView.setText("---");
            chNameView.setText("无信号");
            chFreqView.setText("");
            return;
        }
        chNumberView.setText(String.valueOf(current.number));
        chNameView.setText(current.name);
        chFreqView.setText(current.frequencyText()
                + "  " + (current.bandwidthKhz / 1000) + "MHz"
                + (current.radio ? "  广播" : ""));
    }

    private void updateSignal() {
        if (!dtmb.isOpen()) {
            signalView.setText("信号 --");
            return;
        }
        IDtmb.SignalInfo sig = dtmb.getSignalInfo();
        int bars = sig.strength / 20;   // 0~5 格
        StringBuilder sb = new StringBuilder("信号 ");
        for (int i = 0; i < 5; i++) sb.append(i < bars ? '|' : '-');
        sb.append(' ').append(sig.strength).append('%');
        sb.append("  ").append(sig.statusText());
        signalView.setText(sb.toString());
    }

    // ------------------------------------------------------------------
    // 频道列表面板
    // ------------------------------------------------------------------

    private boolean panelVisible() {
        return channelPanel.getVisibility() == View.VISIBLE;
    }

    private void showPanel() {
        channelPanel.setVisibility(View.VISIBLE);
        channelList.post(new Runnable() {
            @Override
            public void run() {
                if (channelList.getChildCount() > 0) {
                    channelList.getChildAt(0).requestFocus();
                }
            }
        });
        hintView.setText("OK 选中切台 · BACK 关闭列表");
    }

    private void hidePanel() {
        channelPanel.setVisibility(View.GONE);
        hintView.setText("OK 频道列表 · UP/DOWN 切台 · 数字键 直接选台 · BACK 回桌面");
        View root = findViewById(R.id.root);
        if (root != null) root.requestFocus();
    }

    // ------------------------------------------------------------------
    // 按键
    // ------------------------------------------------------------------

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (!panelVisible()) {
                    showPanel();
                    return true;
                }
                // 面板内：焦点项的 click 由 RecyclerView 处理
                break;

            case KeyEvent.KEYCODE_MENU:
                if (panelVisible()) hidePanel(); else showPanel();
                return true;

            case KeyEvent.KEYCODE_DPAD_UP:
                if (!panelVisible()) { channelStep(-1); return true; }
                break;

            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (!panelVisible()) { channelStep(1); return true; }
                break;

            case KeyEvent.KEYCODE_CHANNEL_UP:
                channelStep(1);
                return true;

            case KeyEvent.KEYCODE_CHANNEL_DOWN:
                channelStep(-1);
                return true;

            case KeyEvent.KEYCODE_BACK:
                if (panelVisible()) { hidePanel(); return true; }
                break;

            case KeyEvent.KEYCODE_0: case KeyEvent.KEYCODE_1: case KeyEvent.KEYCODE_2:
            case KeyEvent.KEYCODE_3: case KeyEvent.KEYCODE_4: case KeyEvent.KEYCODE_5:
            case KeyEvent.KEYCODE_6: case KeyEvent.KEYCODE_7: case KeyEvent.KEYCODE_8:
            case KeyEvent.KEYCODE_9:
                onDigit(keyCode - KeyEvent.KEYCODE_0);
                return true;

            case KeyEvent.KEYCODE_NUMPAD_0: case KeyEvent.KEYCODE_NUMPAD_1:
            case KeyEvent.KEYCODE_NUMPAD_2: case KeyEvent.KEYCODE_NUMPAD_3:
            case KeyEvent.KEYCODE_NUMPAD_4: case KeyEvent.KEYCODE_NUMPAD_5:
            case KeyEvent.KEYCODE_NUMPAD_6: case KeyEvent.KEYCODE_NUMPAD_7:
            case KeyEvent.KEYCODE_NUMPAD_8: case KeyEvent.KEYCODE_NUMPAD_9:
                onDigit(keyCode - KeyEvent.KEYCODE_NUMPAD_0);
                return true;

            default:
                break;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void onDigit(int digit) {
        if (digitBuffer.length() == 0) {
            handler.removeCallbacks(digitTimeout);
        }
        if (digitBuffer.length() < 3) digitBuffer.append(digit);
        lastDigitTime = SystemClock.uptimeMillis();
        handler.postDelayed(digitTimeout, DIGIT_TIMEOUT);
    }

    private void applyDigitBuffer() {
        if (digitBuffer.length() == 0) return;
        int input = Integer.parseInt(digitBuffer.toString());
        digitBuffer.setLength(0);

        // 优先精确匹配频道号，其次按下标匹配
        ChannelInfo hit = null;
        for (ChannelInfo c : channels) {
            if (c.number == input) { hit = c; break; }
        }
        if (hit == null && input >= 1 && input <= channels.size()) {
            hit = channels.get(input - 1);
        }
        if (hit != null) tuneTo(hit);
    }

    // ------------------------------------------------------------------
    // 频道列表适配器
    // ------------------------------------------------------------------

    private class ChannelAdapter extends RecyclerView.Adapter<ChannelAdapter.VH> {

        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_channel, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(VH holder, int position) {
            final ChannelInfo ch = channels.get(position);
            holder.number.setText(String.valueOf(ch.number));
            holder.name.setText(ch.name);
            holder.freq.setText(ch.frequencyText());
            holder.itemView.setFocusable(true);
            holder.itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    tuneTo(ch);
                    hidePanel();
                }
            });
        }

        @Override
        public int getItemCount() {
            return channels.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView number;
            final TextView name;
            final TextView freq;

            VH(View itemView) {
                super(itemView);
                number = itemView.findViewById(R.id.ch_item_number);
                name = itemView.findViewById(R.id.ch_item_name);
                freq = itemView.findViewById(R.id.ch_item_freq);
            }
        }
    }
}