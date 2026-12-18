package com.poupa.vinylmusicplayer.service;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.DynamicsProcessing;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.poupa.vinylmusicplayer.App;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.service.playback.Playback;
import com.poupa.vinylmusicplayer.util.OopsHandler;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;
import com.poupa.vinylmusicplayer.util.SafeToast;

/**
 * @author Andrew Neal, Karim Abou Zeid (kabouzeid)
 */
public class MultiPlayer implements Playback, MediaPlayer.OnErrorListener, MediaPlayer.OnCompletionListener {
    public static final String TAG = MultiPlayer.class.getSimpleName();

    private MediaPlayer mCurrentMediaPlayer = new MediaPlayer();
    private MediaPlayer mNextMediaPlayer;
    @Nullable
    private MediaPlayer mFadingOutPlayer;

    @Nullable
    private DynamicsProcessing mDynamicsProcessing;
    private int mDynamicsProcessingSessionId = -1;

    private final Context context;
    @Nullable
    private Playback.PlaybackCallbacks callbacks;

    private boolean mIsInitialized = false;

    private float duckingFactor = 1.0f;
    private float sleepFadeFactor = 1.0f;
    private float crossfadeInFactor = 1.0f;
    private float crossfadeOutFactor = 0.0f;
    private float audioBalance = 0.0f;
    private float replaygain = Float.NaN;
    private float playbackSpeed = 1.0f;

    private final Handler crossfadeHandler = new Handler(Looper.getMainLooper());
    private boolean crossfading = false;
    private int crossfadeDurationMs = 0;
    private long crossfadeElapsedMs = 0L;
    private static final long CROSSFADE_STEP_MS = 50L;

    private final Runnable crossfadeTick = new Runnable() {
        @Override
        public void run() {
            if (!crossfading || mFadingOutPlayer == null) {
                finishCrossfade();
                return;
            }
            if (!isPlaying()) {
                return;
            }
            crossfadeElapsedMs += CROSSFADE_STEP_MS;
            final float progress = Math.min(1.0f, crossfadeDurationMs > 0
                    ? (float) crossfadeElapsedMs / crossfadeDurationMs : 1.0f);
            crossfadeInFactor = progress;
            crossfadeOutFactor = 1.0f - progress;
            updateVolume();
            if (progress >= 1.0f) {
                finishCrossfade();
            } else {
                crossfadeHandler.postDelayed(this, CROSSFADE_STEP_MS);
            }
        }
    };

