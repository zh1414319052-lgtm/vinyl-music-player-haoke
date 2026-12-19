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

package com.poupa.vinylmusicplayer.updates;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.method.ScrollingMovementMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.updates.HaokeUpdateModels.Release;
import com.poupa.vinylmusicplayer.util.AppLocaleHelper;

/**
 * Style A (Warm Dark Vinyl Studio) signed update dialog.
 * Displays release notes strictly as plain text (never parsed as HTML).
 */
public final class UpdateAvailableDialog {
    private UpdateAvailableDialog() {
    }

    @NonNull
    public static Dialog show(@NonNull final Context context,
                              @NonNull final Release release,
                              @NonNull final HaokeUpdateRuntime runtime) {
        final float density = context.getResources().getDisplayMetrics().density;
        final int textPrimary = ContextCompat.getColor(context, R.color.vinyl_studio_text_primary);
        final int textContent = ContextCompat.getColor(context, R.color.vinyl_studio_text_content);
        final int textSecondary = ContextCompat.getColor(context, R.color.vinyl_studio_text_secondary);
        final int amber = ContextCompat.getColor(context, R.color.vinyl_studio_amber);
        final int onAmber = ContextCompat.getColor(context, R.color.vinyl_studio_on_amber);
        final int pillBg = ContextCompat.getColor(context, R.color.vinyl_studio_surface_pill);
        final int amberStroke = ContextCompat.getColor(context, R.color.vinyl_studio_amber_stroke);

        final boolean zh = AppLocaleHelper.isChinesePrimary();
        String notes = zh ? firstNonBlank(release.notesZh, release.notesEn)
                : firstNonBlank(release.notesEn, release.notesZh);
        if (notes == null) {
            notes = context.getString(R.string.haoke_update_default_notes);
        }

        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22, density), dp(22, density), dp(22, density), dp(16, density));

        final TextView titleView = new TextView(context);
        titleView.setText(context.getString(R.string.haoke_update_available_title, release.versionName));
        titleView.setTextColor(textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(titleView);

        final ScrollView scroll = new ScrollView(context);
        final LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollLp.topMargin = dp(12, density);
        scrollLp.bottomMargin = dp(18, density);
        scroll.setLayoutParams(scrollLp);
        scroll.setVerticalScrollBarEnabled(true);

        final TextView notesView = new TextView(context);
        notesView.setText(notes);
        notesView.setTextColor(textContent);
        notesView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        notesView.setLineSpacing(dp(3, density), 1.15f);
        notesView.setMaxHeight(dp(200, density));
        notesView.setMovementMethod(new ScrollingMovementMethod());
        scroll.addView(notesView);
        root.addView(scroll);

        final AlertDialog dialog = new AlertDialog.Builder(context, R.style.ThemeOverlay_Vinyl_AlertDialog)
                .setView(root)
                .setOnDismissListener(d -> runtime.onOfferDismissed())
                .create();

        final Button downloadBtn = new Button(context);
        downloadBtn.setText(R.string.haoke_update_view);
        downloadBtn.setTextColor(onAmber);
        downloadBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        downloadBtn.setTypeface(Typeface.DEFAULT_BOLD);
        downloadBtn.setAllCaps(false);
        downloadBtn.setBackground(roundRect(amber, 0, 0, dp(22, density)));
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            downloadBtn.setStateListAnimator(null);
        }
        downloadBtn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44, density)));
        downloadBtn.setOnClickListener(v -> {
            runtime.onUserOpenDownload();
            dialog.dismiss();
        });
        root.addView(downloadBtn);

        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(10, density);
        row.setLayoutParams(rowLp);

        final Button versionPageBtn = new Button(context);
        versionPageBtn.setText(R.string.haoke_update_version_page);
        versionPageBtn.setTextColor(textPrimary);
        versionPageBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        versionPageBtn.setAllCaps(false);
        versionPageBtn.setBackground(roundRect(pillBg, dp(1, density), amberStroke, dp(20, density)));
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            versionPageBtn.setStateListAnimator(null);
        }
        final LinearLayout.LayoutParams pageLp = new LinearLayout.LayoutParams(0, dp(40, density), 1f);
        pageLp.setMarginEnd(dp(8, density));
        versionPageBtn.setLayoutParams(pageLp);
        versionPageBtn.setOnClickListener(v -> {
            runtime.onUserOpenVersionPage();
            dialog.dismiss();
        });

        final Button laterBtn = new Button(context);
        laterBtn.setText(R.string.haoke_update_later);
        laterBtn.setTextColor(textPrimary);
        laterBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        laterBtn.setAllCaps(false);
        laterBtn.setBackground(roundRect(pillBg, dp(1, density), amberStroke, dp(20, density)));
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            laterBtn.setStateListAnimator(null);
        }
        laterBtn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(40, density), 1f));
        laterBtn.setOnClickListener(v -> {
            runtime.onUserLater();
            dialog.dismiss();
        });

        row.addView(versionPageBtn);
        row.addView(laterBtn);
        root.addView(row);

        final TextView ignoreBtn = new TextView(context);
        ignoreBtn.setText(R.string.haoke_update_ignore);
        ignoreBtn.setTextColor(textSecondary);
        ignoreBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        ignoreBtn.setGravity(Gravity.CENTER);
        ignoreBtn.setPadding(dp(12, density), dp(12, density), dp(12, density), dp(4, density));
        ignoreBtn.setOnClickListener(v -> {
            runtime.onUserIgnore();
            dialog.dismiss();
        });
        root.addView(ignoreBtn);

        dialog.show();
        final Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            root.setBackground(ContextCompat.getDrawable(context, R.drawable.bg_vinyl_dialog_dark));
            window.setDimAmount(0.6f);
            final int maxW = (int) (context.getResources().getDisplayMetrics().widthPixels * 0.88f);
            window.setLayout(maxW, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return dialog;
    }

    private static String firstNonBlank(final String first, final String second) {
        if (first != null && !first.trim().isEmpty()) {
            return first;
        }
        if (second != null && !second.trim().isEmpty()) {
            return second;
        }
        return null;
    }

    private static int dp(final int value, final float density) {
        return Math.round(value * density);
    }

    private static GradientDrawable roundRect(final int fill, final int strokeWidth,
                                              final int strokeColor, final int radiusPx) {
        final GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(fill);
        drawable.setCornerRadius(radiusPx);
        if (strokeWidth > 0) {
            drawable.setStroke(strokeWidth, strokeColor);
        }
        return drawable;
    }
}
