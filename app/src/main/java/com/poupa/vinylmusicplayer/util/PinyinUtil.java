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

import android.os.Build;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.charset.Charset;
import java.text.Collator;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Zero-dependency Chinese Pinyin sort key and fast-scroll section index helper.
 * Uses Android ICU Transliterator on API 24+ and falls back to GB2312 code-point boundaries.
 */
public final class PinyinUtil {
    private static final LruCache<String, String> SORT_KEY_CACHE = new LruCache<>(4096);
    private static final LruCache<String, String> SECTION_CACHE = new LruCache<>(4096);
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Collator CHINA_COLLATOR = Collator.getInstance(Locale.CHINA);

    private static final int[] GB2312_POS_BOUNDARIES = {
            1601, 1637, 1833, 2078, 2274, 2302, 2433, 2594, 2787,
            3106, 3212, 3472, 3635, 3722, 3730, 3858, 4027, 4086,
            4390, 4558, 4684, 4925, 5249, 5590
    };
    private static final char[] GB2312_INITIALS = {
            'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'j',
            'k', 'l', 'm', 'n', 'o', 'p', 'q', 'r', 's',
            't', 'w', 'x', 'y', 'z'
    };

    private static volatile boolean icuInitialized = false;
    private static volatile Object icuTransliterator = null;
    private static Charset gb2312Charset;

    private PinyinUtil() {
    }

    private static boolean isHanChar(final char ch) {
        final Character.UnicodeBlock block = Character.UnicodeBlock.of(ch);
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                || block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A
                || block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS;
    }

    private static boolean containsHan(@NonNull final String s) {
        for (int i = 0; i < s.length(); i++) {
            if (isHanChar(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private static String transliterateWithIcu(@NonNull final String input) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return null;
        }
        if (!icuInitialized) {
            synchronized (PinyinUtil.class) {
                if (!icuInitialized) {
                    try {
                        icuTransliterator = android.icu.text.Transliterator.getInstance("Han-Latin; Latin-ASCII");
                    } catch (Throwable ignored) {
                        icuTransliterator = null;
                    }
                    icuInitialized = true;
                }
            }
        }
        final Object tr = icuTransliterator;
        if (tr == null) {
            return null;
        }
        try {
            return ((android.icu.text.Transliterator) tr).transliterate(input);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static char gb2312Initial(final char ch) {
        try {
            if (gb2312Charset == null) {
                gb2312Charset = Charset.forName("GB18030");
            }
            final byte[] bytes = String.valueOf(ch).getBytes(gb2312Charset);
            if (bytes.length == 2) {
                final int b1 = bytes[0] & 0xFF;
                final int b2 = bytes[1] & 0xFF;
                if (b1 >= 0xB0 && b1 <= 0xD7 && b2 >= 0xA1 && b2 <= 0xFE) {
                    final int secPosValue = (b1 - 0xA0) * 100 + (b2 - 0xA0);
                    for (int i = 0; i < GB2312_INITIALS.length; i++) {
                        if (secPosValue >= GB2312_POS_BOUNDARIES[i] && secPosValue < GB2312_POS_BOUNDARIES[i + 1]) {
                            return GB2312_INITIALS[i];
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return ch;
    }

    @NonNull
    private static String normalizeLatin(@NonNull final String input) {
        try {
            final String nfd = Normalizer.normalize(input, Normalizer.Form.NFD);
            return COMBINING_MARKS.matcher(nfd).replaceAll("").toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {
            return input.toLowerCase(Locale.ROOT);
        }
    }

    @NonNull
    public static String getSortKey(@Nullable final String input) {
        if (input == null) {
            return "";
        }
        final String trimmed = input.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        final String cached = SORT_KEY_CACHE.get(trimmed);
        if (cached != null) {
            return cached;
        }

        final String phonetic;
        if (containsHan(trimmed)) {
            final String icu = transliterateWithIcu(trimmed);
            if (icu != null && !icu.isEmpty()) {
                phonetic = normalizeLatin(icu);
            } else {
                final StringBuilder sb = new StringBuilder(trimmed.length());
                for (int i = 0; i < trimmed.length(); i++) {
                    final char c = trimmed.charAt(i);
                    sb.append(isHanChar(c) ? gb2312Initial(c) : c);
                }
                phonetic = normalizeLatin(sb.toString());
            }
        } else {
            phonetic = normalizeLatin(trimmed);
        }

        final String key = phonetic + '\u0001' + trimmed;
        SORT_KEY_CACHE.put(trimmed, key);
        return key;
    }

    @NonNull
    public static String getSectionLetter(@Nullable final String input) {
        if (input == null) {
            return "";
        }
        final String trimmed = input.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        final String cached = SECTION_CACHE.get(trimmed);
        if (cached != null) {
            return cached;
        }

        final String sortKey = getSortKey(trimmed);
        String letter = "#";
        for (int i = 0; i < sortKey.length(); i++) {
            final char c = sortKey.charAt(i);
            if (c == '\u0001') {
                break;
            }
            if (Character.isWhitespace(c)) {
                continue;
            }
            if (c >= 'a' && c <= 'z') {
                letter = String.valueOf((char) (c - 'a' + 'A'));
            } else if (c >= 'A' && c <= 'Z') {
                letter = String.valueOf(c);
            }
            break;
        }
        SECTION_CACHE.put(trimmed, letter);
        return letter;
    }

    public static int compare(@Nullable final String s1, @Nullable final String s2) {
        if (s1 == null) {
            return s2 == null ? 0 : -1;
        } else if (s2 == null) {
            return 1;
        }
        if (s1.equals(s2)) {
            return 0;
        }
        final String k1 = getSortKey(s1);
        final String k2 = getSortKey(s2);
        final int cmp = k1.compareTo(k2);
        if (cmp != 0) {
            return cmp;
        }
        return CHINA_COLLATOR.compare(s1, s2);
    }
}
