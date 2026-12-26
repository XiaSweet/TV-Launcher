package com.tvbox.desktop.ui;

import android.graphics.drawable.Drawable;

/**
 * 桌面/应用列表的通用磁贴项。
 */
public class TileItem {

    public final String label;
    public final Drawable icon;
    /** 点击/OK 键触发的动作 */
    public final Runnable action;

    public TileItem(String label, Drawable icon, Runnable action) {
        this.label = label;
        this.icon = icon;
        this.action = action;
    }
}