    /**
     * Constructor of <code>MultiPlayer</code>
     */
    public MultiPlayer(final Context context) {
        this.context = context;
        mCurrentMediaPlayer.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK);
    }

    /**
     * @param path The path of the file, or the http/rtsp URL of the stream
     *             you want to play
     * @return True if the <code>player</code> has been prepared and is
     * ready to play, false otherwise
     */
    @Override
    public boolean setDataSource(@NonNull final String path) {
        cancelCrossfade();
        mIsInitialized = false;
        mIsInitialized = setDataSourceImpl(mCurrentMediaPlayer, path);
        if (mIsInitialized) {
            setNextDataSource(null);
            updateVolume();
        }
        return mIsInitialized;
    }

    /**
     * @param player The {@link MediaPlayer} to use
     * @param path   The path of the file, or the http/rtsp URL of the stream
     *               you want to play
     * @return True if the <code>player</code> has been prepared and is
     * ready to play, false otherwise
     */
    private boolean setDataSourceImpl(@NonNull final MediaPlayer player, @NonNull final String path) {
        if (context == null) {
            return false;
        }
        try {
            player.reset();
            player.setOnPreparedListener(null);
            if (path.startsWith("content://")) {
                player.setDataSource(context, Uri.parse(path));
            } else {
                player.setDataSource(path);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                player.setAudioAttributes(MusicService.PLAYBACK_ATTRIBUTE);
            } else {
                player.setAudioStreamType(AudioManager.STREAM_MUSIC);
            }
            player.prepare();
        } catch (Exception e) {
            return false;
        }
        player.setOnCompletionListener(this);
        player.setOnErrorListener(this);
        final Intent intent = new Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        intent.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, getAudioSessionId());
        intent.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.getPackageName());
        intent.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
        context.sendBroadcast(intent);
        return true;
    }

    /**
     * Set the MediaPlayer to start when this MediaPlayer finishes playback.
     *
     * @param path The path of the file, or the http/rtsp URL of the stream
     *             you want to play
     */
    @Override
    public void setNextDataSource(@Nullable final String path) {
        if (context == null) {
            return;
        }
        try {
            mCurrentMediaPlayer.setNextMediaPlayer(null);
        } catch (IllegalArgumentException e) {
            Log.i(TAG, "Next media player is current one, continuing");
        } catch (IllegalStateException e) {
            Log.e(TAG, "Media player not initialized!");
            return;
        }
        if (mNextMediaPlayer != null) {
            mNextMediaPlayer.release();
            mNextMediaPlayer = null;
        }
        if (path == null) {
            return;
        }
        if (PreferenceUtil.getInstance().gaplessPlayback() && PreferenceUtil.getInstance().getCrossfadeDurationMs() == 0) {
            mNextMediaPlayer = new MediaPlayer();
            mNextMediaPlayer.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK);
            mNextMediaPlayer.setAudioSessionId(getAudioSessionId());
            if (setDataSourceImpl(mNextMediaPlayer, path)) {
                try {
                    mCurrentMediaPlayer.setNextMediaPlayer(mNextMediaPlayer);
                } catch (@NonNull IllegalArgumentException | IllegalStateException e) {
                    Log.e(TAG, "setNextDataSource: setNextMediaPlayer()", e);
                    if (mNextMediaPlayer != null) {
                        mNextMediaPlayer.release();
                        mNextMediaPlayer = null;
                    }
                }
            } else {
                if (mNextMediaPlayer != null) {
                    mNextMediaPlayer.release();
                    mNextMediaPlayer = null;
                }
            }
        }
    }

    /**
     * Sets the callbacks
     *
     * @param callbacks The callbacks to use
     */
    @Override
    public void setCallbacks(@Nullable Playback.PlaybackCallbacks callbacks) {
        this.callbacks = callbacks;
    }

    /**
     * @return True if the player is ready to go, false otherwise
     */
    @Override
    public boolean isInitialized() {
        return mIsInitialized;
    }

    /**
     * Starts or resumes playback.
     */
    @Override
    public void start() {
        try {
            mCurrentMediaPlayer.start();
            applyPlaybackSpeedIfPlaying(mCurrentMediaPlayer);
            updateVolume();
            if (crossfading && mFadingOutPlayer != null) {
                try {
                    mFadingOutPlayer.start();
                } catch (IllegalStateException ignored) {
                }
                crossfadeHandler.removeCallbacks(crossfadeTick);
                crossfadeHandler.postDelayed(crossfadeTick, CROSSFADE_STEP_MS);
            }
        } catch (IllegalStateException e) {
            e.printStackTrace();
        }
    }

    /**
     * Resets the MediaPlayer to its uninitialized state.
     */
    @Override
    public void stop() {
        cancelCrossfade();
        mCurrentMediaPlayer.reset();
        mIsInitialized = false;
    }

    /**
     * Releases resources associated with this MediaPlayer object.
     */
    @Override
    public void release() {
        stop();
        mCurrentMediaPlayer.release();
        if (mNextMediaPlayer != null) {
            mNextMediaPlayer.release();
            mNextMediaPlayer = null;
        }
        releaseDynamicsProcessing();
    }

    /**
     * Pauses playback. Call start() to resume.
     */
    @Override
    public void pause() {
        try {
            mCurrentMediaPlayer.pause();
            if (crossfading && mFadingOutPlayer != null) {
                crossfadeHandler.removeCallbacks(crossfadeTick);
                try {
                    if (mFadingOutPlayer.isPlaying()) {
                        mFadingOutPlayer.pause();
                    }
                } catch (IllegalStateException ignored) {
                }
            }
        } catch (IllegalStateException e) {
            e.printStackTrace();
        }
    }

    /**
     * Checks whether the MultiPlayer is playing.
     */
    @Override
    public boolean isPlaying() {
        return mIsInitialized && mCurrentMediaPlayer.isPlaying();
    }

    /**
     * Gets the duration of the file.
     *
     * @return The duration in milliseconds
     */
    @Override
    public int duration() {
        if (!mIsInitialized) {
            return -1;
        }
        try {
            return mCurrentMediaPlayer.getDuration();
        } catch (IllegalStateException e) {
            e.printStackTrace();
            return -1;
        }
    }

    /**
     * Gets the current playback position.
     *
     * @return The current position in milliseconds
     */
    @Override
    public int position() {
        if (!mIsInitialized) {
            return -1;
        }
        try {
            return mCurrentMediaPlayer.getCurrentPosition();
        } catch (IllegalStateException e) {
            e.printStackTrace();
            return -1;
        }
    }

    /**
     * Gets the current playback position.
     *
     * @param whereto The offset in milliseconds from the start to seek to
     */
    @Override
    public void seek(final int whereto) {
        try {
            mCurrentMediaPlayer.seekTo(whereto);
        } catch (IllegalStateException e) {
            e.printStackTrace();
        }
    }

    private void setVolume(final float vol) {
        final float master = Math.max(0.0f, Math.min(1.0f, vol));
        final float left = master * (audioBalance > 0.0f ? (1.0f - audioBalance) : 1.0f);
        final float right = master * (audioBalance < 0.0f ? (1.0f + audioBalance) : 1.0f);
        try {
            mCurrentMediaPlayer.setVolume(left, right);
        } catch (final IllegalStateException e) {
            OopsHandler.collectStackTrace(e);
        }
        if (mFadingOutPlayer != null) {
            final float outMaster = Math.max(0.0f, Math.min(1.0f, crossfadeOutFactor * duckingFactor * sleepFadeFactor));
            final float outLeft = outMaster * (audioBalance > 0.0f ? (1.0f - audioBalance) : 1.0f);
            final float outRight = outMaster * (audioBalance < 0.0f ? (1.0f + audioBalance) : 1.0f);
            try {
                mFadingOutPlayer.setVolume(outLeft, outRight);
            } catch (final IllegalStateException ignored) {
            }
        }
    }

    /**
     * Sets the audio session ID.
     *
     * @param sessionId The audio session ID
     */
    @Override
    public boolean setAudioSessionId(final int sessionId) {
        try {
            mCurrentMediaPlayer.setAudioSessionId(sessionId);
            return true;
        } catch (@NonNull IllegalArgumentException | IllegalStateException e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Returns the audio session ID.
     *
     * @return The current audio session ID.
     */
    @Override
    public int getAudioSessionId() {
        return mCurrentMediaPlayer.getAudioSessionId();
    }

    /**
     * Set the replay gain to be applied immediately. It should match the tags of the current song.
     *
     * @param replaygain gain in dB, or NaN for no replay gain (equivalent to 0dB)
     */
    @Override
    public void setReplayGain(float replaygain) {
        this.replaygain = replaygain;
        updateVolume();
    }

    /**
     * Set the ducking factor to be applied immediately.
     *
     * @param duckingFactor gain as a linear factor, between 0.0 and 1.0.
     */
    @Override
    public void setDuckingFactor(float duckingFactor) {
        this.duckingFactor = Math.max(0.0f, Math.min(1.0f, duckingFactor));
        updateVolume();
    }

    @Override
    public void setSleepFadeFactor(float factor) {
        this.sleepFadeFactor = Math.max(0.0f, Math.min(1.0f, factor));
        updateVolume();
    }

    @Override
    public void setAudioBalance(float balance) {
        this.audioBalance = Math.max(-1.0f, Math.min(1.0f, Float.isNaN(balance) ? 0.0f : balance));
        updateVolume();
    }

    @Override
    public boolean setPlaybackSpeed(float speed) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return false;
        }
        this.playbackSpeed = Math.max(0.5f, Math.min(2.0f, Float.isNaN(speed) ? 1.0f : speed));
        return applyPlaybackSpeedIfPlaying(mCurrentMediaPlayer);
    }

    @Override
    public float getPlaybackSpeed() {
        return playbackSpeed;
    }

    private boolean applyPlaybackSpeedIfPlaying(@NonNull final MediaPlayer player) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return false;
        }
        // Calling setPlaybackParams while paused implicitly starts playback on Android.
        try {
            if (!mIsInitialized || !player.isPlaying()) {
                return true;
            }
            final PlaybackParams params = player.getPlaybackParams();
            params.setSpeed(playbackSpeed);
            player.setPlaybackParams(params);
            return true;
        } catch (IllegalStateException | IllegalArgumentException | UnsupportedOperationException e) {
            Log.w(TAG, "Failed to set playback speed=" + playbackSpeed, e);
            return false;
        }
    }

    @Override
    public boolean startCrossfadeTo(@NonNull final String path, final int durationMs) {
        if (context == null || durationMs <= 0) {
            return false;
        }
        // Clean up any previous fade-out player first
        releaseFadingOutPlayer();
        crossfadeHandler.removeCallbacks(crossfadeTick);

        final MediaPlayer oldPlayer = mCurrentMediaPlayer;
        final MediaPlayer newPlayer = new MediaPlayer();
        newPlayer.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK);
        if (!setDataSourceImpl(newPlayer, path)) {
            try {
                newPlayer.release();
            } catch (RuntimeException ignored) {
            }
            return false;
        }

        // Detach listeners from old player so its end/error won't affect the new track
        oldPlayer.setOnCompletionListener(null);
        oldPlayer.setOnErrorListener(null);
        try {
            oldPlayer.setNextMediaPlayer(null);
        } catch (RuntimeException ignored) {
        }

        mFadingOutPlayer = oldPlayer;
        mCurrentMediaPlayer = newPlayer;
        mIsInitialized = true;
        releaseDynamicsProcessing();

        crossfading = true;
        crossfadeDurationMs = durationMs;
        crossfadeElapsedMs = 0L;
        crossfadeInFactor = 0.0f;
        crossfadeOutFactor = 1.0f;
        updateVolume();

        try {
            mCurrentMediaPlayer.start();
            applyPlaybackSpeedIfPlaying(mCurrentMediaPlayer);
        } catch (IllegalStateException e) {
            Log.w(TAG, "Failed to start crossfade player", e);
            finishCrossfade();
            return false;
        }
        if (callbacks != null) {
            callbacks.onAudioSessionIdChanged(getAudioSessionId());
        }
        crossfadeHandler.postDelayed(crossfadeTick, CROSSFADE_STEP_MS);
        return true;
    }

    @Override
    public void cancelCrossfade() {
        crossfadeHandler.removeCallbacks(crossfadeTick);
        crossfading = false;
        crossfadeInFactor = 1.0f;
        crossfadeOutFactor = 0.0f;
        releaseFadingOutPlayer();
        updateVolume();
    }

    @Override
    public boolean isCrossfading() {
        return crossfading;
    }

    private void finishCrossfade() {
        crossfadeHandler.removeCallbacks(crossfadeTick);
        crossfading = false;
        crossfadeInFactor = 1.0f;
        crossfadeOutFactor = 0.0f;
        releaseFadingOutPlayer();
        updateVolume();
    }

    private void releaseFadingOutPlayer() {
        if (mFadingOutPlayer != null) {
            try {
                mFadingOutPlayer.stop();
            } catch (RuntimeException ignored) {
            }
            try {
                mFadingOutPlayer.release();
            } catch (RuntimeException ignored) {
            }
            mFadingOutPlayer = null;
        }
    }

    private void releaseDynamicsProcessing() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && mDynamicsProcessing != null) {
            try {
                mDynamicsProcessing.release();
            } catch (final RuntimeException ignored) {
            }
            mDynamicsProcessing = null;
        }
        mDynamicsProcessingSessionId = -1;
    }

    @RequiresApi(api = Build.VERSION_CODES.P)
    private void applyReplayGainOnDynamicsProcessing() {
        if (Float.isNaN(replaygain)) {
            releaseDynamicsProcessing();
        } else {
            final int sessionId = mCurrentMediaPlayer.getAudioSessionId();
            if (mDynamicsProcessing != null && mDynamicsProcessingSessionId != sessionId) {
                releaseDynamicsProcessing();
            }
            if (mDynamicsProcessing == null) {
                mDynamicsProcessing = new DynamicsProcessing(sessionId);
                mDynamicsProcessingSessionId = sessionId;
                mDynamicsProcessing.setEnabled(true);
            }

            // setInputGainAllChannelsTo uses a dB scale
            mDynamicsProcessing.setInputGainAllChannelsTo(replaygain);
        }
    }

    private void updateVolume() {
        float volume = 1.0f;

        if (!Float.isNaN(replaygain)) {
            // setVolume uses a linear scale
            float rgResult = ((float) Math.pow(10.0, (replaygain / 20.0)));
            volume = Math.max(0.0F, Math.min(1.0F, rgResult));
        }

        if (App.DYNAMICS_PROCESSING_AVAILABLE) {
            try {
                applyReplayGainOnDynamicsProcessing();

                // DynamicsProcessing is in charge of replay gain, revert volume to 100%
                volume = 1.0f;
            } catch (final RuntimeException error) {
                // This can happen with:
                // - UnsupportedOperationException: an external equalizer is in use
                // - RuntimeException: AudioEffect: set/get parameter error
                // Release broken instance and fallback to volume modification in this case
                releaseDynamicsProcessing();
                OopsHandler.collectStackTrace(error);
                //SafeToast.show(App.getStaticContext(), "Could not apply replay gain using DynamicsProcessing");
            }
        }

        volume = volume * duckingFactor * sleepFadeFactor * crossfadeInFactor;

        setVolume(volume);
    }

    @Override
    public boolean onError(final MediaPlayer mp, final int what, final int extra) {
        if (mp == mCurrentMediaPlayer) {
            if (context != null) {
                SafeToast.show(context, context.getResources().getString(R.string.unplayable_file));
            }
            mIsInitialized = false;
            mCurrentMediaPlayer.release();
            if (mNextMediaPlayer != null) {
                mCurrentMediaPlayer = mNextMediaPlayer;
                mIsInitialized = true;
                mNextMediaPlayer = null;
                if (callbacks != null) {
                    callbacks.onTrackWentToNext();
                }
            } else {
                releaseDynamicsProcessing();
                mCurrentMediaPlayer = new MediaPlayer();
                mCurrentMediaPlayer.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK);
                if (callbacks != null) {
                    callbacks.onAudioSessionIdChanged(getAudioSessionId());
                }
            }
        } else {
            mIsInitialized = false;
            releaseDynamicsProcessing();
            mCurrentMediaPlayer.release();
            mCurrentMediaPlayer = new MediaPlayer();
            mCurrentMediaPlayer.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK);
            if (callbacks != null) {
                callbacks.onAudioSessionIdChanged(getAudioSessionId());
            }
            if (context != null) {
                SafeToast.show(context, context.getResources().getString(R.string.unplayable_file));
            }
        }
        return false;
    }

    @Override
    public void onCompletion(final MediaPlayer mp) {
        if (mp == mCurrentMediaPlayer && mNextMediaPlayer != null) {
            mIsInitialized = false;
            mCurrentMediaPlayer.release();
            mCurrentMediaPlayer = mNextMediaPlayer;
            mIsInitialized = true;
            mNextMediaPlayer = null;
            if (callbacks != null)
                callbacks.onTrackWentToNext();
        } else {
            if (callbacks != null)
                callbacks.onTrackEnded();
        }
    }
}
