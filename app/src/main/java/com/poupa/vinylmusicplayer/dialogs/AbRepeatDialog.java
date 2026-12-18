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
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;

import com.afollestad.materialdialogs.MaterialDialog;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.helper.MusicPlayerRemote;
import com.poupa.vinylmusicplayer.util.MusicUtil;
import com.poupa.vinylmusicplayer.util.SafeToast;

public class AbRepeatDialog extends DialogFragment {
    @NonNull
    public static AbRepeatDialog newInstance() {
        return new AbRepeatDialog();
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        final Context context = requireContext();
        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 24, 48, 12);

        final TextView pointAText = new TextView(context);
        pointAText.setTextSize(16f);
        pointAText.setPadding(0, 8, 0, 8);
        root.addView(pointAText);

        final TextView pointBText = new TextView(context);
        pointBText.setTextSize(16f);
        pointBText.setPadding(0, 8, 0, 16);
        root.addView(pointBText);

        final LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER);

        final Button btnA = new Button(context, null, android.R.attr.borderlessButtonStyle);
        btnA.setText(R.string.ab_repeat_set_a);
        btnRow.addView(btnA);

        final Button btnB = new Button(context, null, android.R.attr.borderlessButtonStyle);
        btnB.setText(R.string.ab_repeat_set_b);
        btnRow.addView(btnB);

        root.addView(btnRow);

        final Runnable refresh = () -> {
            final int a = MusicPlayerRemote.getAbRepeatA();
            final int b = MusicPlayerRemote.getAbRepeatB();
            pointAText.setText(getString(R.string.ab_repeat_point_a,
                    a >= 0 ? MusicUtil.getReadableDurationString(a) : getString(R.string.ab_repeat_unset)));
            pointBText.setText(getString(R.string.ab_repeat_point_b,
                    b >= 0 ? MusicUtil.getReadableDurationString(b) : getString(R.string.ab_repeat_unset)));
        };
        refresh.run();

        btnA.setOnClickListener(v -> {
            MusicPlayerRemote.setAbRepeatA(Math.max(0, MusicPlayerRemote.getSongProgressMillis()));
            refresh.run();
        });
        btnB.setOnClickListener(v -> {
            final int pos = Math.max(0, MusicPlayerRemote.getSongProgressMillis());
            final int a = MusicPlayerRemote.getAbRepeatA();
            if (a < 0) {
                MusicPlayerRemote.setAbRepeatA(0);
            }
            if (!MusicPlayerRemote.setAbRepeatB(pos)) {
                SafeToast.show(context, R.string.ab_repeat_invalid_b);
            }
            refresh.run();
        });

        return new MaterialDialog.Builder(context)
                .title(R.string.action_ab_repeat)
                .customView(root, false)
                .neutralText(R.string.clear_action)
                .onNeutral((d, w) -> {
                    MusicPlayerRemote.clearAbRepeat();
                    SafeToast.show(context, R.string.ab_repeat_cleared);
                })
                .positiveText(android.R.string.ok)
                .build();
    }
}
