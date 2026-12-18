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

package com.poupa.vinylmusicplayer.provider;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.text.TextUtils;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.poupa.vinylmusicplayer.util.FileUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Sidecar SQLite store for Haoke optimization features so upstream DB.java schema stays untouched.
 */
public final class VinylExtrasStore extends SQLiteOpenHelper {
    public static final String DATABASE_NAME = "vinyl_extras.db";
    private static final int VERSION = 1;

    private static final String TABLE_WHITELIST = "whitelist_folders";
    private static final String COL_PATH = "path";

    private static final String TABLE_REPLAYGAIN = "replaygain_cache";
    private static final String COL_TRACK_GAIN = "track_gain";
    private static final String COL_TRACK_PEAK = "track_peak";
    private static final String COL_ALBUM_GAIN = "album_gain";
    private static final String COL_ALBUM_PEAK = "album_peak";
    private static final String COL_LAST_MODIFIED = "last_modified";

    private static final String TABLE_BOOKMARKS = "track_bookmarks";
    private static final String COL_POSITION_MS = "position_ms";
    private static final String COL_DURATION_MS = "duration_ms";
    private static final String COL_UPDATED_AT = "updated_at";

    private static final String TABLE_LYRICS_META = "lyrics_meta";
    private static final String COL_OFFSET_MS = "offset_ms";
    private static final String COL_CUSTOM_LRC_FILE = "custom_lrc_file";

    private static VinylExtrasStore sInstance;

    private final LruCache<String, ReplayGainEntry> replayGainMemCache = new LruCache<>(1024);

    public static final class ReplayGainEntry {
        public final String path;
        public final float trackGain;
        public final float trackPeak;
        public final float albumGain;
        public final float albumPeak;
        public final long lastModified;

        public ReplayGainEntry(
                @NonNull final String path,
                final float trackGain,
                final float trackPeak,
                final float albumGain,
                final float albumPeak,
                final long lastModified) {
            this.path = path;
            this.trackGain = trackGain;
            this.trackPeak = trackPeak;
            this.albumGain = albumGain;
            this.albumPeak = albumPeak;
            this.lastModified = lastModified;
        }
    }

    public static final class BookmarkEntry {
        public final String path;
        public final long positionMs;
        public final long durationMs;
        public final long updatedAt;

        public BookmarkEntry(@NonNull final String path, final long positionMs, final long durationMs, final long updatedAt) {
            this.path = path;
            this.positionMs = positionMs;
            this.durationMs = durationMs;
            this.updatedAt = updatedAt;
        }
    }

    public static final class LyricsMeta {
        public final String path;
        public final int offsetMs;
        @Nullable
        public final String customLrcFile;

        public LyricsMeta(@NonNull final String path, final int offsetMs, @Nullable final String customLrcFile) {
            this.path = path;
            this.offsetMs = offsetMs;
            this.customLrcFile = customLrcFile;
        }
    }

    private VinylExtrasStore(@NonNull final Context context) {
        super(context, DATABASE_NAME, null, VERSION);
    }

    @NonNull
    public static synchronized VinylExtrasStore getInstance(@NonNull final Context context) {
        if (sInstance == null) {
            sInstance = new VinylExtrasStore(context.getApplicationContext());
        }
        return sInstance;
    }

