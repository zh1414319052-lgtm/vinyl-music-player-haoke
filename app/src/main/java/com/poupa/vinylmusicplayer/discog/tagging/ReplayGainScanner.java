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

package com.poupa.vinylmusicplayer.discog.tagging;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.poupa.vinylmusicplayer.model.Song;
import com.poupa.vinylmusicplayer.provider.VinylExtrasStore;
import com.poupa.vinylmusicplayer.util.AutoCloseAudioFile;
import com.poupa.vinylmusicplayer.util.SAFUtil;

import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.flac.FlacTag;
import org.jaudiotagger.tag.vorbiscomment.VorbisCommentTag;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pure-Android offline loudness scanner using MediaExtractor + MediaCodec and ITU-R BS.1770-4
 * K-weighting biquad filters with absolute (-70 LKFS) and relative (-10 LU) gating.
 */
public final class ReplayGainScanner {
    private static final String TAG = ReplayGainScanner.class.getSimpleName();
    private static final float TARGET_LUFS = -18.0f;
    private static final float MAX_GAIN_DB = 24.0f;
    private static final long MAX_WALL_MS_PER_TRACK = 30_000L;
    private static final long MAX_AUDIO_DURATION_US = 20L * 60L * 1_000_000L;
    private static final long TIMEOUT_US = 10_000L;

    private ReplayGainScanner() {
    }

    public static final class ScanResult {
        public final float trackGainDb;
        public final float trackPeak;
        public final boolean tagWritten;
        public final boolean tagWriteAttempted;

        public ScanResult(final float trackGainDb, final float trackPeak, final boolean tagWritten, final boolean tagWriteAttempted) {
            this.trackGainDb = trackGainDb;
            this.trackPeak = trackPeak;
            this.tagWritten = tagWritten;
            this.tagWriteAttempted = tagWriteAttempted;
        }
    }

    public static final class BatchSummary {
        public int updated;
        public int skipped;
        public int failed;
        public int tagWriteFailed;
        public boolean canceled;
    }

    public interface ProgressCallback {
        void onProgress(int done, int total, @NonNull String title);
    }

    private static final class Biquad {
        final double b0, b1, b2, a1, a2;
        double x1, x2, y1, y2;

        Biquad(double b0, double b1, double b2, double a1, double a2) {
            this.b0 = b0;
            this.b1 = b1;
            this.b2 = b2;
            this.a1 = a1;
            this.a2 = a2;
        }

        double process(double x) {
            final double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x;
            y2 = y1;
            y1 = y;
            return y;
        }

        static Biquad highShelf(double sampleRate) {
            final double f0 = 1681.974450955533;
            final double gDb = 3.999843853973347;
            final double q = 0.7071752369554196;
            final double k = Math.tan(Math.PI * f0 / sampleRate);
            final double vh = Math.pow(10.0, gDb / 20.0);
            final double vb = Math.pow(vh, 0.4996667741545416);
            final double a0 = 1.0 + k / q + k * k;
            return new Biquad(
                    (vh + vb * k / q + k * k) / a0,
                    2.0 * (k * k - vh) / a0,
                    (vh - vb * k / q + k * k) / a0,
                    2.0 * (k * k - 1.0) / a0,
                    (1.0 - k / q + k * k) / a0);
        }

        static Biquad highPass(double sampleRate) {
            final double f0 = 38.13547087602444;
            final double q = 0.5003270373238773;
            final double k = Math.tan(Math.PI * f0 / sampleRate);
            final double a0 = 1.0 + k / q + k * k;
            return new Biquad(
                    1.0 / a0,
                    -2.0 / a0,
                    1.0 / a0,
                    2.0 * (k * k - 1.0) / a0,
                    (1.0 - k / q + k * k) / a0);
        }
    }

