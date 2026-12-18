package com.poupa.vinylmusicplayer.service.playback;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * @author Karim Abou Zeid (kabouzeid)
 */
public interface Playback {

    boolean setDataSource(String path);

    void setNextDataSource(@Nullable String path);

    void setCallbacks(PlaybackCallbacks callbacks);

    boolean isInitialized();

    void start();

    void stop();

    void release();

    void pause();

    boolean isPlaying();

    int duration();

    int position();

    void seek(int whereto);

    boolean setAudioSessionId(int sessionId);

    int getAudioSessionId();

    void setReplayGain(float replaygain);

    void setDuckingFactor(float duckingFactor);

    void setSleepFadeFactor(float factor);

    void setAudioBalance(float balance);

    boolean setPlaybackSpeed(float speed);

    float getPlaybackSpeed();

    boolean startCrossfadeTo(@NonNull String path, int durationMs);

    void cancelCrossfade();

    boolean isCrossfading();

    interface PlaybackCallbacks {
        void onTrackWentToNext();

        void onTrackEnded();

        default void onAudioSessionIdChanged(int sessionId) {
        }
    }
}
