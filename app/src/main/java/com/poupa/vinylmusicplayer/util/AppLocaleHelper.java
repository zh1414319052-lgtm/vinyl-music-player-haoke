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
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;
import android.util.DisplayMetrics;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Resolves the application UI language strictly from the FIRST entry in the system
 * preferred language list (never scanning secondary fallback entries):
 * - Any zh* variant (zh, zh-CN, zh-TW, zh-HK, zh-MO, zh-SG, zh-Hans, zh-Hant) -> Simplified Chinese (zh-CN)
 * - en* or any non-zh language (or unknown) -> English (en)
 */
public final class AppLocaleHelper {
    private AppLocaleHelper() {
    }

    @NonNull
    public static Locale getSystemPrimaryLocale() {
        try {
            final Resources sysRes = Resources.getSystem();
            if (sysRes != null) {
                final Configuration sysConfig = sysRes.getConfiguration();
                if (sysConfig != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        final LocaleList list = sysConfig.getLocales();
                        if (list != null && !list.isEmpty()) {
                            final Locale first = list.get(0);
                            if (first != null) {
                                return first;
                            }
                        }
                    }
                    @SuppressWarnings("deprecation")
                    final Locale legacy = sysConfig.locale;
                    if (legacy != null) {
                        return legacy;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Fall through to English when system resources are unavailable
        }
        return Locale.ENGLISH;
    }

    @NonNull
    public static Locale resolveAppLocale(@Nullable final Locale primaryLocale) {
        if (primaryLocale == null) {
            return Locale.ENGLISH;
        }
        final String language = primaryLocale.getLanguage();
        if (language != null && "zh".equalsIgnoreCase(language.trim())) {
            return Locale.SIMPLIFIED_CHINESE;
        }
        return Locale.ENGLISH;
    }

    @NonNull
    public static Locale resolveAppLocaleFromLanguageTags(@Nullable final String... languageTags) {
        if (languageTags == null || languageTags.length == 0 || languageTags[0] == null) {
            return Locale.ENGLISH;
        }
        final String first = languageTags[0].trim();
        if (first.isEmpty()) {
            return Locale.ENGLISH;
        }
        final String normalized = first.replace('_', '-').toLowerCase(Locale.ROOT);
        if ("zh".equals(normalized) || normalized.startsWith("zh-")) {
            return Locale.SIMPLIFIED_CHINESE;
        }
        return Locale.ENGLISH;
    }

    public static boolean isChinesePrimary() {
        final Locale target = resolveAppLocale(getSystemPrimaryLocale());
        return "zh".equalsIgnoreCase(target.getLanguage());
    }

    @Nullable
    public static Context wrapContext(@Nullable final Context base) {
        if (base == null) {
            return null;
        }
        final Locale target = resolveAppLocale(getSystemPrimaryLocale());
        Locale.setDefault(target);

        final Resources res = base.getResources();
        if (res == null) {
            return base;
        }
        final Configuration config = new Configuration(res.getConfiguration());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocale(target);
            final LocaleList singleList = new LocaleList(target);
            LocaleList.setDefault(singleList);
            config.setLocales(singleList);
            return base.createConfigurationContext(config);
        } else {
            config.setLocale(target);
            return base.createConfigurationContext(config);
        }
    }

    public static void applyToApplication(@Nullable final Context appContext) {
        if (appContext == null) {
            return;
        }
        final Locale target = resolveAppLocale(getSystemPrimaryLocale());
        Locale.setDefault(target);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            LocaleList.setDefault(new LocaleList(target));
        }
        final Resources res = appContext.getResources();
        if (res != null) {
            final Configuration config = new Configuration(res.getConfiguration());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                config.setLocale(target);
                config.setLocales(new LocaleList(target));
            } else {
                config.setLocale(target);
            }
            @SuppressWarnings("deprecation")
            final DisplayMetrics dm = res.getDisplayMetrics();
            @SuppressWarnings("deprecation")
            final Resources targetRes = res;
            targetRes.updateConfiguration(config, dm);
        }
    }
}
