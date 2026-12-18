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
import android.content.SharedPreferences;
import android.database.Cursor;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.ToNumberPolicy;
import com.poupa.vinylmusicplayer.discog.Discography;
import com.poupa.vinylmusicplayer.helper.M3UWriter;
import com.poupa.vinylmusicplayer.model.Playlist;
import com.poupa.vinylmusicplayer.model.Song;
import com.poupa.vinylmusicplayer.provider.BlacklistStore;
import com.poupa.vinylmusicplayer.provider.HistoryStore;
import com.poupa.vinylmusicplayer.provider.SongPlayCountStore;
import com.poupa.vinylmusicplayer.provider.StaticPlaylist;
import com.poupa.vinylmusicplayer.provider.VinylExtrasStore;
import com.poupa.vinylmusicplayer.service.MusicService;
import com.poupa.vinylmusicplayer.util.FileUtil;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Exports and restores a complete migration ZIP containing preferences, blacklist, whitelist,
 * ReplayGain cache, long-audio bookmarks, lyrics metadata/files, playlists (M3U), history, and top tracks.
 */
public final class FullBackupManager {
    private static final String BACKUP_FORMAT = "vinyl-haoke-backup";
    private static final int BACKUP_VERSION = 1;
    private static final int MAX_ENTRY_BYTES = 16 * 1024 * 1024; // 16 MiB zip-bomb guard

    private FullBackupManager() {
    }

    public static final class ExportSummary {
        public int playlistCount;
    }

    public static final class ImportSummary {
        public int playlistCount;
        public int skippedSongs;
        public boolean validArchive;
    }

    @NonNull
    public static ExportSummary exportBackup(@NonNull final Context context, @NonNull final OutputStream rawOut) throws IOException {
        final ExportSummary summary = new ExportSummary();
        final Gson gson = new Gson();
        final Discography discog = Discography.getInstance();

        try (ZipOutputStream zos = new ZipOutputStream(rawOut)) {
            // 1. manifest.json
            final JsonObject manifest = new JsonObject();
            manifest.addProperty("format", BACKUP_FORMAT);
            manifest.addProperty("version", BACKUP_VERSION);
            manifest.addProperty("timestamp", System.currentTimeMillis());
            writeStringEntry(zos, "manifest.json", gson.toJson(manifest));

            // 2. settings.json
            final SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
            final Map<String, Object> exportable = PreferenceUtil.reducePreferencesToDeclared(
                    sp.getAll(), key -> key.isExportImportable);
            writeStringEntry(zos, "settings.json", gson.toJson(exportable));

            // 3. blacklist.json
            final JsonArray blacklist = new JsonArray();
            for (final String p : BlacklistStore.getInstance(context).getPaths()) {
                blacklist.add(p);
            }
            writeStringEntry(zos, "blacklist.json", gson.toJson(blacklist));

            // 4. extras.json (whitelist, replayGain cache, bookmarks, lyrics meta)
            final VinylExtrasStore extras = VinylExtrasStore.getInstance(context);
            final JsonObject extrasJson = extras.exportToJson();
            writeStringEntry(zos, "extras.json", gson.toJson(extrasJson));

            // 5. history.json (stored by file path for cross-device portability)
            final JsonArray historyArr = new JsonArray();
            for (final long id : HistoryStore.getInstance(context).getRecentIds(0)) {
                final Song song = discog.getSong(id);
                if (!song.equals(Song.EMPTY_SONG) && !TextUtils.isEmpty(song.data)) {
                    historyArr.add(song.data);
                }
            }
            writeStringEntry(zos, "history.json", gson.toJson(historyArr));

            // 6. play_counts.json (top tracks ordered by play count score, exported by path)
            final JsonArray playCountsArr = new JsonArray();
            try (Cursor cursor = SongPlayCountStore.getInstance(context).getTopPlayedResults(500)) {
                if (cursor != null && cursor.moveToFirst()) {
                    do {
                        final long id = cursor.getLong(0);
                        final Song song = discog.getSong(id);
                        if (!song.equals(Song.EMPTY_SONG) && !TextUtils.isEmpty(song.data)) {
                            playCountsArr.add(song.data);
                        }
                    } while (cursor.moveToNext());
                }
            } catch (Throwable ignored) {
            }
            writeStringEntry(zos, "play_counts.json", gson.toJson(playCountsArr));

            // 7. playlists/*.m3u + playlists_meta.json
            final JsonObject playlistsMeta = new JsonObject();
            int idx = 0;
            for (final StaticPlaylist spList : StaticPlaylist.getAllPlaylists()) {
                final Playlist playlist = spList.asPlaylist();
                if (playlist == null || TextUtils.isEmpty(playlist.name)) continue;
                final ByteArrayOutputStream m3uBuf = new ByteArrayOutputStream();
                M3UWriter.write(context, m3uBuf, playlist);
                final String entryKey = "playlists/pl_" + (++idx) + ".m3u";
                playlistsMeta.addProperty(entryKey, playlist.name);
                writeBytesEntry(zos, entryKey, m3uBuf.toByteArray());
                summary.playlistCount++;
            }
            writeStringEntry(zos, "playlists_meta.json", gson.toJson(playlistsMeta));

            // 8. Custom imported lyrics files under filesDir/lyrics/
            final File lyricsDir = new File(context.getFilesDir(), "lyrics");
            if (lyricsDir.isDirectory()) {
                final File[] files = lyricsDir.listFiles();
                if (files != null) {
                    for (final File f : files) {
                        if (!f.isFile() || f.length() > MAX_ENTRY_BYTES) continue;
                        try (FileInputStream fis = new FileInputStream(f)) {
                            writeBytesEntry(zos, "lyrics/" + f.getName(), FileUtil.readBytes(fis));
                        }
                    }
                }
            }
        }
        return summary;
    }