    @Override
    public void onCreate(@NonNull final SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_WHITELIST + " ("
                + COL_PATH + " TEXT PRIMARY KEY);");
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_REPLAYGAIN + " ("
                + COL_PATH + " TEXT PRIMARY KEY, "
                + COL_TRACK_GAIN + " REAL NOT NULL, "
                + COL_TRACK_PEAK + " REAL NOT NULL, "
                + COL_ALBUM_GAIN + " REAL NOT NULL, "
                + COL_ALBUM_PEAK + " REAL NOT NULL, "
                + COL_LAST_MODIFIED + " INTEGER NOT NULL);");
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_BOOKMARKS + " ("
                + COL_PATH + " TEXT PRIMARY KEY, "
                + COL_POSITION_MS + " INTEGER NOT NULL, "
                + COL_DURATION_MS + " INTEGER NOT NULL, "
                + COL_UPDATED_AT + " INTEGER NOT NULL);");
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_LYRICS_META + " ("
                + COL_PATH + " TEXT PRIMARY KEY, "
                + COL_OFFSET_MS + " INTEGER NOT NULL DEFAULT 0, "
                + COL_CUSTOM_LRC_FILE + " TEXT);");
    }

    @Override
    public void onUpgrade(@NonNull final SQLiteDatabase db, final int oldVersion, final int newVersion) {
        onCreate(db);
    }

    @NonNull
    private static String normalizePath(@NonNull final String rawPath) {
        final File file = new File(rawPath);
        if (file.exists()) {
            return FileUtil.safeGetCanonicalPath(file);
        }
        return rawPath;
    }

    // ---- Whitelist folders ----

    @NonNull
    public synchronized ArrayList<String> getWhitelistPaths() {
        final ArrayList<String> result = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_WHITELIST, new String[]{COL_PATH}, null, null, null, null, COL_PATH + " ASC")) {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    result.add(cursor.getString(0));
                } while (cursor.moveToNext());
            }
        }
        return result;
    }

    public synchronized void addWhitelistPath(@NonNull final String rawPath) {
        if (TextUtils.isEmpty(rawPath)) return;
        final String path = normalizePath(rawPath);
        final ContentValues values = new ContentValues(1);
        values.put(COL_PATH, path);
        getWritableDatabase().insertWithOnConflict(TABLE_WHITELIST, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void removeWhitelistPath(@NonNull final String rawPath) {
        if (TextUtils.isEmpty(rawPath)) return;
        final String path = normalizePath(rawPath);
        final SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_WHITELIST, COL_PATH + "=?", new String[]{path});
        if (!path.equals(rawPath)) {
            db.delete(TABLE_WHITELIST, COL_PATH + "=?", new String[]{rawPath});
        }
    }

    public synchronized void clearWhitelist() {
        getWritableDatabase().delete(TABLE_WHITELIST, null, null);
    }

    public synchronized void replaceWhitelist(@NonNull final Collection<String> paths) {
        final SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_WHITELIST, null, null);
            for (final String raw : paths) {
                if (!TextUtils.isEmpty(raw)) {
                    final ContentValues values = new ContentValues(1);
                    values.put(COL_PATH, normalizePath(raw));
                    db.insertWithOnConflict(TABLE_WHITELIST, null, values, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ---- ReplayGain cache ----

    @Nullable
    public synchronized ReplayGainEntry getReplayGain(@Nullable final String rawPath, final long lastModified) {
        if (TextUtils.isEmpty(rawPath)) return null;
        final String path = normalizePath(rawPath);
        final ReplayGainEntry cached = replayGainMemCache.get(path);
        if (cached != null) {
            return (cached.lastModified == lastModified) ? cached : null;
        }
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_REPLAYGAIN,
                new String[]{COL_TRACK_GAIN, COL_TRACK_PEAK, COL_ALBUM_GAIN, COL_ALBUM_PEAK, COL_LAST_MODIFIED},
                COL_PATH + "=?",
                new String[]{path},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                final ReplayGainEntry entry = new ReplayGainEntry(
                        path,
                        cursor.getFloat(0),
                        cursor.getFloat(1),
                        cursor.getFloat(2),
                        cursor.getFloat(3),
                        cursor.getLong(4));
                replayGainMemCache.put(path, entry);
                return (entry.lastModified == lastModified) ? entry : null;
            }
        }
        return null;
    }

    public synchronized void putReplayGain(@NonNull final ReplayGainEntry entry) {
        final String path = normalizePath(entry.path);
        final ReplayGainEntry normalized = new ReplayGainEntry(
                path, entry.trackGain, entry.trackPeak, entry.albumGain, entry.albumPeak, entry.lastModified);
        final ContentValues values = new ContentValues(6);
        values.put(COL_PATH, path);
        values.put(COL_TRACK_GAIN, normalized.trackGain);
        values.put(COL_TRACK_PEAK, normalized.trackPeak);
        values.put(COL_ALBUM_GAIN, normalized.albumGain);
        values.put(COL_ALBUM_PEAK, normalized.albumPeak);
        values.put(COL_LAST_MODIFIED, normalized.lastModified);
        getWritableDatabase().insertWithOnConflict(TABLE_REPLAYGAIN, null, values, SQLiteDatabase.CONFLICT_REPLACE);
        replayGainMemCache.put(path, normalized);
    }

    @NonNull
    public synchronized List<ReplayGainEntry> getAllReplayGain() {
        final List<ReplayGainEntry> list = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_REPLAYGAIN,
                new String[]{COL_PATH, COL_TRACK_GAIN, COL_TRACK_PEAK, COL_ALBUM_GAIN, COL_ALBUM_PEAK, COL_LAST_MODIFIED},
                null, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(new ReplayGainEntry(
                            cursor.getString(0),
                            cursor.getFloat(1),
                            cursor.getFloat(2),
                            cursor.getFloat(3),
                            cursor.getFloat(4),
                            cursor.getLong(5)));
                } while (cursor.moveToNext());
            }
        }
        return list;
    }

    public synchronized void clearReplayGain() {
        getWritableDatabase().delete(TABLE_REPLAYGAIN, null, null);
        replayGainMemCache.evictAll();
    }

    // ---- Bookmarks ----

    @Nullable
    public synchronized BookmarkEntry getBookmark(@Nullable final String rawPath) {
        if (TextUtils.isEmpty(rawPath)) return null;
        final String path = normalizePath(rawPath);
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_BOOKMARKS,
                new String[]{COL_POSITION_MS, COL_DURATION_MS, COL_UPDATED_AT},
                COL_PATH + "=?",
                new String[]{path},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return new BookmarkEntry(path, cursor.getLong(0), cursor.getLong(1), cursor.getLong(2));
            }
        }
        return null;
    }

    public synchronized void saveBookmark(@Nullable final String rawPath, final long posMs, final long durMs) {
        if (TextUtils.isEmpty(rawPath)) return;
        final String path = normalizePath(rawPath);
        final ContentValues values = new ContentValues(4);
        values.put(COL_PATH, path);
        values.put(COL_POSITION_MS, Math.max(0L, posMs));
        values.put(COL_DURATION_MS, Math.max(0L, durMs));
        values.put(COL_UPDATED_AT, System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict(TABLE_BOOKMARKS, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void removeBookmark(@Nullable final String rawPath) {
        if (TextUtils.isEmpty(rawPath)) return;
        final String path = normalizePath(rawPath);
        final SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_BOOKMARKS, COL_PATH + "=?", new String[]{path});
        if (!path.equals(rawPath)) {
            db.delete(TABLE_BOOKMARKS, COL_PATH + "=?", new String[]{rawPath});
        }
    }

    @NonNull
    public synchronized List<BookmarkEntry> getAllBookmarks() {
        final List<BookmarkEntry> list = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_BOOKMARKS,
                new String[]{COL_PATH, COL_POSITION_MS, COL_DURATION_MS, COL_UPDATED_AT},
                null, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(new BookmarkEntry(
                            cursor.getString(0), cursor.getLong(1), cursor.getLong(2), cursor.getLong(3)));
                } while (cursor.moveToNext());
            }
        }
        return list;
    }

    // ---- Lyrics meta ----

    @Nullable
    public synchronized LyricsMeta getLyricsMeta(@Nullable final String rawPath) {
        if (TextUtils.isEmpty(rawPath)) return null;
        final String path = normalizePath(rawPath);
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_LYRICS_META,
                new String[]{COL_OFFSET_MS, COL_CUSTOM_LRC_FILE},
                COL_PATH + "=?",
                new String[]{path},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return new LyricsMeta(path, cursor.getInt(0), cursor.getString(1));
            }
        }
        return null;
    }

    public synchronized void setLyricsOffset(@Nullable final String rawPath, final int offsetMs) {
        if (TextUtils.isEmpty(rawPath)) return;
        final String path = normalizePath(rawPath);
        final LyricsMeta existing = getLyricsMeta(path);
        final ContentValues values = new ContentValues(3);
        values.put(COL_PATH, path);
        values.put(COL_OFFSET_MS, offsetMs);
        values.put(COL_CUSTOM_LRC_FILE, existing != null ? existing.customLrcFile : null);
        getWritableDatabase().insertWithOnConflict(TABLE_LYRICS_META, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void setCustomLyricsFile(@Nullable final String rawPath, @Nullable final String fileName) {
        if (TextUtils.isEmpty(rawPath)) return;
        final String path = normalizePath(rawPath);
        final LyricsMeta existing = getLyricsMeta(path);
        final ContentValues values = new ContentValues(3);
        values.put(COL_PATH, path);
        values.put(COL_OFFSET_MS, existing != null ? existing.offsetMs : 0);
        values.put(COL_CUSTOM_LRC_FILE, fileName);
        getWritableDatabase().insertWithOnConflict(TABLE_LYRICS_META, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    @NonNull
    public synchronized List<LyricsMeta> getAllLyricsMeta() {
        final List<LyricsMeta> list = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_LYRICS_META,
                new String[]{COL_PATH, COL_OFFSET_MS, COL_CUSTOM_LRC_FILE},
                null, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(new LyricsMeta(cursor.getString(0), cursor.getInt(1), cursor.getString(2)));
                } while (cursor.moveToNext());
            }
        }
        return list;
    }

    // ---- Backup export / import ----

    @NonNull
    public synchronized JsonObject exportToJson() {
        final JsonObject root = new JsonObject();

        final JsonArray whitelist = new JsonArray();
        for (final String p : getWhitelistPaths()) {
            whitelist.add(p);
        }
        root.add("whitelist", whitelist);

        final JsonArray rgArray = new JsonArray();
        for (final ReplayGainEntry e : getAllReplayGain()) {
            final JsonObject obj = new JsonObject();
            obj.addProperty("path", e.path);
            obj.addProperty("trackGain", e.trackGain);
            obj.addProperty("trackPeak", e.trackPeak);
            obj.addProperty("albumGain", e.albumGain);
            obj.addProperty("albumPeak", e.albumPeak);
            obj.addProperty("lastModified", e.lastModified);
            rgArray.add(obj);
        }
        root.add("replayGain", rgArray);

        final JsonArray bmArray = new JsonArray();
        for (final BookmarkEntry e : getAllBookmarks()) {
            final JsonObject obj = new JsonObject();
            obj.addProperty("path", e.path);
            obj.addProperty("positionMs", e.positionMs);
            obj.addProperty("durationMs", e.durationMs);
            obj.addProperty("updatedAt", e.updatedAt);
            bmArray.add(obj);
        }
        root.add("bookmarks", bmArray);

        final JsonArray lrcArray = new JsonArray();
        for (final LyricsMeta e : getAllLyricsMeta()) {
            final JsonObject obj = new JsonObject();
            obj.addProperty("path", e.path);
            obj.addProperty("offsetMs", e.offsetMs);
            if (e.customLrcFile != null) {
                obj.addProperty("customLrcFile", e.customLrcFile);
            }
            lrcArray.add(obj);
        }
        root.add("lyricsMeta", lrcArray);

        return root;
    }

    public synchronized void importFromJson(@NonNull final JsonObject root) {
        final SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (root.has("whitelist") && root.get("whitelist").isJsonArray()) {
                db.delete(TABLE_WHITELIST, null, null);
                for (final JsonElement el : root.getAsJsonArray("whitelist")) {
                    if (el.isJsonPrimitive()) {
                        final String p = el.getAsString();
                        if (!TextUtils.isEmpty(p)) {
                            final ContentValues values = new ContentValues(1);
                            values.put(COL_PATH, normalizePath(p));
                            db.insertWithOnConflict(TABLE_WHITELIST, null, values, SQLiteDatabase.CONFLICT_REPLACE);
                        }
                    }
                }
            }
            if (root.has("replayGain") && root.get("replayGain").isJsonArray()) {
                db.delete(TABLE_REPLAYGAIN, null, null);
                replayGainMemCache.evictAll();
                for (final JsonElement el : root.getAsJsonArray("replayGain")) {
                    if (!el.isJsonObject()) continue;
                    final JsonObject o = el.getAsJsonObject();
                    if (!o.has("path")) continue;
                    final ContentValues values = new ContentValues(6);
                    values.put(COL_PATH, normalizePath(o.get("path").getAsString()));
                    values.put(COL_TRACK_GAIN, o.has("trackGain") ? o.get("trackGain").getAsFloat() : 0f);
                    values.put(COL_TRACK_PEAK, o.has("trackPeak") ? o.get("trackPeak").getAsFloat() : 1f);
                    values.put(COL_ALBUM_GAIN, o.has("albumGain") ? o.get("albumGain").getAsFloat() : 0f);
                    values.put(COL_ALBUM_PEAK, o.has("albumPeak") ? o.get("albumPeak").getAsFloat() : 1f);
                    values.put(COL_LAST_MODIFIED, o.has("lastModified") ? o.get("lastModified").getAsLong() : 0L);
                    db.insertWithOnConflict(TABLE_REPLAYGAIN, null, values, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }
            if (root.has("bookmarks") && root.get("bookmarks").isJsonArray()) {
                db.delete(TABLE_BOOKMARKS, null, null);
                for (final JsonElement el : root.getAsJsonArray("bookmarks")) {
                    if (!el.isJsonObject()) continue;
                    final JsonObject o = el.getAsJsonObject();
                    if (!o.has("path")) continue;
                    final ContentValues values = new ContentValues(4);
                    values.put(COL_PATH, normalizePath(o.get("path").getAsString()));
                    values.put(COL_POSITION_MS, o.has("positionMs") ? o.get("positionMs").getAsLong() : 0L);
                    values.put(COL_DURATION_MS, o.has("durationMs") ? o.get("durationMs").getAsLong() : 0L);
                    values.put(COL_UPDATED_AT, o.has("updatedAt") ? o.get("updatedAt").getAsLong() : System.currentTimeMillis());
                    db.insertWithOnConflict(TABLE_BOOKMARKS, null, values, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }
            if (root.has("lyricsMeta") && root.get("lyricsMeta").isJsonArray()) {
                db.delete(TABLE_LYRICS_META, null, null);
                for (final JsonElement el : root.getAsJsonArray("lyricsMeta")) {
                    if (!el.isJsonObject()) continue;
                    final JsonObject o = el.getAsJsonObject();
                    if (!o.has("path")) continue;
                    final ContentValues values = new ContentValues(3);
                    values.put(COL_PATH, normalizePath(o.get("path").getAsString()));
                    values.put(COL_OFFSET_MS, o.has("offsetMs") ? o.get("offsetMs").getAsInt() : 0);
                    if (o.has("customLrcFile") && !o.get("customLrcFile").isJsonNull()) {
                        values.put(COL_CUSTOM_LRC_FILE, o.get("customLrcFile").getAsString());
                    }
                    db.insertWithOnConflict(TABLE_LYRICS_META, null, values, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
