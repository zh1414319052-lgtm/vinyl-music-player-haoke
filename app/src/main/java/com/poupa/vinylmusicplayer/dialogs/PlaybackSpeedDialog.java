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

package com.poupa.vinylmusicplayer.dialogs;

import android.app.Dialog;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;

import com.afollestad.materialdialogs.MaterialDialog;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.helper.MusicPlayerRemote;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;
import com.poupa.vinylmusicplayer.util.SafeToast;

public class PlaybackSpeedDialog extends DialogFragment {
    private static final float MIN_SPEED = 0.5f;
    private static final float STEP = 0.05f;
    private static final int MAX_PROGRESS = 30; // 0.50 .. 2.00

    @NonNull
    public static PlaybackSpeedDialog newInstance() {
        return new PlaybackSpeedDialog();
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        final Context context = requireContext();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return new MaterialDialog.Builder(context)
                    .title(R.string.action_playback_speed)
                    .content(R.string.playback_speed_unsupported)
                    .positiveText(android.R.string.ok)
                    .build();
        }

        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 24, 48, 8);

        final TextView valueText = new TextView(context);
        valueText.setGravity(Gravity.CENTER_HORIZONTAL);
        valueText.setTextSize(18f);
        root.addView(valueText);

        final SeekBar seekBar = new SeekBar(context);
        seekBar.setMax(MAX_PROGRESS);
        final float currentSpeed = PreferenceUtil.getInstance().getPlaybackSpeed();
        seekBar.setProgress(speedToProgress(currentSpeed));
        valueText.setText(getString(R.string.playback_speed_value, currentSpeed));
        root.addView(seekBar);

        final LinearLayout presetsRow = new LinearLayout(context);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        presetsRow.setGravity(Gravity.CENTER);
        final float[] presets = {0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
        for (final float preset : presets) {
            final Button btn = new Button(context, null, android.R.attr.borderlessButtonStyle);
            btn.setText(String.format(java.util.Locale.US, "%.2gx", preset));
            btn.setMinimumWidth(0);
            btn.setMinWidth(0);
            btn.setPadding(12, 8, 12, 8);
            btn.setOnClickListener(v -> {
                seekBar.setProgress(speedToProgress(preset));
                applySpeed(context, preset, valueText);
            });
            presetsRow.addView(btn);
        }
        root.addView(presetsRow);

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                final float speed = progressToSpeed(progress);
                valueText.setText(getString(R.string.playback_speed_value, speed));
                if (fromUser) {
                    applySpeed(context, speed, valueText);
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
                .title(R.string.action_playback_speed)
                .customView(root, false)
                .neutralText(R.string.reset_action)
                .onNeutral((d, w) -> {
                    seekBar.setProgress(speedToProgress(1.0f));
                    applySpeed(context, 1.0f, valueText);
                })
                .positiveText(android.R.string.ok)
                .build();
    }

    private void applySpeed(@NonNull final Context context, final float speed, @NonNull final TextView label) {
        PreferenceUtil.getInstance().setPlaybackSpeed(speed);
        label.setText(getString(R.string.playback_speed_value, speed));
        if (!MusicPlayerRemote.setPlaybackSpeed(speed) && MusicPlayerRemote.isPlaying()) {
            SafeToast.show(context, R.string.playback_speed_unsupported);
        }
    }

    private static int speedToProgress(final float speed) {
        return Math.max(0, Math.min(MAX_PROGRESS, Math.round((speed - MIN_SPEED) / STEP)));
    }

    private static float progressToSpeed(final int progress) {
        return MIN_SPEED + progress * STEP;
    }
}