    @NonNull
    public static ImportSummary importBackup(@NonNull final Context context, @NonNull final InputStream rawIn) throws IOException {
        final ImportSummary summary = new ImportSummary();
        final Map<String, byte[]> entries = new HashMap<>();

        try (ZipInputStream zis = new ZipInputStream(rawIn)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }
                final String name = entry.getName();
                if (!isSafeZipEntryName(name)) {
                    throw new IOException("Unsafe zip entry path: " + name);
                }
                entries.put(name, readBounded(zis, MAX_ENTRY_BYTES));
                zis.closeEntry();
            }
        }

        // Validate manifest
        final byte[] manifestBytes = entries.get("manifest.json");
        if (manifestBytes == null) {
            summary.validArchive = false;
            return summary;
        }
        final JsonObject manifest = JsonParser.parseString(new String(manifestBytes, StandardCharsets.UTF_8)).getAsJsonObject();
        if (!manifest.has("format") || !BACKUP_FORMAT.equals(manifest.get("format").getAsString())) {
            summary.validArchive = false;
            return summary;
        }
        summary.validArchive = true;

        final Gson gson = new GsonBuilder().setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE).create();
        final Discography discog = Discography.getInstance();

        // 1. Settings
        final byte[] settingsBytes = entries.get("settings.json");
        if (settingsBytes != null) {
            final Map<?, ?> prefs = gson.fromJson(new String(settingsBytes, StandardCharsets.UTF_8), Map.class);
            if (prefs != null) {
                final SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(context).edit();
                for (final Map.Entry<?, ?> e : prefs.entrySet()) {
                    if (!(e.getKey() instanceof String)) continue;
                    final String key = (String) e.getKey();
                    if (Objects.equals(key, PreferenceUtil.FILE_FORMAT) || Objects.equals(key, PreferenceUtil.VERSION_CODE)) continue;
                    final Object v = e.getValue();
                    if (v instanceof String) {
                        editor.putString(key, (String) v);
                    } else if (v instanceof Long) {
                        try {
                            editor.putInt(key, Math.toIntExact((Long) v));
                        } catch (ArithmeticException ignored) {
                            editor.putLong(key, (Long) v);
                        }
                    } else if (v instanceof Boolean) {
                        editor.putBoolean(key, (Boolean) v);
                    } else if (v instanceof Float) {
                        editor.putFloat(key, (Float) v);
                    } else if (v instanceof Double) {
                        editor.putFloat(key, ((Double) v).floatValue());
                    }
                }
                editor.apply();
            }
        }

        // 2. Blacklist
        final byte[] blacklistBytes = entries.get("blacklist.json");
        if (blacklistBytes != null) {
            final JsonArray arr = JsonParser.parseString(new String(blacklistBytes, StandardCharsets.UTF_8)).getAsJsonArray();
            final BlacklistStore bl = BlacklistStore.getInstance(context);
            bl.clear();
            for (final JsonElement el : arr) {
                if (el.isJsonPrimitive()) {
                    bl.addPath(new File(el.getAsString()));
                }
            }
        }

        // 3. Imported lyrics files
        final File lyricsDir = new File(context.getFilesDir(), "lyrics");
        for (final Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (e.getKey().startsWith("lyrics/")) {
                final String fileName = e.getKey().substring("lyrics/".length());
                if (fileName.isEmpty() || fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")) {
                    continue;
                }
                if (!lyricsDir.exists() && !lyricsDir.mkdirs()) {
                    continue;
                }
                try (FileOutputStream fos = new FileOutputStream(new File(lyricsDir, fileName))) {
                    fos.write(e.getValue());
                }
            }
        }

        // 4. Extras store
        final byte[] extrasBytes = entries.get("extras.json");
        if (extrasBytes != null) {
            final JsonObject extrasObj = JsonParser.parseString(new String(extrasBytes, StandardCharsets.UTF_8)).getAsJsonObject();
            VinylExtrasStore.getInstance(context).importFromJson(extrasObj);
        }

        // 5. Playlists
        final Map<String, String> nameMap = new HashMap<>();
        final byte[] metaBytes = entries.get("playlists_meta.json");
        if (metaBytes != null) {
            final JsonObject metaObj = JsonParser.parseString(new String(metaBytes, StandardCharsets.UTF_8)).getAsJsonObject();
            for (final Map.Entry<String, JsonElement> me : metaObj.entrySet()) {
                if (me.getValue().isJsonPrimitive()) {
                    nameMap.put(me.getKey(), me.getValue().getAsString());
                }
            }
        }
        for (final Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (!e.getKey().startsWith("playlists/") || !e.getKey().endsWith(".m3u")) continue;
            final String mappedName = nameMap.get(e.getKey());
            final String fallbackName = e.getKey()
                    .substring("playlists/".length(), e.getKey().length() - ".m3u".length());
            final String playlistName = !TextUtils.isEmpty(mappedName) ? mappedName : fallbackName;
            final String content = FileUtil.readTextAutoCharset(e.getValue());
            final List<Song> matchedSongs = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(new StringReader(content))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    final Song song = discog.getSongByPath(line);
                    if (!song.equals(Song.EMPTY_SONG)) {
                        matchedSongs.add(song);
                    } else {
                        summary.skippedSongs++;
                    }
                }
            }
            if (!matchedSongs.isEmpty()) {
                final StaticPlaylist pl = StaticPlaylist.getOrCreatePlaylist(playlistName);
                pl.addSongs(matchedSongs);
                summary.playlistCount++;
            }
        }

        // 6. History
        final byte[] historyBytes = entries.get("history.json");
        if (historyBytes != null) {
            final JsonArray arr = JsonParser.parseString(new String(historyBytes, StandardCharsets.UTF_8)).getAsJsonArray();
            final List<Long> ids = new ArrayList<>();
            for (final JsonElement el : arr) {
                if (!el.isJsonPrimitive()) continue;
                final Song s = discog.getSongByPath(el.getAsString());
                if (!s.equals(Song.EMPTY_SONG)) {
                    ids.add(s.id);
                }
            }
            if (!ids.isEmpty()) {
                Collections.reverse(ids);
                HistoryStore.getInstance(context).addSongIds(new ArrayList<>(ids));
            }
        }

        context.sendBroadcast(new Intent(MusicService.MEDIA_STORE_CHANGED));
        return summary;
    }

    private static boolean isSafeZipEntryName(@Nullable final String name) {
        if (name == null || name.isEmpty()) return false;
        if (name.startsWith("/") || name.startsWith("\\") || name.contains("\\")) return false;
        if (name.contains(":")) return false;
        final String[] parts = name.split("/");
        for (final String part : parts) {
            if ("..".equals(part)) {
                return false;
            }
        }
        return true;
    }

    @NonNull
    private static byte[] readBounded(@NonNull final InputStream is, final int maxBytes) throws IOException {
        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        final byte[] buffer = new byte[8192];
        int total = 0;
        int n;
        while ((n = is.read(buffer)) != -1) {
            total += n;
            if (total > maxBytes) {
                throw new IOException("Backup entry exceeds safety limit");
            }
            baos.write(buffer, 0, n);
        }
        return baos.toByteArray();
    }

    private static void writeStringEntry(@NonNull final ZipOutputStream zos, @NonNull final String name, @NonNull final String content) throws IOException {
        writeBytesEntry(zos, name, content.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeBytesEntry(@NonNull final ZipOutputStream zos, @NonNull final String name, @NonNull final byte[] data) throws IOException {
        final ZipEntry entry = new ZipEntry(name);
        zos.putNextEntry(entry);
        zos.write(data);
        zos.closeEntry();
    }
}
