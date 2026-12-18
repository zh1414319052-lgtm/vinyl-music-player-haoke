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

package com.poupa.vinylmusicplayer.ui.activities;

import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kabouzeid.appthemehelper.ThemeStore;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.databinding.ActivityEqualizerBinding;
import com.poupa.vinylmusicplayer.helper.MusicPlayerRemote;
import com.poupa.vinylmusicplayer.service.AudioEffectsManager;
import com.poupa.vinylmusicplayer.ui.activities.base.AbsBaseActivity;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Built-in equalizer and bass boost panel used when requested or when no system EQ app exists.
 */
public class EqualizerActivity extends AbsBaseActivity {
    private ActivityEqualizerBinding binding;
    private final List<SeekBar> bandSeekBars = new ArrayList<>();
    private final List<TextView> bandValueViews = new ArrayList<>();
    private short minBandLevel = -1500;
    private short maxBandLevel = 1500;
    private short numPresets = 0;
    private boolean updatingUi = false;

    @Override
    protected void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEqualizerBinding.inflate(LayoutInflater.from(this));
        setContentView(binding.getRoot());

        setDrawUnderStatusbar();
        setStatusbarColorAuto();
        setNavigationbarColorAuto();
        setTaskDescriptionColorAuto();

        binding.toolbar.setBackgroundColor(ThemeStore.primaryColor(this));
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(R.string.equalizer);
        }

        final int sessionId = MusicPlayerRemote.getAudioSessionId();
        final AudioEffectsManager manager = AudioEffectsManager.getInstance();
        final boolean attached = manager.attachToSession(sessionId);
        final Equalizer eq = manager.getEqualizer();
        if (!attached || eq == null) {
            binding.eqUnavailableText.setVisibility(View.VISIBLE);
            binding.eqControlsContainer.setVisibility(View.GONE);
            binding.eqEnableSwitch.setEnabled(false);
            return;
        }

        setupControls(manager, eq, manager.getBassBoost());
    }

    private void setupControls(
            @NonNull final AudioEffectsManager manager,
            @NonNull final Equalizer eq,
            @Nullable final BassBoost bassBoost) {
        final PreferenceUtil prefs = PreferenceUtil.getInstance();
        final short[] range;
        try {
            range = eq.getBandLevelRange();
            minBandLevel = range[0];
            maxBandLevel = range[1];
            numPresets = eq.getNumberOfPresets();
        } catch (RuntimeException ignored) {
            binding.eqUnavailableText.setVisibility(View.VISIBLE);
            binding.eqControlsContainer.setVisibility(View.GONE);
            binding.eqEnableSwitch.setEnabled(false);
            return;
        }

        binding.eqEnableSwitch.setChecked(prefs.isEqEnabled());
        binding.eqEnableSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.setEqEnabled(isChecked);
            manager.applySavedSettings();
        });

        // Presets spinner
        final List<String> presetNames = new ArrayList<>();
        for (short i = 0; i < numPresets; i++) {
            presetNames.add(eq.getPresetName(i));
        }
        presetNames.add(getString(R.string.eq_custom_preset));
        final ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, presetNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.eqPresetSpinner.setAdapter(adapter);

        final int savedPreset = prefs.getEqPreset();
        updatingUi = true;
        binding.eqPresetSpinner.setSelection(savedPreset >= 0 && savedPreset < numPresets ? savedPreset : numPresets);
        updatingUi = false;

        binding.eqPresetSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (updatingUi) return;
                if (position >= 0 && position < numPresets) {
                    prefs.setEqPreset(position);
                    try {
                        eq.usePreset((short) position);
                        saveCurrentBandLevels(eq, prefs);
                        refreshBandViews(eq);
                    } catch (RuntimeException ignored) {
                    }
                    manager.applySavedSettings();
                } else {
                    prefs.setEqPreset(-1);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        // Bands
        final short numBands = eq.getNumberOfBands();
        final int span = Math.max(1, maxBandLevel - minBandLevel);
        for (short b = 0; b < numBands; b++) {
            final short bandIndex = b;
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, 12, 0, 12);

            final LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);

            final TextView freqView = new TextView(this);
            final int centerHz = eq.getCenterFreq(bandIndex) / 1000;
            freqView.setText(centerHz >= 1000
                    ? String.format(Locale.US, "%.1f kHz", centerHz / 1000f)
                    : String.format(Locale.US, "%d Hz", centerHz));
            freqView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final TextView dbView = new TextView(this);
            final short level = eq.getBandLevel(bandIndex);
            dbView.setText(formatDb(level));

            header.addView(freqView);
            header.addView(dbView);
            row.addView(header);

            final SeekBar seekBar = new SeekBar(this);
            seekBar.setMax(span);
            seekBar.setProgress(Math.max(0, Math.min(span, level - minBandLevel)));
            seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    if (!fromUser || updatingUi) return;
                    final short newLevel = (short) (minBandLevel + progress);
                    dbView.setText(formatDb(newLevel));
                    try {
                        eq.setBandLevel(bandIndex, newLevel);
                    } catch (RuntimeException ignored) {
                    }
                    prefs.setEqPreset(-1);
                    updatingUi = true;
                    binding.eqPresetSpinner.setSelection(numPresets);
                    updatingUi = false;
                    saveCurrentBandLevels(eq, prefs);
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar sb) {
                }
            });
            row.addView(seekBar);

            bandSeekBars.add(seekBar);
            bandValueViews.add(dbView);
            binding.eqBandsContainer.addView(row);
        }

        // Bass boost
        final boolean bassSupported = bassBoost != null && bassBoost.getStrengthSupported();
        binding.eqBassSeekbar.setEnabled(bassSupported);
        final int initialBass = prefs.getEqBassBoost();
        binding.eqBassSeekbar.setProgress(initialBass);
        updateBassLabel(initialBass);
        binding.eqBassSeekbar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateBassLabel(progress);
                if (!fromUser) return;
                prefs.setEqBassBoost(progress);
                manager.applySavedSettings();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        binding.eqResetButton.setOnClickListener(v -> {
            prefs.setEqPreset(-1);
            prefs.setEqBassBoost(0);
            try {
                for (short b = 0; b < numBands; b++) {
                    eq.setBandLevel(b, (short) 0);
                }
                saveCurrentBandLevels(eq, prefs);
                refreshBandViews(eq);
            } catch (RuntimeException ignored) {
            }
            updatingUi = true;
            binding.eqPresetSpinner.setSelection(numPresets);
            binding.eqBassSeekbar.setProgress(0);
            updateBassLabel(0);
            updatingUi = false;
            manager.applySavedSettings();
        });
    }

    private void updateBassLabel(final int strength) {
        final int pct = Math.round(strength / 10f);
        binding.eqBassLabel.setText(getString(R.string.eq_bass_boost) + ": " + pct + "%");
    }

    private void refreshBandViews(@NonNull final Equalizer eq) {
        final int span = Math.max(1, maxBandLevel - minBandLevel);
        updatingUi = true;
        for (short b = 0; b < bandSeekBars.size(); b++) {
            final short level = eq.getBandLevel(b);
            bandSeekBars.get(b).setProgress(Math.max(0, Math.min(span, level - minBandLevel)));
            bandValueViews.get(b).setText(formatDb(level));
        }
        updatingUi = false;
    }

    private static void saveCurrentBandLevels(@NonNull final Equalizer eq, @NonNull final PreferenceUtil prefs) {
        final short numBands = eq.getNumberOfBands();
        final StringBuilder sb = new StringBuilder();
        for (short b = 0; b < numBands; b++) {
            if (b > 0) sb.append(',');
            sb.append(eq.getBandLevel(b));
        }
        prefs.setEqBandLevels(sb.toString());
    }

    private static String formatDb(final short milliBel) {
        return String.format(Locale.US, "%+.1f dB", milliBel / 100f);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull final MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
