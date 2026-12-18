package com.poupa.vinylmusicplayer.dialogs;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;

import com.afollestad.materialdialogs.DialogAction;
import com.afollestad.materialdialogs.MaterialDialog;
import com.afollestad.materialdialogs.internal.ThemeSingleton;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.databinding.DialogSleepTimerBinding;
import com.poupa.vinylmusicplayer.helper.MusicPlayerRemote;
import com.poupa.vinylmusicplayer.helper.PendingIntentCompat;
import com.poupa.vinylmusicplayer.service.MusicService;
import com.poupa.vinylmusicplayer.util.MusicUtil;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;
import com.poupa.vinylmusicplayer.util.SafeToast;
import com.triggertrap.seekarc.SeekArc;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * @author Karim Abou Zeid (kabouzeid)
 */
public class SleepTimerDialog extends DialogFragment {
    private static final int MAX_SLEEP_TIMER_MINUTES = 10_080;
    private static final int MAX_SEEK_ARC_MINUTES = 120;

    SeekArc seekArc;
    private EditText timerDisplay;
    private CheckBox shouldFinishLastSong;
    private CheckBox shouldFadeOut;

    int seekArcProgress;
    MaterialDialog materialDialog;
    private TimerUpdater timerUpdater;
    final AtomicBoolean changingText = new AtomicBoolean(false);

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (timerUpdater != null) {
            timerUpdater.cancel();
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        Activity activity = requireActivity();
        DialogSleepTimerBinding binding = DialogSleepTimerBinding.inflate(getLayoutInflater());
        seekArc = binding.seekArc;
        timerDisplay = binding.timerDisplay;
        shouldFinishLastSong = binding.shouldFinishLastSong;
        shouldFadeOut = binding.shouldFadeOutSleepTimer;

        timerUpdater = new TimerUpdater();
        materialDialog = new MaterialDialog.Builder(activity)
                .title(activity.getResources().getString(R.string.action_sleep_timer))
                .positiveText(R.string.action_set)
                .onPositive((dialog, which) -> {
                    PreferenceUtil.getInstance().setSleepTimerFinishMusic(shouldFinishLastSong.isChecked());
                    PreferenceUtil.getInstance().setSleepTimerFadeOut(shouldFadeOut.isChecked());
                    MusicPlayerRemote.cancelSleepFade();

                    final int minutes = Math.max(0, Math.min(seekArcProgress, MAX_SLEEP_TIMER_MINUTES));

                    PendingIntent pi = makeTimerPendingIntent(PendingIntent.FLAG_CANCEL_CURRENT);

                    final long nextSleepTimerElapsedTime = SystemClock.elapsedRealtime() + minutes * 60_000L;
                    PreferenceUtil.getInstance().setNextSleepTimerElapsedRealtime(nextSleepTimerElapsedTime);
                    AlarmManager am = (AlarmManager) activity.getSystemService(Context.ALARM_SERVICE);
                    if (am != null && pi != null) {
                        am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, nextSleepTimerElapsedTime, pi);
                    }

                    SafeToast.show(activity, activity.getResources().getString(R.string.sleep_timer_set, minutes));
                })
                .onNeutral((dialog, which) -> {
                    final PendingIntent previous = makeTimerPendingIntent(PendingIntent.FLAG_NO_CREATE);
                    if (previous != null) {
                        AlarmManager am = (AlarmManager) activity.getSystemService(Context.ALARM_SERVICE);
                        if (am != null) {
                            am.cancel(previous);
                        }
                        previous.cancel();
                        SafeToast.show(activity, activity.getResources().getString(R.string.sleep_timer_canceled));
                    }

                    MusicService musicService = MusicPlayerRemote.musicService;
                    if (musicService != null) {
                        musicService.cancelSleepFade();
                        if (musicService.pendingQuit) {
                            musicService.pendingQuit = false;
                            SafeToast.show(activity, activity.getResources().getString(R.string.sleep_timer_canceled));
                        }
                    }
                })
                .showListener(dialog -> {
                    if (makeTimerPendingIntent(PendingIntent.FLAG_NO_CREATE) != null) {
                        timerUpdater.start();
                    }
                })
                .customView(binding.getRoot(), false)
                .build();

        if (materialDialog.getCustomView() == null) {
            return materialDialog;
        }

        boolean finishMusic = PreferenceUtil.getInstance().getSleepTimerFinishMusic();
        shouldFinishLastSong.setChecked(finishMusic);
        boolean fadeOut = PreferenceUtil.getInstance().getSleepTimerFadeOut();
        shouldFadeOut.setChecked(fadeOut);
        shouldFadeOut.setEnabled(!finishMusic);
        shouldFinishLastSong.setOnCheckedChangeListener((buttonView, isChecked) -> shouldFadeOut.setEnabled(!isChecked));

        binding.sleepPreset15.setOnClickListener(v -> applyPresetMinutes(15));
        binding.sleepPreset30.setOnClickListener(v -> applyPresetMinutes(30));
        binding.sleepPreset45.setOnClickListener(v -> applyPresetMinutes(45));
        binding.sleepPreset60.setOnClickListener(v -> applyPresetMinutes(60));

