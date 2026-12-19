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

package com.poupa.vinylmusicplayer.views;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.load.resource.bitmap.CircleCrop;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.glide.GlideApp;
import com.poupa.vinylmusicplayer.glide.VinylGlideExtension;
import com.poupa.vinylmusicplayer.model.Song;

/**
 * Spinning vinyl record disc view with cached groove texture, circular album center label,
 * and optional animated tonearm. Uses hardware layer only while actively spinning.
 */
public class VinylDiscView extends FrameLayout {
    private static final long ROTATION_PERIOD_MS = 20_000L;
    private static final float TONEARM_REST_DEG = -28f;
    private static final float TONEARM_PLAY_DEG = 0f;

    private final FrameLayout discContainer;
    private final ImageView discPlatterView;
    private final ImageView centerArtView;
    private final View spindleView;
    private final ImageView tonearmView;

    @Nullable
    private Bitmap cachedDiscBitmap;
    private int cachedDiscSize = 0;

    @Nullable
    private ObjectAnimator spinAnimator;
    private boolean playing = false;
    private boolean showTonearm = true;

    public VinylDiscView(@NonNull final Context context) {
        this(context, null);
    }

    public VinylDiscView(@NonNull final Context context, @Nullable final AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public VinylDiscView(@NonNull final Context context, @Nullable final AttributeSet attrs, final int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setClipChildren(false);
        setClipToPadding(false);

        discContainer = new FrameLayout(context);
        discContainer.setLayoutParams(new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        addView(discContainer);

        discPlatterView = new ImageView(context);
        discPlatterView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        discContainer.addView(discPlatterView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        centerArtView = new ImageView(context);
        centerArtView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        discContainer.addView(centerArtView, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        spindleView = new View(context);
        final android.graphics.drawable.GradientDrawable spindleBg = new android.graphics.drawable.GradientDrawable();
        spindleBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        spindleBg.setColor(Color.parseColor("#FF18191D"));
        spindleBg.setStroke(Math.round(1.5f * getResources().getDisplayMetrics().density), Color.parseColor("#55FFFFFF"));
        spindleView.setBackground(spindleBg);
        discContainer.addView(spindleView, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        tonearmView = new ImageView(context);
        tonearmView.setImageResource(R.drawable.ic_vinyl_tonearm);
        tonearmView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        tonearmView.setRotation(TONEARM_REST_DEG);
        addView(tonearmView, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END));
    }

    @Override
    protected void onSizeChanged(final int w, final int h, final int oldw, final int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) {
            return;
        }
        final float density = getResources().getDisplayMetrics().density;
        final int toolbarClearance = Math.round(52f * density);
        final int availH = Math.max(1, h - toolbarClearance);
        final int discSize = Math.round(Math.min(w, availH) * 0.78f);
        if (discSize <= 0) {
            return;
        }

        final int discTop = toolbarClearance + Math.max(0, (availH - discSize) / 2);
        final LayoutParams discLp = (LayoutParams) discContainer.getLayoutParams();
        discLp.width = discSize;
        discLp.height = discSize;
        discLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        discLp.topMargin = discTop;
        discContainer.setLayoutParams(discLp);

        final int labelSize = Math.round(discSize * 0.46f);
        final LayoutParams artLp = (LayoutParams) centerArtView.getLayoutParams();
        artLp.width = labelSize;
        artLp.height = labelSize;
        artLp.gravity = Gravity.CENTER;
        centerArtView.setLayoutParams(artLp);

        final int spindleSize = Math.max(10, Math.round(discSize * 0.055f));
        final LayoutParams spLp = (LayoutParams) spindleView.getLayoutParams();
        spLp.width = spindleSize;
        spLp.height = spindleSize;
        spLp.gravity = Gravity.CENTER;
        spindleView.setLayoutParams(spLp);

        final int armH = Math.round(discSize * 0.56f);
        final int armW = Math.round(armH * (140f / 180f));
        final LayoutParams armLp = (LayoutParams) tonearmView.getLayoutParams();
        armLp.width = armW;
        armLp.height = armH;
        armLp.gravity = Gravity.TOP | Gravity.END;
        armLp.topMargin = Math.max(toolbarClearance, discTop - Math.round(discSize * 0.04f));
        armLp.rightMargin = Math.max(0, (w - discSize) / 2 - Math.round(discSize * 0.06f));
        tonearmView.setLayoutParams(armLp);
        tonearmView.setPivotX(armW * (105f / 140f));
        tonearmView.setPivotY(armH * (24f / 180f));

        if (cachedDiscSize != discSize || cachedDiscBitmap == null || cachedDiscBitmap.isRecycled()) {
            final Bitmap old = cachedDiscBitmap;
            cachedDiscBitmap = buildVinylPlatterBitmap(discSize);
            cachedDiscSize = discSize;
            discPlatterView.setImageBitmap(cachedDiscBitmap);
            if (old != null && !old.isRecycled()) {
                old.recycle();
            }
        }
    }

    @NonNull
    private static Bitmap buildVinylPlatterBitmap(final int size) {
        final Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bmp);
        final float c = size / 2f;
        final float radius = c * 0.98f;

        // Subtle outer bevel shadow
        final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        basePaint.setShader(new RadialGradient(
                c, c, radius,
                new int[]{Color.parseColor("#FF101013"), Color.parseColor("#FF1A1B1F"), Color.parseColor("#FF0B0B0E")},
                new float[]{0.0f, 0.85f, 1.0f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(c, c, radius, basePaint);

        // Diagonal sheen highlight
        final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheenPaint.setShader(new SweepGradient(
                c, c,
                new int[]{
                        Color.TRANSPARENT, Color.parseColor("#24FFFFFF"), Color.TRANSPARENT,
                        Color.TRANSPARENT, Color.parseColor("#1FFFFFFF"), Color.TRANSPARENT
                },
                new float[]{0f, 0.14f, 0.28f, 0.5f, 0.64f, 0.78f}));
        canvas.drawCircle(c, c, radius * 0.96f, sheenPaint);

        // Concentric vinyl grooves (drawn once into cached bitmap)
        final Paint groovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        groovePaint.setStyle(Paint.Style.STROKE);
        groovePaint.setStrokeWidth(Math.max(1f, size / 320f));
        groovePaint.setColor(Color.parseColor("#1FFFFFFF"));
        final float startR = radius * 0.50f;
        final float endR = radius * 0.94f;
        final float step = Math.max(3f, size / 72f);
        for (float r = startR; r < endR; r += step) {
            canvas.drawCircle(c, c, r, groovePaint);
        }

        // Subtle outer metallic rim
        final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(Math.max(1.5f, size / 180f));
        rimPaint.setColor(Color.parseColor("#33FFFFFF"));
        canvas.drawCircle(c, c, radius * 0.975f, rimPaint);

        return bmp;
    }

    public void setSong(@Nullable final Song song) {
        if (song == null || song.equals(Song.EMPTY_SONG)) {
            centerArtView.setImageResource(R.drawable.default_album_art);
            return;
        }
        try {
            GlideApp.with(this)
                    .load(VinylGlideExtension.getSongModel(song))
                    .songOptions(song)
                    .transform(new CircleCrop())
                    .placeholder(R.drawable.default_album_art)
                    .error(R.drawable.default_album_art)
                    .into(centerArtView);
        } catch (IllegalArgumentException ignored) {
            // View detached / activity destroyed
        }
    }

    public void setShowTonearm(final boolean show) {
        this.showTonearm = show;
        tonearmView.setVisibility(show ? VISIBLE : GONE);
        if (show) {
            tonearmView.setRotation(playing ? TONEARM_PLAY_DEG : TONEARM_REST_DEG);
        }
    }

    public void setPlaying(final boolean shouldPlay, final boolean animateTonearm) {
        if (this.playing == shouldPlay) {
            if (shouldPlay && (spinAnimator == null || !spinAnimator.isRunning()) && getVisibility() == VISIBLE) {
                startSpin();
            }
            return;
        }
        this.playing = shouldPlay;
        if (shouldPlay && getVisibility() == VISIBLE) {
            startSpin();
        } else {
            stopSpin();
        }
        if (showTonearm) {
            final float target = shouldPlay ? TONEARM_PLAY_DEG : TONEARM_REST_DEG;
            if (animateTonearm) {
                tonearmView.animate().rotation(target).setDuration(350L).start();
            } else {
                tonearmView.animate().cancel();
                tonearmView.setRotation(target);
            }
        }
    }

    public void pauseAnimationForHidden() {
        stopSpin();
    }

    private void startSpin() {
        if (spinAnimator != null) {
            spinAnimator.cancel();
        }
        final float current = discContainer.getRotation();
        discContainer.setLayerType(LAYER_TYPE_HARDWARE, null);
        spinAnimator = ObjectAnimator.ofFloat(discContainer, ROTATION, current, current + 360f);
        spinAnimator.setDuration(ROTATION_PERIOD_MS);
        spinAnimator.setInterpolator(new LinearInterpolator());
        spinAnimator.setRepeatCount(ObjectAnimator.INFINITE);
        spinAnimator.start();
    }

    private void stopSpin() {
        if (spinAnimator != null) {
            spinAnimator.cancel();
            spinAnimator = null;
        }
        discContainer.setLayerType(LAYER_TYPE_NONE, null);
    }

    @Override
    protected void onDetachedFromWindow() {
        stopSpin();
        tonearmView.animate().cancel();
        super.onDetachedFromWindow();
    }
}
