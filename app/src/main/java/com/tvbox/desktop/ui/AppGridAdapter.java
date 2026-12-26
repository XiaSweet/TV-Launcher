package com.tvbox.desktop.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.tvbox.desktop.R;

import java.util.List;

/**
 * 通用磁贴网格适配器（桌面入口 + 全部应用列表共用）。
 *
 * <p>每项可聚焦，遥控器方向键移动、OK 键触发 {@link TileItem#action}。</p>
 */
public class AppGridAdapter extends RecyclerView.Adapter<AppGridAdapter.Holder> {

    public interface OnItemClicked {
        void onTileClicked(TileItem item, int position);
    }

    private final List<TileItem> items;
    private final OnItemClicked clicked;

    public AppGridAdapter(List<TileItem> items, OnItemClicked clicked) {
        this.items = items;
        this.clicked = clicked;
    }

    @Override
    public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_app, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(Holder holder, int position) {
        final TileItem item = items.get(position);
        holder.icon.setImageDrawable(item.icon);
        holder.label.setText(item.label);
        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (clicked != null) clicked.onTileClicked(item, holder.getAdapterPosition());
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView label;

        Holder(View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.tile_icon);
            label = itemView.findViewById(R.id.tile_label);
        }
    }
}