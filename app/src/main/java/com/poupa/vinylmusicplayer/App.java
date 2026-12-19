package com.poupa.vinylmusicplayer;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.multidex.MultiDexApplication;

import com.kabouzeid.appthemehelper.ThemeStore;
import com.poupa.vinylmusicplayer.appshortcuts.DynamicShortcutManager;
import com.poupa.vinylmusicplayer.discog.Discography;
import com.poupa.vinylmusicplayer.model.Album;
import com.poupa.vinylmusicplayer.model.Artist;
import com.poupa.vinylmusicplayer.model.Genre;
import com.poupa.vinylmusicplayer.model.Song;
import com.poupa.vinylmusicplayer.util.AppLocaleHelper;
import com.poupa.vinylmusicplayer.util.DynamicThemeUtil;

/**
 * @author Karim Abou Zeid (kabouzeid)
 */
public class App extends MultiDexApplication {
    public static final String TAG = App.class.getSimpleName();
    public static final boolean DYNAMICS_PROCESSING_AVAILABLE = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;

    private static App app;

    private static Context context;

    private static Discography discography = null;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLocaleHelper.wrapContext(base));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        app = this;

        AppLocaleHelper.applyToApplication(this);
        context = getApplicationContext();
        AppLocaleHelper.applyToApplication(context);

        // default theme: Style A - Warm Dark Vinyl Studio
        if (!ThemeStore.isConfigured(this, 2)) {
            ThemeStore.editTheme(this)
                    .primaryColorRes(R.color.vinyl_studio_bg)
                    .accentColorRes(R.color.vinyl_studio_amber)
                    .navigationBarColorRes(R.color.vinyl_studio_bg)
                    .coloredNavigationBar(true)
                    .commit();
            com.poupa.vinylmusicplayer.util.PreferenceUtil.getInstance().setPrimaryColor(0xFF101012);
            com.poupa.vinylmusicplayer.util.PreferenceUtil.getInstance().setAccentColor(0xFFE0A458);
            final android.content.SharedPreferences prefs = android.preference.PreferenceManager.getDefaultSharedPreferences(this);
            final android.content.SharedPreferences.Editor editor = prefs.edit();
            if (!prefs.contains(com.poupa.vinylmusicplayer.util.PreferenceUtil.GENERAL_THEME)) {
                editor.putString(com.poupa.vinylmusicplayer.util.PreferenceUtil.GENERAL_THEME, "dark");
            }
            if (!prefs.contains(com.poupa.vinylmusicplayer.util.PreferenceUtil.THEME_STYLE)) {
                editor.putString(com.poupa.vinylmusicplayer.util.PreferenceUtil.THEME_STYLE,
                        com.poupa.vinylmusicplayer.util.PreferenceUtil.ROUNDED_THEME);
            }
            if (!prefs.contains(com.poupa.vinylmusicplayer.util.PreferenceUtil.COLORED_NAVBAR)) {
                editor.putBoolean(com.poupa.vinylmusicplayer.util.PreferenceUtil.COLORED_NAVBAR, true);
            }
            editor.apply();
        }
        DynamicThemeUtil.applyIfEnabled(this);

        // setup discography
        discography = new Discography();

        refreshLocalizedStaticStrings();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        AppLocaleHelper.applyToApplication(this);
        if (context != null && context != this) {
            AppLocaleHelper.applyToApplication(context);
        }
        refreshLocalizedStaticStrings();
    }

    public void refreshLocalizedStaticStrings() {
        final Resources resources = getResources();
        Artist.UNKNOWN_ARTIST_DISPLAY_NAME = resources.getString(R.string.unknown_artist);
        Album.UNKNOWN_ALBUM_DISPLAY_NAME = resources.getString(R.string.unknown_album);
        Genre.UNKNOWN_GENRE_DISPLAY_NAME = resources.getString(R.string.unknown_genre);
        Song.UNTITLED_DISPLAY_NAME = resources.getString(R.string.untitled_song);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            new DynamicShortcutManager(this).initDynamicShortcuts();
        }
    }

    public static App getInstance() {
        return app;
    }

    public static Context getStaticContext() {
        return context;
    }

    @NonNull
    public static Discography getDiscography() {
        return discography;
    }
}
