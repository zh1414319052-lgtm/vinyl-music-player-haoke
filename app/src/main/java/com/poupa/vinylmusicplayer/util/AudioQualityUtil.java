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
import android.text.TextUtils;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.poupa.vinylmusicplayer.model.Song;

import org.jaudiotagger.audio.AudioHeader;

import java.util.Locale;

/**
 * Formats and caches a compact audio quality badge (e.g. "FLAC · 96 kHz · 24-bit" or "MP3 · 320 kbps").
 * Always call off the main thread.
 */
public final class AudioQualityUtil {
    private static final LruCache<String, String> CACHE = new LruCache<>(512);

    private AudioQualityUtil() {
    }

    @Nullable
    public static String getBadgeText(@NonNull final Context context, @NonNull final Song song) {
        if (song.equals(Song.EMPTY_SONG) || TextUtils.isEmpty(song.data)) {
            return null;
        }
        final String key = song.data + "|" + song.dateModified;
        final String cached = CACHE.get(key);
        if (cached != null) {
            return cached.isEmpty() ? null : cached;
        }

        final String ext = extractExtension(song.data);
        String badge = ext;
        try (AutoCloseAudioFile audio = SAFUtil.loadReadOnlyAudioFile(context, song)) {
            if (audio != null && audio.get().getAudioHeader() != null) {
                final AudioHeader header = audio.get().getAudioHeader();
                final StringBuilder sb = new StringBuilder();
                if (!ext.isEmpty()) {
                    sb.append(ext);
                } else if (!TextUtils.isEmpty(header.getEncodingType())) {
                    sb.append(header.getEncodingType().toUpperCase(Locale.ROOT));
                }

                final int sampleRate = header.getSampleRateAsNumber();
                final int bits = header.getBitsPerSample();
                final long bitRate = header.getBitRateAsNumber();
                final boolean lossless = header.isLossless()
                        || "FLAC".equals(ext) || "WAV".equals(ext) || "ALAC".equals(ext) || "APE".equals(ext);

                if (sampleRate > 0) {
                    if (sb.length() > 0) sb.append(" · ");
                    if (sampleRate % 1000 == 0) {
                        sb.append(sampleRate / 1000).append(" kHz");
                    } else {
                        sb.append(String.format(Locale.US, "%.1f kHz", sampleRate / 1000f));
                    }
                }
                if (lossless && bits > 0) {
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append(bits).append("-bit");
                } else if (bitRate > 0) {
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append(bitRate).append(" kbps");
                }
                if (sb.length() > 0) {
                    badge = sb.toString();
                }
            }
        } catch (Throwable ignored) {
            // Keep extension fallback on unsupported formats (e.g. Opus)
        }

        CACHE.put(key, badge);
        return badge.isEmpty() ? null : badge;
    }

    @NonNull
    private static String extractExtension(@NonNull final String path) {
        final int dot = path.lastIndexOf('.');
        final int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        if (dot > slash && dot < path.length() - 1) {
            return path.substring(dot + 1).toUpperCase(Locale.ROOT);
        }
        return "";
    }
}
