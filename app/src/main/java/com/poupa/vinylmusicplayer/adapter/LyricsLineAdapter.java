/*
 * Copyright (C) 2026 Haoke Community Optimization
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.poupa.vinylmusicplayer.adapter;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-screen scrollable lyrics adapter supporting bilingual two-line items and tap-to-seek.
 */
public class LyricsLineAdapter extends RecyclerView.Adapter<LyricsLineAdapter.ViewHolder> {
    public static final class LineItem {
        public final int timeMs;
        public final String primaryText;
        public final String secondaryText;

        public LineItem(final int timeMs, @NonNull final String rawText) {
            this.timeMs = timeMs;
            final int nl = rawText.indexOf('\n');
            if (nl >= 0) {
                this.primaryText = rawText.substring(0, nl).trim();
                this.secondaryText = rawText.substring(nl + 1).trim();
            } else {
                this.primaryText = rawText.trim();
                this.secondaryText = "";
            }
        }
    }

    public interface OnLineClickListener {
        void onLineClick(int timeMs);
    }

    private final List<LineItem> items = new ArrayList<>();
    private final OnLineClickListener clickListener;
    private int currentIndex = -1;
    private int fontSizeSp = 18;
    private boolean isSynchronized = false;

    public LyricsLineAdapter(@NonNull final OnLineClickListener clickListener) {
        this.clickListener = clickListener;
    }

    public void setLines(@NonNull final List<LineItem> newItems, final boolean isSynchronized) {
        this.items.clear();
        this.items.addAll(newItems);
        this.isSynchronized = isSynchronized;
        this.currentIndex = -1;
        notifyDataSetChanged();
    }

    public void setFontSizeSp(final int sp) {
        if (this.fontSizeSp != sp) {
            this.fontSizeSp = sp;
            notifyDataSetChanged();
        }
    }

    public void setCurrentIndex(final int index) {
        if (this.currentIndex == index) {
            return;
        }
        final int old = this.currentIndex;
        this.currentIndex = index;
        if (old >= 0 && old < items.size()) {
            notifyItemChanged(old);
        }
        if (index >= 0 && index < items.size()) {
            notifyItemChanged(index);
        }
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull final ViewGroup parent, final int viewType) {
        final LinearLayout container = new LinearLayout(parent.getContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final int padH = Math.round(24 * parent.getResources().getDisplayMetrics().density);
        final int padV = Math.round(10 * parent.getResources().getDisplayMetrics().density);
        container.setPadding(padH, padV, padH, padV);

        final TextView primary = new TextView(parent.getContext());
        primary.setGravity(Gravity.CENTER_HORIZONTAL);
        primary.setTextColor(Color.WHITE);
        container.addView(primary);

        final TextView secondary = new TextView(parent.getContext());
        secondary.setGravity(Gravity.CENTER_HORIZONTAL);
        secondary.setTextColor(Color.WHITE);
        final LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        secLp.topMargin = Math.round(2 * parent.getResources().getDisplayMetrics().density);
        secondary.setLayoutParams(secLp);
        container.addView(secondary);

        return new ViewHolder(container, primary, secondary);
    }

    @Override
    public void onBindViewHolder(@NonNull final ViewHolder holder, final int position) {
        final LineItem item = items.get(position);
        final boolean active = isSynchronized && position == currentIndex;

        holder.primary.setText(item.primaryText);
        holder.primary.setTextSize(active ? fontSizeSp + 2 : fontSizeSp);
        holder.primary.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        holder.primary.setAlpha(active || !isSynchronized ? 1.0f : 0.45f);

        if (!item.secondaryText.isEmpty()) {
            holder.secondary.setVisibility(View.VISIBLE);
            holder.secondary.setText(item.secondaryText);
            holder.secondary.setTextSize(Math.max(12, active ? fontSizeSp - 1 : fontSizeSp - 3));
            holder.secondary.setAlpha(active || !isSynchronized ? 0.85f : 0.35f);
        } else {
            holder.secondary.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (isSynchronized && item.timeMs >= 0) {
                clickListener.onLineClick(item.timeMs);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final TextView primary;
        final TextView secondary;

        ViewHolder(@NonNull final View itemView, @NonNull final TextView primary, @NonNull final TextView secondary) {
            super(itemView);
            this.primary = primary;
            this.secondary = secondary;
        }
    }
}
