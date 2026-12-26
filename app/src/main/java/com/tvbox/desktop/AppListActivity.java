package com.tvbox.desktop;

import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.Collator;
import android.view.KeyEvent;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.tvbox.desktop.ui.AppGridAdapter;
import com.tvbox.desktop.ui.AppInfo;
import com.tvbox.desktop.ui.TileItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 全部应用：查询所有带 LAUNCHER 入口的应用，网格展示。
 */
public class AppListActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_list);

        final List<TileItem> tiles = new ArrayList<TileItem>();

        List<ResolveInfo> ris = getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);

        final List<AppInfo> apps = new ArrayList<AppInfo>();
        for (ResolveInfo ri : ris) {
            // 排除自己（桌面本身也是 LAUNCHER）
            if (getPackageName().equals(ri.activityInfo.packageName)) continue;
            apps.add(AppInfo.from(ri, getPackageManager()));
        }
        Collections.sort(apps, new java.util.Comparator<AppInfo>() {
            @Override
            public int compare(AppInfo a, AppInfo b) {
                return Collator.getInstance(Locale.CHINA).compare(a.label, b.label);
            }
        });

        for (final AppInfo app : apps) {
            tiles.add(new TileItem(app.label, app.icon, new Runnable() {
                @Override
                public void run() {
                    launch(app);
                }
            }));
        }

        RecyclerView grid = findViewById(R.id.grid);
        grid.setLayoutManager(new GridLayoutManager(this, 6));
        grid.setAdapter(new AppGridAdapter(tiles, null));

        grid.post(new Runnable() {
            @Override
            public void run() {
                if (grid.getChildCount() > 0) grid.getChildAt(0).requestFocus();
            }
        });
    }

    private void launch(AppInfo app) {
        try {
            Intent it = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(app.component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(it);
        } catch (Exception e) {
            // 某些电视 ROM 上应用无桌面入口时忽略
        }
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