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
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;

import com.afollestad.materialdialogs.DialogAction;
import com.afollestad.materialdialogs.MaterialDialog;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.discog.Discography;
import com.poupa.vinylmusicplayer.discog.tagging.ReplayGainScanner;
import com.poupa.vinylmusicplayer.helper.MusicPlayerRemote;
import com.poupa.vinylmusicplayer.model.Song;
import com.poupa.vinylmusicplayer.util.SafeToast;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class ReplayGainScanDialog extends DialogFragment {
    private static final String ARG_SONG_ID = "song_id";

    private final AtomicBoolean cancelFlag = new AtomicBoolean(false);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean scanning = false;

    @NonNull
    public static ReplayGainScanDialog newInstance() {
        return new ReplayGainScanDialog();
    }

    @NonNull
    public static ReplayGainScanDialog newInstance(final long songId) {
        final ReplayGainScanDialog dialog = new ReplayGainScanDialog();
        final Bundle args = new Bundle();
        args.putLong(ARG_SONG_ID, songId);
        dialog.setArguments(args);
        return dialog;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        final Context context = requireContext();
        final long songId = getArguments() != null ? getArguments().getLong(ARG_SONG_ID, -1L) : -1L;
        final boolean singleMode = songId > 0;

        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 24, 48, 8);

        final CheckBox onlyUntaggedCheck = new CheckBox(context);
        onlyUntaggedCheck.setText(R.string.rg_scan_only_untagged);
        onlyUntaggedCheck.setChecked(true);
        if (!singleMode) {
            root.addView(onlyUntaggedCheck);
        }

        final CheckBox writeTagsCheck = new CheckBox(context);
        writeTagsCheck.setText(R.string.rg_scan_write_tags);
        writeTagsCheck.setChecked(false);
        root.addView(writeTagsCheck);

        final TextView hintView = new TextView(context);
        hintView.setText(R.string.rg_scan_write_tags_hint);
        hintView.setTextSize(12f);
        hintView.setPadding(16, 4, 0, 12);
        root.addView(hintView);

        final ProgressBar progressBar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(singleMode);
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar);

        final TextView statusView = new TextView(context);
        statusView.setPadding(0, 8, 0, 4);
        statusView.setVisibility(View.GONE);
        root.addView(statusView);

        final MaterialDialog dialog = new MaterialDialog.Builder(context)
                .title(singleMode ? R.string.rg_scan_title_song : R.string.rg_scan_title_library)
                .customView(root, false)
                .autoDismiss(false)
                .positiveText(R.string.rg_scan_start)
                .negativeText(android.R.string.cancel)
                .onPositive((d, which) -> {
                    if (scanning) {
                        dismissAllowingStateLoss();
                        return;
                    }
                    final Context appCtx = context.getApplicationContext();
                    final boolean writeTags = writeTagsCheck.isChecked();
                    final boolean onlyUntagged = !singleMode && onlyUntaggedCheck.isChecked();
                    final List<Song> targets = singleMode
                            ? Collections.singletonList(Discography.getInstance().getSong(songId))
                            : Discography.getInstance().getAllSongs(null);
                    if (targets.isEmpty() || (singleMode && targets.get(0).equals(Song.EMPTY_SONG))) {
                        SafeToast.show(appCtx, R.string.rg_scan_empty);
                        dismissAllowingStateLoss();
                        return;
                    }

                    scanning = true;
                    cancelFlag.set(false);
                    onlyUntaggedCheck.setEnabled(false);
                    writeTagsCheck.setEnabled(false);
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setMax(targets.size());
                    progressBar.setProgress(0);
                    statusView.setVisibility(View.VISIBLE);
                    d.getActionButton(DialogAction.POSITIVE).setEnabled(false);

                    executor.execute(() -> {
                        if (singleMode) {
                            final ReplayGainScanner.ScanResult res =
                                    ReplayGainScanner.scanSingleTrack(appCtx, targets.get(0), writeTags, cancelFlag);
                            mainHandler.post(() -> {
                                scanning = false;
                                MusicPlayerRemote.refreshReplayGain();
                                if (!isAdded()) return;
                                if (res == null) {
                                    statusView.setText(R.string.rg_scan_done);
                                    SafeToast.show(appCtx, R.string.rg_scan_empty);
                                } else {
                                    final String msg = appCtx.getString(R.string.rg_scan_single_result, res.trackGainDb, res.trackPeak);
                                    statusView.setText(msg);
                                    SafeToast.show(appCtx, msg);
                                }
                                d.setActionButton(DialogAction.POSITIVE, android.R.string.ok);
                                d.getActionButton(DialogAction.POSITIVE).setEnabled(true);
                                d.setActionButton(DialogAction.NEGATIVE, null);
                            });
                        } else {
                            final ReplayGainScanner.BatchSummary summary = ReplayGainScanner.scanBatch(
                                    appCtx,
                                    targets,
                                    onlyUntagged,
                                    writeTags,
                                    cancelFlag,
                                    (done, total, title) -> mainHandler.post(() -> {
                                        if (!isAdded()) return;
                                        progressBar.setProgress(done);
                                        statusView.setText(appCtx.getString(R.string.rg_scan_progress, done, total) + "\n" + title);
                                    }));
                            mainHandler.post(() -> {
                                scanning = false;
                                MusicPlayerRemote.refreshReplayGain();
                                if (!isAdded()) return;
                                final String msg = summary.canceled
                                        ? appCtx.getString(R.string.rg_scan_canceled, summary.updated)
                                        : appCtx.getString(R.string.rg_scan_done,
                                                summary.updated, summary.skipped, summary.failed, summary.tagWriteFailed);
                                statusView.setText(msg);
                                SafeToast.show(appCtx, msg);
                                d.setActionButton(DialogAction.POSITIVE, android.R.string.ok);
                                d.getActionButton(DialogAction.POSITIVE).setEnabled(true);
                                d.setActionButton(DialogAction.NEGATIVE, null);
                            });
                        }
                    });
                })
                .onNegative((d, which) -> {
                    cancelFlag.set(true);
                    dismissAllowingStateLoss();
                })
                .build();

        return dialog;
    }

    @Override
    public void onDestroy() {
        cancelFlag.set(true);
        executor.shutdownNow();
        super.onDestroy();
    }
}
