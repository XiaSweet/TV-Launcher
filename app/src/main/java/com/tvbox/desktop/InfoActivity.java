package com.tvbox.desktop;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.tvbox.desktop.dtmb.ChannelInfo;
import com.tvbox.desktop.dtmb.DtmbManager;
import com.tvbox.desktop.dtmb.IDtmb;

import java.util.List;

/**
 * 信号信息页：展示 DTMB 预留接口的运行状态（demo）。
 *
 * <p>包括：后端来源（jni/sim、厂商 HAL 库名）、打开状态、
 * 当前频道、信号强度/质量/锁定状态/EbNo，以及手动重扫台。</p>
 */
public class InfoActivity extends AppCompatActivity {

    private static final long PERIOD = 2000L;

    private DtmbManager dtmb;

    private TextView backendView;
    private TextView openView;
    private TextView channelView;
    private TextView signalView;
    private TextView scanView;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, PERIOD);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_info);

        dtmb = DtmbManager.get(this);

        backendView = findViewById(R.id.info_backend);
        openView = findViewById(R.id.info_open);
        channelView = findViewById(R.id.info_channel);
        signalView = findViewById(R.id.info_signal);
        scanView = findViewById(R.id.info_scan);

        findViewById(R.id.btn_rescan).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                rescan();
            }
        });
        findViewById(R.id.btn_live).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(InfoActivity.this, LiveTvActivity.class));
            }
        });

        // 后端信息（一次性）
        StringBuilder sb = new StringBuilder();
        sb.append(dtmb.backendName());
        if (dtmb.isHardwareBackend()) {
            sb.append("   （HAL 来源：见 logcat DTMB-JNI）");
        } else {
            sb.append("   （无 JNI 库或硬件，模拟模式）");
        }
        backendView.setText(sb.toString());
    }

    private void rescan() {
        dtmb.open();
        List<ChannelInfo> list = dtmb.scan(true);
        scanView.setText("上次重扫：" + list.size() + " 个频道");
        dtmb.close();
        refresh();
        Toast.makeText(this, "搜台完成：" + list.size() + " 个频道", Toast.LENGTH_SHORT).show();
    }

    private void refresh() {
        boolean open = dtmb.isOpen();
        openView.setText(open ? "已打开" : "未打开");

        ChannelInfo ch = dtmb.getChannel();
        channelView.setText(ch != null ? ch.toString() : "—");

        if (open) {
            IDtmb.SignalInfo sig = dtmb.getSignalInfo();
            signalView.setText("强度 " + sig.strength + "%   质量 " + sig.quality
                    + "%   状态 " + sig.statusText()
                    + "   Eb/N0 " + String.format(java.util.Locale.US, "%.1f dB", sig.ebnoX10 / 10.0f));
        } else {
            signalView.setText("—");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        dtmb.open();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        dtmb.close();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            finish();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}