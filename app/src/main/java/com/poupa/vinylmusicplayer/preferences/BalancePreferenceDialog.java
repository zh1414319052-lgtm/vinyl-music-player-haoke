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

package com.poupa.vinylmusicplayer.preferences;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;

import com.afollestad.materialdialogs.MaterialDialog;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;

public class BalancePreferenceDialog extends DialogFragment {
    @NonNull
    public static BalancePreferenceDialog newInstance() {
        return new BalancePreferenceDialog();
    }

    @NonNull
    public static String formatBalance(@NonNull final Context context, final float balance) {
        final int pct = Math.round(balance * 100f);
        if (pct == 0) {
            return context.getString(R.string.balance_center);
        } else if (pct < 0) {
            return context.getString(R.string.balance_left_pct, -pct);
        } else {
            return context.getString(R.string.balance_right_pct, pct);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        final Context context = requireContext();
        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 24, 48, 12);

        final TextView label = new TextView(context);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setTextSize(16f);
        root.addView(label);

        final SeekBar seekBar = new SeekBar(context);
        seekBar.setMax(200);
        final float current = PreferenceUtil.getInstance().getAudioBalance();
        seekBar.setProgress(Math.max(0, Math.min(200, Math.round((current + 1.0f) * 100f))));
        label.setText(formatBalance(context, current));
        root.addView(seekBar);

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                final float bal = (progress - 100) / 100f;
                label.setText(formatBalance(context, bal));
                if (fromUser) {
                    PreferenceUtil.getInstance().setAudioBalance(bal);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });

        return new MaterialDialog.Builder(context)
                .title(R.string.pref_title_audio_balance)
                .customView(root, false)
                .neutralText(R.string.balance_center)
                .onNeutral((d, w) -> {
                    seekBar.setProgress(100);
                    PreferenceUtil.getInstance().setAudioBalance(0.0f);
                    label.setText(formatBalance(context, 0.0f));
                })
                .positiveText(android.R.string.ok)
                .build();
    }
}
