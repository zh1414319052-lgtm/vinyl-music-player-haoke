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

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.util.AppLocaleHelper;
import com.poupa.vinylmusicplayer.util.OopsHandler;
import com.poupa.vinylmusicplayer.util.SafeToast;

import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.Executors;

public class FullBackupActivity extends AppCompatActivity {
    public static final String EXTRA_MODE = "backup_mode";
    public static final String MODE_EXPORT = "export";
    public static final String MODE_IMPORT = "import";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public static void startExport(@NonNull final Context context) {
        final Intent intent = new Intent(context, FullBackupActivity.class);
        intent.putExtra(EXTRA_MODE, MODE_EXPORT);
        context.startActivity(intent);
    }

    @NonNull
    public static Intent createImportIntent(@NonNull final Context context) {
        final Intent intent = new Intent(context, FullBackupActivity.class);
        intent.putExtra(EXTRA_MODE, MODE_IMPORT);
        return intent;
    }

    @Override
    protected void attachBaseContext(final Context newBase) {
        super.attachBaseContext(AppLocaleHelper.wrapContext(newBase));
    }

    @Override
    protected void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final String mode = getIntent() != null ? getIntent().getStringExtra(EXTRA_MODE) : MODE_EXPORT;
        final Context appContext = getApplicationContext();

        final ActivityResultLauncher<String> exportLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/zip"),
                uri -> {
                    if (uri == null) {
                        finish();
                        return;
                    }
                    runExport(appContext, uri);
                });

        final ActivityResultLauncher<String[]> importLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri == null) {
                        finish();
                        return;
                    }
                    runImport(appContext, uri);
                });

        if (MODE_IMPORT.equals(mode)) {
            importLauncher.launch(new String[]{"application/zip", "application/octet-stream", "*/*"});
        } else {
            final String date = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
            exportLauncher.launch("vinyl_backup_" + date + ".zip");
        }
    }

    private void runExport(@NonNull final Context appContext, @NonNull final Uri uri) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try (OutputStream out = appContext.getContentResolver().openOutputStream(uri)) {
                if (out == null) {
                    postToastAndFinish(appContext, appContext.getString(R.string.backup_export_failed), RESULT_CANCELED);
                    return;
                }
                final FullBackupManager.ExportSummary summary = FullBackupManager.exportBackup(appContext, out);
                postToastAndFinish(appContext,
                        appContext.getString(R.string.backup_export_success, summary.playlistCount),
                        RESULT_OK);
            } catch (Exception e) {
                OopsHandler.collectStackTrace(e);
                postToastAndFinish(appContext, appContext.getString(R.string.backup_export_failed), RESULT_CANCELED);
            }
        });
    }

    private void runImport(@NonNull final Context appContext, @NonNull final Uri uri) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try (InputStream in = appContext.getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    postToastAndFinish(appContext, appContext.getString(R.string.backup_import_failed), RESULT_CANCELED);
                    return;
                }
                final FullBackupManager.ImportSummary summary = FullBackupManager.importBackup(appContext, in);
                if (!summary.validArchive) {
                    postToastAndFinish(appContext, appContext.getString(R.string.backup_invalid_format), RESULT_CANCELED);
                    return;
                }
                postToastAndFinish(appContext,
                        appContext.getString(R.string.backup_import_success, summary.playlistCount, summary.skippedSongs),
                        RESULT_OK);
            } catch (Exception e) {
                OopsHandler.collectStackTrace(e);
                postToastAndFinish(appContext, appContext.getString(R.string.backup_import_failed), RESULT_CANCELED);
            }
        });
    }

    private void postToastAndFinish(@NonNull final Context appContext, @NonNull final String message, final int resultCode) {
        mainHandler.post(() -> {
            SafeToast.show(appContext, message);
            setResult(resultCode);
            finish();
        });
    }
}
