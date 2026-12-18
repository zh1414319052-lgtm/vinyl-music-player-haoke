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

package com.poupa.vinylmusicplayer.util;

import android.content.Context;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.kabouzeid.appthemehelper.ThemeStore;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.appshortcuts.DynamicShortcutManager;

/**
 * Applies Android 12+ (Material You) wallpaper-derived dynamic primary/accent colors when enabled.
 */
public final class DynamicThemeUtil {
    private DynamicThemeUtil() {
    }

    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
    }

    public static void applyIfEnabled(@NonNull final Context context) {
        if (!isSupported() || !PreferenceUtil.getInstance().isDynamicColorsEnabled()) {
            return;
        }
        try {
            final int themeRes = PreferenceUtil.getInstance().getGeneralTheme();
            final boolean isDark = (themeRes == R.style.Theme_VinylMusicPlayer
                    || themeRes == R.style.Theme_VinylMusicPlayer_Black);
            final int primary = ContextCompat.getColor(
                    context,
                    isDark ? android.R.color.system_accent1_700 : android.R.color.system_accent1_600);
            final int accent = ContextCompat.getColor(
                    context,
                    isDark ? android.R.color.system_accent3_400 : android.R.color.system_accent3_600);

            if (ThemeStore.primaryColor(context) != primary || ThemeStore.accentColor(context) != accent) {
                ThemeStore.editTheme(context)
                        .primaryColor(primary)
                        .accentColor(accent)
                        .commit();
            }
        } catch (Throwable ignored) {
            // Gracefully keep existing colors on ROMs without Monet system color resources
        }
    }

    public static void setEnabled(@NonNull final Context context, final boolean enabled) {
        final PreferenceUtil prefs = PreferenceUtil.getInstance();
        final boolean wasEnabled = prefs.isDynamicColorsEnabled();
        if (enabled && !wasEnabled) {
            prefs.setManualColors(prefs.getPrimaryColor(), prefs.getAccentColor());
        }
        prefs.setDynamicColorsEnabled(enabled);
        if (enabled) {
            applyIfEnabled(context);
        } else {
            final int manualPrimary = prefs.getManualPrimaryColor();
            final int manualAccent = prefs.getManualAccentColor();
            prefs.setPrimaryColor(manualPrimary);
            prefs.setAccentColor(manualAccent);
            ThemeStore.editTheme(context)
                    .primaryColor(manualPrimary)
                    .accentColor(manualAccent)
                    .commit();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            new DynamicShortcutManager(context).updateDynamicShortcuts();
        }
    }
}
