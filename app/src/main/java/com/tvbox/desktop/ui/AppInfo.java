package com.tvbox.desktop.ui;

import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

/**
 * 已安装应用条目。
 */
public class AppInfo {

    public final String label;
    public final String packageName;
    public final ComponentName component;
    public final Drawable icon;

    public AppInfo(String label, String packageName, ComponentName component, Drawable icon) {
        this.label = label;
        this.packageName = packageName;
        this.component = component;
        this.icon = icon;
    }

    public static AppInfo from(ResolveInfo ri, PackageManager pm) {
        CharSequence label = ri.loadLabel(pm);
        return new AppInfo(
                label != null ? label.toString() : ri.activityInfo.packageName,
                ri.activityInfo.packageName,
                new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name),
                ri.loadIcon(pm));
    }
}