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
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;

import com.afollestad.materialdialogs.MaterialDialog;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.dialogs.BlacklistFolderChooserDialog;
import com.poupa.vinylmusicplayer.provider.VinylExtrasStore;
import com.poupa.vinylmusicplayer.service.MusicService;

import java.io.File;
import java.util.ArrayList;

public class WhitelistPreferenceDialog extends DialogFragment implements BlacklistFolderChooserDialog.FolderCallback {
    private static final String TAG_CHOOSER = "WHITELIST_FOLDER_CHOOSER";

    private ArrayList<String> paths;

    public static WhitelistPreferenceDialog newInstance() {
        return new WhitelistPreferenceDialog();
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        final Context context = requireContext();
        final BlacklistFolderChooserDialog existing =
                (BlacklistFolderChooserDialog) getChildFragmentManager().findFragmentByTag(TAG_CHOOSER);
        if (existing != null) {
            existing.setCallback(this);
        }

        paths = VinylExtrasStore.getInstance(context).getWhitelistPaths();
        return new MaterialDialog.Builder(context)
                .title(R.string.whitelist_folders)
                .positiveText(android.R.string.ok)
                .neutralText(R.string.clear_action)
                .negativeText(R.string.add_action)
                .items(paths)
                .autoDismiss(false)
                .itemsCallback((materialDialog, view, i, charSequence) -> new MaterialDialog.Builder(context)
                        .title(R.string.remove_from_whitelist)
                        .content(getString(R.string.do_you_want_to_remove_from_the_whitelist, charSequence))
                        .positiveText(R.string.remove_action)
                        .negativeText(android.R.string.cancel)
                        .onPositive((d, action) -> {
                            VinylExtrasStore.getInstance(context).removeWhitelistPath(charSequence.toString());
                            notifyChanged(context);
                            refreshData(context);
                        }).show())
                .onNeutral((materialDialog, dialogAction) -> new MaterialDialog.Builder(context)
                        .title(R.string.clear_whitelist)
                        .content(R.string.do_you_want_to_clear_the_whitelist)
                        .positiveText(R.string.clear_action)
                        .negativeText(android.R.string.cancel)
                        .onPositive((d, action) -> {
                            VinylExtrasStore.getInstance(context).clearWhitelist();
                            notifyChanged(context);
                            refreshData(context);
                        }).show())
                .onNegative((materialDialog, dialogAction) -> {
                    final BlacklistFolderChooserDialog dialog = BlacklistFolderChooserDialog.create();
                    dialog.setCallback(WhitelistPreferenceDialog.this);
                    dialog.show(getChildFragmentManager(), TAG_CHOOSER);
                })
                .onPositive((materialDialog, dialogAction) -> dismiss())
                .build();
    }

    private void refreshData(@NonNull final Context context) {
        paths = VinylExtrasStore.getInstance(context).getWhitelistPaths();
        final MaterialDialog dialog = (MaterialDialog) getDialog();
        if (dialog != null) {
            dialog.setItems(paths.toArray(new String[0]));
        }
    }

    private static void notifyChanged(@NonNull final Context context) {
        context.sendBroadcast(new Intent(MusicService.MEDIA_STORE_CHANGED));
    }

    @Override
    public void onFolderSelection(@NonNull BlacklistFolderChooserDialog folderChooserDialog, @NonNull File file) {
        final Context context = getContext();
        if (context == null) return;
        VinylExtrasStore.getInstance(context).addWhitelistPath(file.getAbsolutePath());
        notifyChanged(context);
        refreshData(context);
    }
}
