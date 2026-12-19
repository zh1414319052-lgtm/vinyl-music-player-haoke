package com.poupa.vinylmusicplayer.ui.fragments.player;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.PorterDuff;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.databinding.FragmentMiniPlayerBinding;
import com.poupa.vinylmusicplayer.discog.tagging.MultiValuesTagUtil;
import com.poupa.vinylmusicplayer.glide.GlideApp;
import com.poupa.vinylmusicplayer.glide.VinylGlideExtension;
import com.poupa.vinylmusicplayer.helper.MusicPlayerRemote;
import com.poupa.vinylmusicplayer.helper.MusicProgressViewUpdateHelper;
import com.poupa.vinylmusicplayer.helper.PlayPauseButtonOnClickHandler;
import com.poupa.vinylmusicplayer.model.Song;
import com.poupa.vinylmusicplayer.ui.fragments.AbsMusicServiceFragment;
import com.poupa.vinylmusicplayer.views.PlayPauseDrawable;

/**
 * Floating dark-glass vinyl capsule mini player (Style A).
 */
public class MiniPlayerFragment extends AbsMusicServiceFragment implements MusicProgressViewUpdateHelper.Callback {
    private TextView miniPlayerTitle;
    private TextView miniPlayerSubtitle;
    private ImageView miniPlayerImage;
    private View miniDiscContainer;
    private ImageView miniPlayerPlayPauseButton;
    private View miniPlayerPlayPauseContainer;
    private ImageButton miniPlayerNextButton;
    private View miniPlayerCapsule;
    private ProgressBar progressBar;

    private PlayPauseDrawable miniPlayerPlayPauseDrawable;
    private MusicProgressViewUpdateHelper progressViewUpdateHelper;
    @Nullable
    private ObjectAnimator discSpinAnimator;
    private boolean panelExpanded = false;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        progressViewUpdateHelper = new MusicProgressViewUpdateHelper(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        FragmentMiniPlayerBinding binding = FragmentMiniPlayerBinding.inflate(inflater, container, false);
        miniPlayerTitle = binding.miniPlayerTitle;
        miniPlayerSubtitle = binding.miniPlayerSubtitle;
        miniPlayerImage = binding.miniPlayerImage;
        miniDiscContainer = binding.miniDiscContainer;
        miniPlayerPlayPauseButton = binding.miniPlayerPlayPauseButton;
        miniPlayerPlayPauseContainer = binding.miniPlayerPlayPauseContainer;
        miniPlayerNextButton = binding.miniPlayerNextButton;
        miniPlayerCapsule = binding.miniPlayerCapsule;
        progressBar = binding.progressBar;
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        final FlingPlayBackController flingController = new FlingPlayBackController(getActivity());
        view.setOnTouchListener(flingController);
        if (miniPlayerCapsule != null) {
            miniPlayerCapsule.setOnTouchListener(flingController);
            miniPlayerCapsule.setOnClickListener(v -> {
                if (getActivity() instanceof com.poupa.vinylmusicplayer.ui.activities.base.AbsSlidingMusicPanelActivity act) {
                    act.expandPanel();
                }
            });
        }
        setUpMiniPlayer();
    }

    private void setUpMiniPlayer() {
        setUpPlayPauseButton();
        if (miniPlayerNextButton != null) {
            miniPlayerNextButton.setOnClickListener(v -> MusicPlayerRemote.playNextSong(true));
        }
    }

    private void setUpPlayPauseButton() {
        miniPlayerPlayPauseDrawable = new PlayPauseDrawable(getActivity());
        miniPlayerPlayPauseButton.setImageDrawable(miniPlayerPlayPauseDrawable);
        miniPlayerPlayPauseButton.setColorFilter(
                ContextCompat.getColor(requireContext(), R.color.vinyl_studio_on_amber),
                PorterDuff.Mode.SRC_IN);
        final View.OnClickListener clickHandler = new PlayPauseButtonOnClickHandler();
        miniPlayerPlayPauseButton.setOnClickListener(clickHandler);
        if (miniPlayerPlayPauseContainer != null) {
            miniPlayerPlayPauseContainer.setOnClickListener(clickHandler);
        }
    }