    @Nullable
    public static ScanResult scanSingleTrack(
            @NonNull final Context context,
            @NonNull final Song song,
            final boolean writeTag,
            @NonNull final AtomicBoolean cancelFlag) {
        MediaExtractor extractor = null;
        MediaCodec codec = null;
        final long startWall = System.currentTimeMillis();
        try {
            extractor = new MediaExtractor();
            extractor.setDataSource(song.data);

            int trackIndex = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                final MediaFormat f = extractor.getTrackFormat(i);
                final String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    trackIndex = i;
                    format = f;
                    break;
                }
            }
            if (trackIndex < 0 || format == null) {
                return null;
            }
            final String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime == null) {
                return null;
            }

            extractor.selectTrack(trackIndex);
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            int sampleRate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                    ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                    ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
            if (sampleRate <= 0) sampleRate = 44100;
            if (channels <= 0) channels = 1;

            Biquad[] shelf = createShelfFilters(channels, sampleRate);
            Biquad[] hp = createHighPassFilters(channels, sampleRate);

            int stepFrames = Math.max(1, sampleRate / 10); // 100ms hop
            final double[] subBlockMeanSq = new double[4];
            int subIdx = 0;
            int subCount = 0;
            double accumStepEnergy = 0.0;
            int framesInStep = 0;
            final List<Double> blockEnergies = new ArrayList<>();
            double maxPeak = 0.0;

            final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean sawInputEos = false;
            boolean sawOutputEos = false;
            long lastPtsUs = 0L;

            while (!sawOutputEos && !cancelFlag.get()) {
                if (System.currentTimeMillis() - startWall > MAX_WALL_MS_PER_TRACK || lastPtsUs > MAX_AUDIO_DURATION_US) {
                    break;
                }
                if (!sawInputEos) {
                    final int inIndex = codec.dequeueInputBuffer(TIMEOUT_US);
                    if (inIndex >= 0) {
                        final ByteBuffer inBuf = codec.getInputBuffer(inIndex);
                        if (inBuf != null) {
                            final int sampleSize = extractor.readSampleData(inBuf, 0);
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                sawInputEos = true;
                            } else {
                                lastPtsUs = extractor.getSampleTime();
                                codec.queueInputBuffer(inIndex, 0, sampleSize, lastPtsUs, 0);
                                extractor.advance();
                            }
                        }
                    }
                }

                final int outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US);
                if (outIndex >= 0) {
                    final ByteBuffer outBuf = codec.getOutputBuffer(outIndex);
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset);
                        outBuf.limit(info.offset + info.size);
                        final int sampleCount = info.size / 2;
                        outBuf.order(ByteOrder.LITTLE_ENDIAN);
                        int frame = 0;
                        while (frame + channels <= sampleCount) {
                            double frameEnergy = 0.0;
                            for (int ch = 0; ch < channels; ch++) {
                                final short raw = outBuf.getShort();
                                final double s = raw / 32768.0;
                                final double absS = Math.abs(s);
                                if (absS > maxPeak) {
                                    maxPeak = absS;
                                }
                                final double y = hp[ch].process(shelf[ch].process(s));
                                frameEnergy += y * y;
                            }
                            accumStepEnergy += frameEnergy;
                            framesInStep++;
                            if (framesInStep >= stepFrames) {
                                subBlockMeanSq[subIdx % 4] = accumStepEnergy / framesInStep;
                                subIdx++;
                                subCount++;
                                if (subCount >= 4) {
                                    final double block = (subBlockMeanSq[0] + subBlockMeanSq[1]
                                            + subBlockMeanSq[2] + subBlockMeanSq[3]) * 0.25;
                                    blockEnergies.add(block);
                                }
                                accumStepEnergy = 0.0;
                                framesInStep = 0;
                            }
                            frame += channels;
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        sawOutputEos = true;
                    }
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    final MediaFormat outFormat = codec.getOutputFormat();
                    if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = Math.max(8000, outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE));
                    }
                    if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = Math.max(1, outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
                    }
                    shelf = createShelfFilters(channels, sampleRate);
                    hp = createHighPassFilters(channels, sampleRate);
                    stepFrames = Math.max(1, sampleRate / 10);
                }
            }

            if (cancelFlag.get()) {
                return null;
            }
            if (blockEnergies.isEmpty() && framesInStep > 0) {
                blockEnergies.add(accumStepEnergy / framesInStep);
            }
            if (blockEnergies.isEmpty()) {
                return null;
            }

            final float lufs = computeIntegratedLufs(blockEnergies);
            final float gainDb = Float.isFinite(lufs)
                    ? Math.max(-MAX_GAIN_DB, Math.min(MAX_GAIN_DB, TARGET_LUFS - lufs))
                    : 0.0f;
            final float peak = (float) Math.max(0.0001, Math.min(1.0, maxPeak));

            final VinylExtrasStore.ReplayGainEntry entry = new VinylExtrasStore.ReplayGainEntry(
                    song.data, gainDb, peak, 0.0f, 1.0f, song.dateModified);
            VinylExtrasStore.getInstance(context).putReplayGain(entry);

            boolean tagWritten = false;
            if (writeTag) {
                tagWritten = tryWriteReplayGainTags(context, song, gainDb, peak);
            }
            return new ScanResult(gainDb, peak, tagWritten, writeTag);
        } catch (Throwable t) {
            Log.w(TAG, "ReplayGain scan failed for " + song.data, t);
            return null;
        } finally {
            if (codec != null) {
                try {
                    codec.stop();
                } catch (Throwable ignored) {
                }
                try {
                    codec.release();
                } catch (Throwable ignored) {
                }
            }
            if (extractor != null) {
                try {
                    extractor.release();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @NonNull
    public static BatchSummary scanBatch(
            @NonNull final Context context,
            @NonNull final List<Song> songs,
            final boolean onlyUntagged,
            final boolean writeTags,
            @NonNull final AtomicBoolean cancelFlag,
            @Nullable final ProgressCallback callback) {
        final BatchSummary summary = new BatchSummary();
        final VinylExtrasStore store = VinylExtrasStore.getInstance(context);
        final int total = songs.size();
        final Map<Long, List<VinylExtrasStore.ReplayGainEntry>> byAlbum = new HashMap<>();

        for (int i = 0; i < total; i++) {
            if (cancelFlag.get()) {
                summary.canceled = true;
                break;
            }
            final Song song = songs.get(i);
            if (callback != null) {
                callback.onProgress(i + 1, total, song.getTitle());
            }
            if (onlyUntagged && (song.replayGainTrack != 0.0f || song.replayGainAlbum != 0.0f
                    || store.getReplayGain(song.data, song.dateModified) != null)) {
                summary.skipped++;
                continue;
            }
            final ScanResult result = scanSingleTrack(context, song, writeTags, cancelFlag);
            if (cancelFlag.get()) {
                summary.canceled = true;
                break;
            }
            if (result == null) {
                summary.failed++;
            } else {
                summary.updated++;
                if (result.tagWriteAttempted && !result.tagWritten) {
                    summary.tagWriteFailed++;
                }
                final VinylExtrasStore.ReplayGainEntry e = store.getReplayGain(song.data, song.dateModified);
                if (e != null && song.albumId > 0) {
                    byAlbum.computeIfAbsent(song.albumId, k -> new ArrayList<>()).add(e);
                }
            }
        }

        // Compute approximate album gain from scanned tracks in each album
        for (final List<VinylExtrasStore.ReplayGainEntry> entries : byAlbum.values()) {
            if (entries.size() < 2) continue;
            double linSum = 0.0;
            float maxAlbumPeak = 0.0f;
            for (final VinylExtrasStore.ReplayGainEntry e : entries) {
                linSum += Math.pow(10.0, (-e.trackGain) / 10.0);
                if (e.trackPeak > maxAlbumPeak) maxAlbumPeak = e.trackPeak;
            }
            final float albumGain = (float) Math.max(-MAX_GAIN_DB,
                    Math.min(MAX_GAIN_DB, -10.0 * Math.log10(linSum / entries.size())));
            for (final VinylExtrasStore.ReplayGainEntry e : entries) {
                store.putReplayGain(new VinylExtrasStore.ReplayGainEntry(
                        e.path, e.trackGain, e.trackPeak, albumGain, maxAlbumPeak, e.lastModified));
            }
        }

        return summary;
    }

    private static Biquad[] createShelfFilters(final int channels, final int sampleRate) {
        final Biquad[] arr = new Biquad[channels];
        for (int i = 0; i < channels; i++) {
            arr[i] = Biquad.highShelf(sampleRate);
        }
        return arr;
    }

    private static Biquad[] createHighPassFilters(final int channels, final int sampleRate) {
        final Biquad[] arr = new Biquad[channels];
        for (int i = 0; i < channels; i++) {
            arr[i] = Biquad.highPass(sampleRate);
        }
        return arr;
    }

    private static float computeIntegratedLufs(@NonNull final List<Double> blockEnergies) {
        final double absThreshold = Math.pow(10.0, (-70.0 + 0.691) / 10.0);
        double sumAbs = 0.0;
        int countAbs = 0;
        for (final double e : blockEnergies) {
            if (e > absThreshold) {
                sumAbs += e;
                countAbs++;
            }
        }
        if (countAbs == 0) {
            return Float.NaN;
        }
        final double meanAbsLufs = -0.691 + 10.0 * Math.log10(sumAbs / countAbs);
        final double relThreshold = Math.pow(10.0, (meanAbsLufs - 10.0 + 0.691) / 10.0);
        double sumRel = 0.0;
        int countRel = 0;
        for (final double e : blockEnergies) {
            if (e > relThreshold) {
                sumRel += e;
                countRel++;
            }
        }
        if (countRel == 0) {
            return (float) meanAbsLufs;
        }
        return (float) (-0.691 + 10.0 * Math.log10(sumRel / countRel));
    }

    private static boolean tryWriteReplayGainTags(
            @NonNull final Context context,
            @NonNull final Song song,
            final float gainDb,
            final float peak) {
        try (AutoCloseAudioFile audio = SAFUtil.loadReadWriteableAudioFile(context, song)) {
            if (audio == null) {
                return false;
            }
            final Tag tag = audio.get().getTagOrCreateAndSetDefault();
            final String gainStr = String.format(Locale.US, "%.2f dB", gainDb);
            final String peakStr = String.format(Locale.US, "%.6f", peak);
            if (tag instanceof FlacTag) {
                final FlacTag flacTag = (FlacTag) tag;
                flacTag.getVorbisCommentTag().setField(flacTag.getVorbisCommentTag().createField("REPLAYGAIN_TRACK_GAIN", gainStr));
                flacTag.getVorbisCommentTag().setField(flacTag.getVorbisCommentTag().createField("REPLAYGAIN_TRACK_PEAK", peakStr));
            } else if (tag instanceof VorbisCommentTag) {
                final VorbisCommentTag vorbisTag = (VorbisCommentTag) tag;
                vorbisTag.setField(vorbisTag.createField("REPLAYGAIN_TRACK_GAIN", gainStr));
                vorbisTag.setField(vorbisTag.createField("REPLAYGAIN_TRACK_PEAK", peakStr));
            } else {
                return false;
            }
            SAFUtil.write(context, audio, song);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Failed to write ReplayGain tag for " + song.data, t);
            return false;
        }
    }
}
