package com.poupa.vinylmusicplayer.preferences;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.ToNumberPolicy;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.util.AppLocaleHelper;
import com.poupa.vinylmusicplayer.util.OopsHandler;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;
import com.poupa.vinylmusicplayer.util.SafeToast;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;

public class SharedPreferencesImporter extends AppCompatActivity {

    private Context context;
    private ActivityResultLauncher importFilePicker;

    private SharedPreferences sharedPreferences;

    static final String CURRENT_FILE_FORMAT = "json";

    static final int MIN_COMPATIBLE_VERSION = 192;
    static final int MAX_COMPATIBLE_VERSION = Integer.MAX_VALUE;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLocaleHelper.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        this.context = this.getApplicationContext();
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this.context);
        importFilePicker = registerForActivityResult(new ActivityResultContracts.OpenDocument(), result -> {
            // Unless the selection has been cancelled, create the export file
            if(result != null) {
                importSettings(result);
            }
            // Finishes the last activity to return to the settings activity.
            this.finish();
        });
        importFilePicker.launch(new String[]{"text/plain"});
    }

    private void importSettings(Uri location) {
        // Prepare the table used to store the lines
        Map<String, ?> preferences;
        Gson gson = new GsonBuilder().setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE).create();
        SharedPreferences.Editor spEditor = sharedPreferences.edit();

        try (ParcelFileDescriptor file = this.context.getContentResolver().openFileDescriptor(location, "r")) {
            if (file == null) {
                SafeToast.show(this.context, R.string.cannot_import_settings);
                return;
            }

            try (BufferedReader reader = new BufferedReader(new FileReader(file.getFileDescriptor()))) {
                preferences = gson.fromJson(reader, Map.class);
            }

            if (preferences == null) {
                SafeToast.show(this.context, R.string.cannot_import_settings);
                return;
            }

            final Object rawFormat = preferences.get(PreferenceUtil.FILE_FORMAT);
            final String fileFormat = rawFormat instanceof String ? (String) rawFormat : null;
            if (!Objects.equals(fileFormat, CURRENT_FILE_FORMAT)) {
                SafeToast.show(this.context, R.string.unsupported_saved_pref_format);
                return;
            }

            final Object rawVersion = preferences.get(PreferenceUtil.VERSION_CODE);
            if (!(rawVersion instanceof Number)) {
                SafeToast.show(this.context, R.string.cannot_import_settings);
                return;
            }
            final int savedPrefsVersionCode = Math.toIntExact(((Number) rawVersion).longValue());

            if (MIN_COMPATIBLE_VERSION <= savedPrefsVersionCode && savedPrefsVersionCode <= MAX_COMPATIBLE_VERSION) {
                for (Map.Entry<?, ?> entry : preferences.entrySet()) {
                    if (!(entry.getKey() instanceof String)) continue;
                    final String key = (String) entry.getKey();
                    if (Objects.equals(key, PreferenceUtil.FILE_FORMAT) || Objects.equals(key, PreferenceUtil.VERSION_CODE)) continue;

                    final Object object = entry.getValue();
                    if (object instanceof String) {
                        spEditor.putString(key, (String) object);
                    } else if (object instanceof Long) {
                        spEditor.putInt(key, Math.toIntExact((Long) object));
                    } else if (object instanceof Boolean) {
                        spEditor.putBoolean(key, (Boolean) object);
                    } else if (object instanceof Float) {
                        spEditor.putFloat(key, (Float) object);
                    } else if (object instanceof Double) {
                        spEditor.putFloat(key, ((Double) object).floatValue());
                    }
                }
                spEditor.apply();
            } else {
                // Future version of the app needs to come back here and provide importer/converter code
                SafeToast.show(this.context, R.string.unsupported_saved_pref_version);
            }
        } catch (IOException | JsonParseException | ArithmeticException | ClassCastException | SecurityException exception) {
            // An error happened while reading or parsing the file
            SafeToast.show(this.context, R.string.cannot_import_settings);
            OopsHandler.collectStackTrace(exception);
        }
    }

}
