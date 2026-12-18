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

package com.poupa.vinylmusicplayer.service;

import android.media.audiofx.AudioEffect;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.poupa.vinylmusicplayer.util.PreferenceUtil;

/**
 * Manages built-in Equalizer and BassBoost AudioEffects attached to the active MediaPlayer session.
 */
public final class AudioEffectsManager {
    private static final String TAG = AudioEffectsManager.class.getSimpleName();
    private static AudioEffectsManager sInstance;

    @Nullable
    private Equalizer equalizer;
    @Nullable
    private BassBoost bassBoost;
    private int boundSessionId = AudioEffect.ERROR_BAD_VALUE;

    private AudioEffectsManager() {
    }

    @NonNull
    public static synchronized AudioEffectsManager getInstance() {
        if (sInstance == null) {
            sInstance = new AudioEffectsManager();
        }
        return sInstance;
    }

    public synchronized boolean attachToSession(final int sessionId) {
        if (sessionId <= 0 || sessionId == AudioEffect.ERROR_BAD_VALUE) {
            return false;
        }
        if (boundSessionId == sessionId && equalizer != null) {
            applySavedSettings();
            return true;
        }
        release();
        try {
            equalizer = new Equalizer(0, sessionId);
            boundSessionId = sessionId;
        } catch (Throwable t) {
            Log.w(TAG, "Equalizer unavailable for session " + sessionId, t);
            equalizer = null;
            boundSessionId = AudioEffect.ERROR_BAD_VALUE;
            return false;
        }
        try {
            bassBoost = new BassBoost(0, sessionId);
        } catch (Throwable t) {
            Log.w(TAG, "BassBoost unavailable for session " + sessionId, t);
            bassBoost = null;
        }
        applySavedSettings();
        return true;
    }

    @Nullable
    public synchronized Equalizer getEqualizer() {
        return equalizer;
    }

    @Nullable
    public synchronized BassBoost getBassBoost() {
        return bassBoost;
    }

    public synchronized void applySavedSettings() {
        final PreferenceUtil prefs = PreferenceUtil.getInstance();
        final boolean enabled = prefs.isEqEnabled();

        if (equalizer != null) {
            try {
                final short preset = (short) prefs.getEqPreset();
                final short numPresets = equalizer.getNumberOfPresets();
                final short bands = equalizer.getNumberOfBands();
                if (preset >= 0 && preset < numPresets) {
                    equalizer.usePreset(preset);
                } else {
                    final String csv = prefs.getEqBandLevels();
                    if (!TextUtils.isEmpty(csv)) {
                        final String[] parts = csv.split(",");
                        final short[] range = equalizer.getBandLevelRange();
                        for (short b = 0; b < bands && b < parts.length; b++) {
                            try {
                                final short raw = Short.parseShort(parts[b].trim());
                                final short clamped = (short) Math.max(range[0], Math.min(range[1], raw));
                                equalizer.setBandLevel(b, clamped);
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    }
                }
                equalizer.setEnabled(enabled);
            } catch (RuntimeException t) {
                Log.w(TAG, "Failed to apply equalizer settings", t);
            }
        }

        if (bassBoost != null) {
            try {
                final int strength = prefs.getEqBassBoost();
                if (bassBoost.getStrengthSupported()) {
                    bassBoost.setStrength((short) Math.max(0, Math.min(1000, strength)));
                }
                bassBoost.setEnabled(enabled && strength > 0);
            } catch (RuntimeException t) {
                Log.w(TAG, "Failed to apply bass boost settings", t);
            }
        }
    }

    public synchronized void release() {
        if (equalizer != null) {
            try {
                equalizer.release();
            } catch (RuntimeException ignored) {
            }
            equalizer = null;
        }
        if (bassBoost != null) {
            try {
                bassBoost.release();
            } catch (RuntimeException ignored) {
            }
            bassBoost = null;
        }
        boundSessionId = AudioEffect.ERROR_BAD_VALUE;
    }
}