        seekArc.setProgressColor(ThemeSingleton.get().positiveColor.getDefaultColor());
        seekArc.setThumbColor(ThemeSingleton.get().positiveColor.getDefaultColor());

        seekArc.post(() -> {
            int width = seekArc.getWidth();
            int height = seekArc.getHeight();
            int small = Math.min(width, height);

            FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(seekArc.getLayoutParams());
            layoutParams.height = small;
            seekArc.setLayoutParams(layoutParams);
        });

        seekArcProgress = Math.max(0, Math.min(PreferenceUtil.getInstance().getLastSleepTimerValue(), MAX_SLEEP_TIMER_MINUTES));
        updateTimeDisplayTime();
        seekArc.setProgress(Math.min(seekArcProgress, MAX_SEEK_ARC_MINUTES));

        timerDisplay.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {

            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {

            }

            @Override
            public void afterTextChanged(Editable s) {
                if (changingText.get()) {
                    return;
                }
                changingText.set(true);
                try {
                    final String val = s != null ? s.toString().trim() : "";
                    int parsed = 0;
                    if (!val.isEmpty()) {
                        try {
                            final long raw = Long.parseLong(val);
                            parsed = (int) Math.max(0L, Math.min(raw, MAX_SLEEP_TIMER_MINUTES));
                        } catch (NumberFormatException ignored) {
                            parsed = MAX_SLEEP_TIMER_MINUTES;
                        }
                    }
                    seekArcProgress = parsed;
                    seekArc.setProgress(Math.min(parsed, MAX_SEEK_ARC_MINUTES));
                    PreferenceUtil.getInstance().setLastSleepTimerValue(seekArcProgress);
                } finally {
                    changingText.set(false);
                }
            }
        });

        seekArc.setOnSeekArcChangeListener(new SeekArc.OnSeekArcChangeListener() {
            @Override
            public void onProgressChanged(@NonNull SeekArc seekArc, int i, boolean b) {
                if (changingText.get()) {
                    return;
                }
                final int clamped = Math.max(0, Math.min(i, MAX_SEEK_ARC_MINUTES));
                if (seekArcProgress == clamped) {
                    return;
                }
                seekArcProgress = clamped;
                changingText.set(true);
                try {
                    updateTimeDisplayTime();
                } finally {
                    changingText.set(false);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekArc seekArc) {

            }

            @Override
            public void onStopTrackingTouch(SeekArc seekArc) {
                PreferenceUtil.getInstance().setLastSleepTimerValue(seekArcProgress);
            }
        });

        return materialDialog;
    }

    void updateTimeDisplayTime() {
        timerDisplay.setText(String.valueOf(seekArcProgress));
    }

    private PendingIntent makeTimerPendingIntent(int flag) {
        final Activity act = getActivity();
        if (act == null) {
            return null;
        }
        return PendingIntentCompat.getService(act, 0, makeTimerIntent(act), flag);
    }

    private void applyPresetMinutes(final int minutes) {
        changingText.set(true);
        try {
            seekArcProgress = Math.max(0, Math.min(minutes, MAX_SLEEP_TIMER_MINUTES));
            seekArc.setProgress(Math.min(seekArcProgress, MAX_SEEK_ARC_MINUTES));
            updateTimeDisplayTime();
            PreferenceUtil.getInstance().setLastSleepTimerValue(seekArcProgress);
        } finally {
            changingText.set(false);
        }
    }

    private Intent makeTimerIntent(@NonNull Context context) {
        Intent intent = new Intent(context, MusicService.class);
        if (shouldFinishLastSong.isChecked()) {
            return intent.setAction(MusicService.ACTION_PENDING_QUIT);
        }
        if (shouldFadeOut != null && shouldFadeOut.isChecked()) {
            return intent.setAction(MusicService.ACTION_FADE_QUIT);
        }
        return intent.setAction(MusicService.ACTION_QUIT);
    }

    void updateCancelButton() {
        MusicService musicService = MusicPlayerRemote.musicService;
        if (musicService != null && musicService.pendingQuit) {
            materialDialog.setActionButton(DialogAction.NEUTRAL, materialDialog.getContext().getString(R.string.cancel_current_timer));
        } else {
            materialDialog.setActionButton(DialogAction.NEUTRAL, null);
        }
    }

    private class TimerUpdater extends CountDownTimer {
        TimerUpdater() {
            super(Math.max(0L, PreferenceUtil.getInstance().getNextSleepTimerElapsedRealTime() - SystemClock.elapsedRealtime()), 1000);
        }

        @Override
        public void onTick(long millisUntilFinished) {
            materialDialog.setActionButton(DialogAction.NEUTRAL, materialDialog.getContext().getString(R.string.cancel_current_timer) + " (" + MusicUtil.getReadableDurationString(millisUntilFinished) + ")");
        }

        @Override
        public void onFinish() {
            updateCancelButton();
        }
    }
}
