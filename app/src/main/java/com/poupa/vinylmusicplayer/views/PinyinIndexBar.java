/*
 * Copyright (C) 2026 Haoke Community Optimization
 * Licensed under the GNU General Public License v3.0
 */

package com.poupa.vinylmusicplayer.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.poupa.vinylmusicplayer.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lightweight right-edge Pinyin quick-index rail with pre-allocated paints (zero onDraw allocations).
 */
public class PinyinIndexBar extends View {
    public interface OnSectionSelectedListener {
        void onSectionSelected(@NonNull String section, float touchY);
        void onSectionTouchReleased();
    }

    private static final String[] DEFAULT_LETTERS = {
            "A", "B", "C", "D", "F", "G", "H", "J", "K", "L", "M", "N", "Q", "S", "W", "X", "Y", "Z", "#"
    };

    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<String> sections = new ArrayList<>();
    private String activeSection = "";
    private boolean touching = false;
    @Nullable
    private OnSectionSelectedListener listener;

    public PinyinIndexBar(Context context) {
        this(context, null);
    }

    public PinyinIndexBar(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public PinyinIndexBar(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        final float density = getResources().getDisplayMetrics().density;
        final float textSize = 9.5f * density;
        textPaint.setColor(ContextCompat.getColor(context, R.color.vinyl_studio_text_secondary));
        textPaint.setAlpha(185);
        textPaint.setTextSize(textSize);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.DEFAULT);

        activePaint.setColor(ContextCompat.getColor(context, R.color.vinyl_studio_amber));
        activePaint.setTextSize(textSize * 1.08f);
        activePaint.setTextAlign(Paint.Align.CENTER);
        activePaint.setTypeface(Typeface.DEFAULT_BOLD);

        Collections.addAll(sections, DEFAULT_LETTERS);
    }

    public void setSections(@NonNull List<String> newSections) {
        if (sections.equals(newSections)) {
            return;
        }
        sections.clear();
        sections.addAll(newSections);
        invalidate();
    }

    public void setActiveSection(@Nullable String section) {
        final String normalized = section == null ? "" : section;
        if (normalized.equals(activeSection)) {
            return;
        }
        activeSection = normalized;
        invalidate();
    }

    public void setOnSectionSelectedListener(@Nullable OnSectionSelectedListener listener) {
        this.listener = listener;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        final int count = sections.size();
        if (count == 0) {
            return;
        }
        final float cx = getWidth() * 0.5f;
        final float density = getResources().getDisplayMetrics().density;
        final float maxStep = 26f * density;
        final float availH = Math.max(1f, getHeight() - getPaddingTop() - getPaddingBottom());
        final float step = Math.min(maxStep, availH / count);
        final float totalH = step * count;
        final float startY = getPaddingTop() + (availH - totalH) * 0.5f;
        final Paint.FontMetrics fm = textPaint.getFontMetrics();
        final float baselineOffset = (fm.descent - fm.ascent) * 0.5f - fm.descent;

        for (int i = 0; i < count; i++) {
            final String s = sections.get(i);
            final float cy = startY + (i + 0.5f) * step + baselineOffset;
            final boolean isActive = s.equalsIgnoreCase(activeSection);
            canvas.drawText(s, cx, cy, isActive ? activePaint : textPaint);
        }
    }

    @Override
    public boolean onTouchEvent(@NonNull MotionEvent event) {
        final int count = sections.size();
        if (count == 0) {
            return false;
        }
        final int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            if (!touching) {
                touching = true;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
            }
            final float density = getResources().getDisplayMetrics().density;
            final float maxStep = 26f * density;
            final float availH = Math.max(1f, getHeight() - getPaddingTop() - getPaddingBottom());
            final float step = Math.min(maxStep, availH / count);
            final float totalH = step * count;
            final float startY = getPaddingTop() + (availH - totalH) * 0.5f;
            int idx = (int) ((event.getY() - startY) / step);
            if (idx < 0) idx = 0;
            if (idx >= count) idx = count - 1;
            final String selected = sections.get(idx);
            setActiveSection(selected);
            if (listener != null) {
                listener.onSectionSelected(selected, event.getY());
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            touching = false;
            if (listener != null) {
                listener.onSectionTouchReleased();
            }
            return true;
        }
        return super.onTouchEvent(event);
    }
}
