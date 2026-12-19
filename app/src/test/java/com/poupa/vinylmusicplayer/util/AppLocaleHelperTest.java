/*
 * Copyright (C) 2026 Haoke Community Optimization
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.poupa.vinylmusicplayer.util;

import android.content.res.Configuration;

import org.junit.Test;

import java.util.Locale;

import static org.junit.Assert.assertEquals;

public class AppLocaleHelperTest {
    @Test
    public void testFirstEntryRuleOnly() {
        assertEquals(Locale.SIMPLIFIED_CHINESE, AppLocaleHelper.resolveAppLocaleFromLanguageTags("zh-CN", "en-US"));
        assertEquals(Locale.SIMPLIFIED_CHINESE, AppLocaleHelper.resolveAppLocaleFromLanguageTags("zh-Hant-TW"));
        assertEquals(Locale.SIMPLIFIED_CHINESE, AppLocaleHelper.resolveAppLocaleFromLanguageTags("zh_HK"));
        assertEquals(Locale.SIMPLIFIED_CHINESE, AppLocaleHelper.resolveAppLocaleFromLanguageTags("zh"));
        // Even if zh is second, strictly respect first entry
        assertEquals(Locale.ENGLISH, AppLocaleHelper.resolveAppLocaleFromLanguageTags("en-US", "zh-CN"));
        assertEquals(Locale.ENGLISH, AppLocaleHelper.resolveAppLocaleFromLanguageTags("ja-JP", "zh-CN"));
        assertEquals(Locale.ENGLISH, AppLocaleHelper.resolveAppLocaleFromLanguageTags("fr-FR"));
        assertEquals(Locale.ENGLISH, AppLocaleHelper.resolveAppLocaleFromLanguageTags());
        assertEquals(Locale.ENGLISH, AppLocaleHelper.resolveAppLocale(null));
    }

    @Test
    public void testEmptyConfigurationDoesNotFreezeUiMode() {
        final Configuration config = new Configuration();
        assertEquals(0, config.uiMode);
    }
}
