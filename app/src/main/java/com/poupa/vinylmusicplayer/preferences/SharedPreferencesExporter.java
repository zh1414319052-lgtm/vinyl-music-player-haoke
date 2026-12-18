package com.poupa.vinylmusicplayer.preferences;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.google.gson.Gson;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.util.AppLocaleHelper;
import com.poupa.vinylmusicplayer.util.OopsHandler;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;
import com.poupa.vinylmusicplayer.util.SafeToast;

import java.io.FileWriter;
import java.io.IOException;
import java.util.Map;

public class SharedPreferencesExporter extends AppCompatActivity {
    private Context context;
    private static final String FILENAME = "filename";
    private SharedPreferences sharedPreferences;

    public static void start(@NonNull final Context context, @NonNull final String filename) {
        final Intent intent = new Intent(context, SharedPreferencesExporter.class);
        intent.putExtra(FILENAME, filename);
        context.startActivity(intent);
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLocaleHelper.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        context = getApplicationContext();
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        final Bundle bundle = getIntent() != null ? getIntent().getExtras() : null;
        final String filename = bundle != null ? bundle.getString(FILENAME) : null;
        if (filename == null) {
            SafeToast.show(context, R.string.cannot_export_settings);
            finish();
            return;
        }
        // Unless the selection has been cancelled, create the export file
        // Finishes the last activity to return to the settings activity.
        final ActivityResultLauncher<String> exportFilePicker = registerForActivityResult(new ActivityResultContracts.CreateDocument("text/plain"), result -> {
            // Unless the selection has been cancelled, create the export file
            if (result != null) {
                writeToExportFile(result);
            }
            // Finishes the last activity to return to the settings activity.
            this.finish();
        });
        exportFilePicker.launch(filename);
    }

    private void writeToExportFile(final Uri location) {
        try {
            final Gson gson = new Gson();
            final Map<String, ?> allPrefs = sharedPreferences.getAll();
            final Map<String, Object> exportablePrefs = PreferenceUtil.reducePreferencesToDeclared(allPrefs, key -> key.isExportImportable);

            final var packageInfo = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            exportablePrefs.put(PreferenceUtil.VERSION_NAME, packageInfo.versionName);
            exportablePrefs.put(PreferenceUtil.VERSION_CODE, packageInfo.versionCode);
            exportablePrefs.put(PreferenceUtil.FILE_FORMAT, SharedPreferencesImporter.CURRENT_FILE_FORMAT);

            // Try to open and write the export file with guaranteed close
            try (ParcelFileDescriptor file = context.getContentResolver().openFileDescriptor(location, "w")) {
                if (file == null) {
                    SafeToast.show(context, R.string.cannot_export_settings);
                    return;
                }
                try (FileWriter writer = new FileWriter(file.getFileDescriptor())) {
                    writer.write(gson.toJson(exportablePrefs));
                }
            }
        } catch (final IOException | PackageManager.NameNotFoundException | SecurityException exception) {
            // An error happened while writing the line
            SafeToast.show(context, R.string.cannot_export_settings);
            OopsHandler.collectStackTrace(exception);
        }
    }
}