    private void updateSongInfo() {
        if (!isAdded() || getContext() == null) {
            return;
        }
        final Song song = MusicPlayerRemote.getCurrentSong();
        miniPlayerTitle.setText(song.getTitle());
        final String artist = MultiValuesTagUtil.merge(song.artistNames);
        if (miniPlayerSubtitle != null) {
            miniPlayerSubtitle.setText(artist != null ? artist : "");
        }
        if (miniPlayerImage != null) {
            GlideApp.with(this)
                    .load(VinylGlideExtension.getSongModel(song))
                    .transition(VinylGlideExtension.getDefaultTransition())
                    .songOptions(song)
                    .centerCrop()
                    .into(miniPlayerImage);
        }
    }

    public void setPanelExpanded(boolean expanded) {
        this.panelExpanded = expanded;
        updateDiscSpinState();
    }

    private void updateDiscSpinState() {
        if (miniDiscContainer == null) {
            return;
        }
        final boolean shouldSpin = isResumed() && !panelExpanded && MusicPlayerRemote.isPlaying();
        if (shouldSpin) {
            if (discSpinAnimator == null) {
                discSpinAnimator = ObjectAnimator.ofFloat(miniDiscContainer, View.ROTATION, miniDiscContainer.getRotation(), miniDiscContainer.getRotation() + 360f);
                discSpinAnimator.setDuration(16_000L);
                discSpinAnimator.setRepeatCount(ValueAnimator.INFINITE);
                discSpinAnimator.setInterpolator(new LinearInterpolator());
            }
            if (!discSpinAnimator.isStarted()) {
                miniDiscContainer.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                discSpinAnimator.start();
            } else if (discSpinAnimator.isPaused()) {
                miniDiscContainer.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                discSpinAnimator.resume();
            }
        } else {
            if (discSpinAnimator != null && discSpinAnimator.isRunning()) {
                discSpinAnimator.pause();
            }
            miniDiscContainer.setLayerType(View.LAYER_TYPE_NONE, null);
        }
    }

    @Override
    public void onServiceConnected() {
        updateSongInfo();
        updatePlayPauseDrawableState(false);
        updateDiscSpinState();
    }

    @Override
    public void onPlayingMetaChanged() {
        updateSongInfo();
        updateDiscSpinState();
    }

    @Override
    public void onPlayStateChanged() {
        updatePlayPauseDrawableState(true);
        updateDiscSpinState();
    }

    @Override
    public void onUpdateProgressViews(int progress, int total) {
        progressBar.setMax(Math.max(1, total));
        progressBar.setProgress(Math.max(0, Math.min(progress, total)));
    }

    @Override
    public void onResume() {
        super.onResume();
        progressViewUpdateHelper.start();
        updateSongInfo();
        updatePlayPauseDrawableState(false);
        updateDiscSpinState();
    }

    @Override
    public void onPause() {
        super.onPause();
        progressViewUpdateHelper.stop();
        if (discSpinAnimator != null) {
            discSpinAnimator.pause();
        }
        if (miniDiscContainer != null) {
            miniDiscContainer.setLayerType(View.LAYER_TYPE_NONE, null);
        }
    }

    @Override
    public void onDestroyView() {
        if (discSpinAnimator != null) {
            discSpinAnimator.cancel();
            discSpinAnimator = null;
        }
        if (miniDiscContainer != null) {
            miniDiscContainer.setLayerType(View.LAYER_TYPE_NONE, null);
        }
        super.onDestroyView();
    }

    private static class FlingPlayBackController implements View.OnTouchListener {
        private final GestureDetector flingPlayBackController;

        FlingPlayBackController(Context context) {
            flingPlayBackController = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                    if (e1 == null || e2 == null) {
                        return false;
                    }
                    if (Math.abs(velocityX) > Math.abs(velocityY) && Math.abs(velocityX) > 250f) {
                        if (velocityX < 0) {
                            MusicPlayerRemote.playNextSong(true);
                            return true;
                        } else if (velocityX > 0) {
                            MusicPlayerRemote.playPreviousSong(true);
                            return true;
                        }
                    }
                    return false;
                }
            });
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            return flingPlayBackController.onTouchEvent(event);
        }
    }

    protected void updatePlayPauseDrawableState(boolean animate) {
        if (miniPlayerPlayPauseDrawable == null) {
            return;
        }
        if (MusicPlayerRemote.isPlaying()) {
            miniPlayerPlayPauseDrawable.setPause(animate);
        } else {
            miniPlayerPlayPauseDrawable.setPlay(animate);
        }
    }
}
