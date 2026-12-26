package com.tvbox.desktop;

import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.tvbox.desktop.ui.AppGridAdapter;
import com.tvbox.desktop.ui.TileItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 电视桌面（HOME）。
 *
 * <p>极简界面：顶部时钟 + 一行磁贴入口：</p>
 * <ul>
 *   <li>直播电视 —— DTMB LiveTV 演示页</li>
 *   <li>全部应用 —— 已安装应用网格</li>
 *   <li>信号信息 —— DTMB 接口状态</li>
 *   <li>系统设置 —— 跳转系统设置</li>
 * </ul>
 */
public class LauncherActivity extends AppCompatActivity {

    private TextView clockView;
    private TextView dateView;

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            clockHandler.postDelayed(this, 10_000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_launcher);

        clockView = findViewById(R.id.clock);
        dateView = findViewById(R.id.date);

        RecyclerView grid = findViewById(R.id.grid);
        grid.setLayoutManager(new GridLayoutManager(this, 4));
        grid.setClipToPadding(false);
        grid.setClipChildren(false);

        List<TileItem> tiles = new ArrayList<TileItem>();
        tiles.add(new TileItem("直播电视", icon(R.drawable.ic_tv), new Runnable() {
            @Override public void run() {
                startActivity(new Intent(LauncherActivity.this, LiveTvActivity.class));
            }
        }));
        tiles.add(new TileItem("全部应用", icon(R.drawable.ic_apps), new Runnable() {
            @Override public void run() {
                startActivity(new Intent(LauncherActivity.this, AppListActivity.class));
            }
        }));
        tiles.add(new TileItem("信号信息", icon(R.drawable.ic_info), new Runnable() {
            @Override public void run() {
                startActivity(new Intent(LauncherActivity.this, InfoActivity.class));
            }
        }));
        tiles.add(new TileItem("系统设置", icon(R.drawable.ic_settings), new Runnable() {
            @Override public void run() {
                openSystemSettings();
            }
        }));

        grid.setAdapter(new AppGridAdapter(tiles, null));

        // 首个磁贴获得焦点，遥控器可直接操作
        grid.post(new Runnable() {
            @Override
            public void run() {
                if (grid.getChildCount() > 0) {
                    grid.getChildAt(0).requestFocus();
                }
            }
        });
    }

    /** API 17~20 无原生 VectorDrawable，须经 AppCompatResources 加载 */
    private Drawable icon(int resId) {
        return AppCompatResources.getDrawable(this, resId);
    }

    private void openSystemSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
        } catch (Exception e) {
            // 部分极简电视固件没有设置界面
            try {
                startActivity(new Intent(LauncherActivity.this, InfoActivity.class));
            } catch (Exception ignored) {
            }
        }
    }

    private void updateClock() {
        Date now = new Date();
        clockView.setText(new SimpleDateFormat("HH:mm", Locale.CHINA).format(now));
        dateView.setText(new SimpleDateFormat("M月d日 EEEE", Locale.CHINA).format(now));
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateClock();
        clockHandler.postDelayed(clockTick, 10_000L);
    }

    @Override
    protected void onPause() {
        super.onPause();
        clockHandler.removeCallbacks(clockTick);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // 桌面按 HOME/BACK 不退出（部分固件会回到原桌面）
        if (keyCode == KeyEvent.KEYCODE_HOME || keyCode == KeyEvent.KEYCODE_BACK) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}