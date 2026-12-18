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

        // default theme
        if (!ThemeStore.isConfigured(this, 1)) {
            ThemeStore.editTheme(this)
                    .primaryColorRes(R.color.md_indigo_500)
                    .accentColorRes(R.color.md_pink_A400)
                    .commit();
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
