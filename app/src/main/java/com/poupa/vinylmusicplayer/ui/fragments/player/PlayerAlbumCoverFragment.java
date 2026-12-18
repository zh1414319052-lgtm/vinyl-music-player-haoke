package com.poupa.vinylmusicplayer.ui.fragments.player;

import android.animation.Animator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager.widget.ViewPager;

import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.adapter.AlbumCoverPagerAdapter;
import com.poupa.vinylmusicplayer.adapter.LyricsLineAdapter;
import com.poupa.vinylmusicplayer.databinding.FragmentPlayerAlbumCoverBinding;
import com.poupa.vinylmusicplayer.helper.MusicPlayerRemote;
import com.poupa.vinylmusicplayer.helper.MusicProgressViewUpdateHelper;
import com.poupa.vinylmusicplayer.misc.SimpleAnimatorListener;
import com.poupa.vinylmusicplayer.model.Song;
import com.poupa.vinylmusicplayer.model.lyrics.AbsSynchronizedLyrics;
import com.poupa.vinylmusicplayer.model.lyrics.Lyrics;
import com.poupa.vinylmusicplayer.provider.VinylExtrasStore;
import com.poupa.vinylmusicplayer.ui.fragments.AbsMusicServiceFragment;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;
import com.poupa.vinylmusicplayer.util.SafeToast;
import com.poupa.vinylmusicplayer.util.ViewUtil;
import com.poupa.vinylmusicplayer.views.VinylDiscView;

import java.util.ArrayList;
import java.util.List;

/**
 * @author Karim Abou Zeid (kabouzeid)
 */
public class PlayerAlbumCoverFragment extends AbsMusicServiceFragment implements ViewPager.OnPageChangeListener, MusicProgressViewUpdateHelper.Callback {

    public static final long VISIBILITY_ANIM_DURATION = 300L;
    private static final long AUTO_SCROLL_PAUSE_MS = 3000L;

    ViewPager viewPager;
    ImageView favoriteIcon;

    FrameLayout lyricsLayout;
    TextView lyricsLine1;
    TextView lyricsLine2;

    View vinylBackdrop;
    VinylDiscView vinylDiscView;
    TextView audioQualityBadge;

    LinearLayout fullScreenLyricsContainer;
    RecyclerView fullScreenLyricsRecycler;
    View fullScreenLyricsEmpty;
    TextView offsetMinusView;
    TextView offsetValueView;
    TextView offsetPlusView;

    private LyricsLineAdapter lyricsLineAdapter;
    private LinearLayoutManager lyricsLayoutManager;
    private boolean fullScreenLyricsVisible = false;
    private boolean vinylMode = false;
    private boolean playerVisible = true;
    private int currentLyricsOffsetMs = 0;
    private long userScrollingUntilMs = 0L;
    private int lastSyncedIndex = -1;

    Callbacks callbacks;
    int currentPosition;

    private Lyrics lyrics;
    private MusicProgressViewUpdateHelper progressViewUpdateHelper;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        FragmentPlayerAlbumCoverBinding binding = FragmentPlayerAlbumCoverBinding.inflate(inflater, container, false);
        viewPager = binding.playerAlbumCoverViewpager;
        favoriteIcon = binding.playerFavoriteIcon;
        lyricsLayout = binding.playerLyrics;
        lyricsLine1 = binding.playerLyricsLine1;
        lyricsLine2 = binding.playerLyricsLine2;

        vinylBackdrop = binding.vinylBackdrop;
        vinylDiscView = binding.vinylDiscView;
        audioQualityBadge = binding.playerAudioQualityBadge;

        fullScreenLyricsContainer = binding.playerFullscreenLyricsContainer;
        fullScreenLyricsRecycler = binding.fullscreenLyricsRecycler;
        fullScreenLyricsEmpty = binding.fullscreenLyricsEmpty;
        offsetMinusView = binding.lyricsOffsetMinus;
        offsetValueView = binding.lyricsOffsetValue;
        offsetPlusView = binding.lyricsOffsetPlus;

        binding.fullscreenLyricsEmptyImport.setOnClickListener(v -> {
            if (callbacks != null) callbacks.onRequestImportLyrics();
        });
        binding.lyricsImportButton.setOnClickListener(v -> {
            if (callbacks != null) callbacks.onRequestImportLyrics();
        });
        binding.lyricsCloseButton.setOnClickListener(v -> hideFullScreenLyrics());
        binding.lyricsSizeMinus.setOnClickListener(v -> adjustLyricsFontSize(-2));
        binding.lyricsSizePlus.setOnClickListener(v -> adjustLyricsFontSize(2));
        offsetMinusView.setOnClickListener(v -> adjustLyricsOffset(-500));
        offsetPlusView.setOnClickListener(v -> adjustLyricsOffset(500));
        offsetValueView.setOnClickListener(v -> resetLyricsOffset());
        offsetValueView.setOnLongClickListener(v -> {
            SafeToast.show(getContext(), R.string.lyrics_offset_reset_hint);
            return true;
        });

        lyricsLayoutManager = new LinearLayoutManager(getContext());
        lyricsLineAdapter = new LyricsLineAdapter(timeMs -> {
            final int target = Math.max(0, timeMs - currentLyricsOffsetMs);
            MusicPlayerRemote.seekTo(target);
        });
        lyricsLineAdapter.setFontSizeSp(PreferenceUtil.getInstance().getLyricsFontSizeSp());
        fullScreenLyricsRecycler.setLayoutManager(lyricsLayoutManager);
        fullScreenLyricsRecycler.setAdapter(lyricsLineAdapter);
        fullScreenLyricsRecycler.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    userScrollingUntilMs = SystemClock.uptimeMillis() + AUTO_SCROLL_PAUSE_MS;
                }
            }
        });

        vinylMode = PreferenceUtil.getInstance().getNowPlayingScreen() == NowPlayingScreen.VINYL;
        if (vinylMode) {
            vinylBackdrop.setVisibility(View.VISIBLE);
            vinylDiscView.setVisibility(View.VISIBLE);
            vinylDiscView.setShowTonearm(PreferenceUtil.getInstance().showVinylTonearm());
            viewPager.setAlpha(0f);
        }

        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewPager.addOnPageChangeListener(this);
        viewPager.setOnTouchListener(new View.OnTouchListener() {
            final GestureDetector gestureDetector = new GestureDetector(getActivity(), new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onSingleTapConfirmed(MotionEvent e) {
                    if (lyrics != null || vinylMode) {
                        toggleFullScreenLyrics();
                        return true;
                    }
                    if (callbacks != null) {
                        callbacks.onToolbarToggled();
                        return true;
                    }
                    return super.onSingleTapConfirmed(e);
                }
            });

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                return gestureDetector.onTouchEvent(event);
            }
        });
        progressViewUpdateHelper = new MusicProgressViewUpdateHelper(this, 300, 1000);
        progressViewUpdateHelper.start();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (vinylMode && vinylDiscView != null) {
            vinylDiscView.setShowTonearm(PreferenceUtil.getInstance().showVinylTonearm());
            updateVinylPlaybackState(false);
        }
        if (audioQualityBadge != null && !PreferenceUtil.getInstance().showAudioQualityBadge()) {
            audioQualityBadge.setVisibility(View.GONE);
        }
    }

    @Override
    public void onPause() {
        if (vinylDiscView != null) {
            vinylDiscView.pauseAnimationForHidden();
        }
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (viewPager != null) {
            viewPager.removeOnPageChangeListener(this);
        }
        if (progressViewUpdateHelper != null) {
            progressViewUpdateHelper.stop();
        }
    }

    @Override
    public void onServiceConnected() {
        updatePlayingQueue();
        updateVinylSong();
        updateVinylPlaybackState(false);
    }

    @Override
    public void onPlayingMetaChanged() {
        if (viewPager != null) {
            viewPager.setCurrentItem(MusicPlayerRemote.getPosition());
        }
        updateVinylSong();
        reloadLyricsOffset();
        lastSyncedIndex = -1;
    }

    @Override
    public void onPlayStateChanged() {
        updateVinylPlaybackState(true);
    }

    @Override
    public void onQueueChanged() {
        updatePlayingQueue();
        updateVinylSong();
    }

    public void onPlayerShown() {
        playerVisible = true;
        updateVinylPlaybackState(false);
    }

    public void onPlayerHidden() {
        playerVisible = false;
        if (vinylDiscView != null) {
            vinylDiscView.pauseAnimationForHidden();
        }
    }

    private void updateVinylSong() {
        if (vinylMode && vinylDiscView != null) {
            vinylDiscView.setSong(MusicPlayerRemote.getCurrentSong());
        }
    }

    private void updateVinylPlaybackState(final boolean animateTonearm) {
        if (!vinylMode || vinylDiscView == null) return;
        final boolean shouldSpin = playerVisible && !fullScreenLyricsVisible && MusicPlayerRemote.isPlaying();
        vinylDiscView.setPlaying(shouldSpin, animateTonearm);
    }

    private void updatePlayingQueue() {
        if (viewPager == null) return;
        viewPager.setAdapter(new AlbumCoverPagerAdapter(getParentFragmentManager(), MusicPlayerRemote.getPlayingQueue()));
        viewPager.setCurrentItem(MusicPlayerRemote.getPosition());
        onPageSelected(MusicPlayerRemote.getPosition());
    }

    @Override
    public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
    }

    @Override
    public void onPageSelected(int position) {
        currentPosition = position;
        if (viewPager.getAdapter() instanceof AlbumCoverPagerAdapter) {
            ((AlbumCoverPagerAdapter) viewPager.getAdapter()).receiveColor(colorReceiver, position);
        }
        if (position != MusicPlayerRemote.getPosition()) {
            if (!MusicPlayerRemote.getPlayingQueue().isEmpty()) {
                MusicPlayerRemote.playSongAt(position, true);
            }
        }
        updateVinylSong();
    }

    private final AlbumCoverPagerAdapter.AlbumCoverFragment.ColorReceiver colorReceiver = new AlbumCoverPagerAdapter.AlbumCoverFragment.ColorReceiver() {
        @Override
        public void onColorReady(int color, int requestCode) {
            if (currentPosition == requestCode) {
                notifyColorChange(color);
            }
        }
    };

    @Override
    public void onPageScrollStateChanged(int state) {
    }

    public void showHeartAnimation() {
        if (favoriteIcon == null) return;
        favoriteIcon.clearAnimation();

        favoriteIcon.setAlpha(0f);
        favoriteIcon.setScaleX(0f);
        favoriteIcon.setScaleY(0f);
        favoriteIcon.setVisibility(View.VISIBLE);
        favoriteIcon.setPivotX(favoriteIcon.getWidth() / 2.0f);
        favoriteIcon.setPivotY(favoriteIcon.getHeight() / 2.0f);

        favoriteIcon.animate()
                .setDuration(ViewUtil.VINYL_MUSIC_PLAYER_ANIM_TIME / 2)
                .setInterpolator(new DecelerateInterpolator())
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setListener(new SimpleAnimatorListener() {
                    @Override
                    public void onAnimationCancel(Animator animation) {
                        if (favoriteIcon != null) {
                            favoriteIcon.setVisibility(View.INVISIBLE);
                        }
                    }
                })
                .withEndAction(() -> {
                    if (favoriteIcon == null) return;
                    favoriteIcon.animate()
                            .setDuration(ViewUtil.VINYL_MUSIC_PLAYER_ANIM_TIME / 2)
                            .setInterpolator(new AccelerateInterpolator())
                            .scaleX(0f)
                            .scaleY(0f)
                            .alpha(0f)
                            .start();
                })
                .start();
    }

    public void setAudioQualityBadge(@Nullable final String text) {
        if (audioQualityBadge == null) return;
        if (PreferenceUtil.getInstance().showAudioQualityBadge() && !TextUtils.isEmpty(text)) {
            audioQualityBadge.setText(text);
            audioQualityBadge.setVisibility(fullScreenLyricsVisible ? View.GONE : View.VISIBLE);
        } else {
            audioQualityBadge.setText(null);
            audioQualityBadge.setVisibility(View.GONE);
        }
    }

    public boolean isFullScreenLyricsVisible() {
        return fullScreenLyricsVisible;
    }

    public void toggleFullScreenLyrics() {
        if (fullScreenLyricsVisible) {
            hideFullScreenLyrics();
        } else {
            showFullScreenLyrics();
        }
    }

    public void showFullScreenLyrics() {
        if (fullScreenLyricsContainer == null) return;
        fullScreenLyricsVisible = true;
        reloadLyricsOffset();
        populateFullScreenLyrics();
        fullScreenLyricsContainer.setVisibility(View.VISIBLE);
        fullScreenLyricsContainer.setAlpha(0f);
        fullScreenLyricsContainer.animate().alpha(1f).setDuration(200L).start();
        if (audioQualityBadge != null) {
            audioQualityBadge.setVisibility(View.GONE);
        }
        hideLyricsLayout();
        updateVinylPlaybackState(false);
    }

    public void hideFullScreenLyrics() {
        if (fullScreenLyricsContainer == null || !fullScreenLyricsVisible) return;
        fullScreenLyricsVisible = false;
        fullScreenLyricsContainer.animate().alpha(0f).setDuration(180L).withEndAction(() -> {
            if (fullScreenLyricsContainer != null && !fullScreenLyricsVisible) {
                fullScreenLyricsContainer.setVisibility(View.GONE);
            }
        }).start();
        if (audioQualityBadge != null && PreferenceUtil.getInstance().showAudioQualityBadge()
                && !TextUtils.isEmpty(audioQualityBadge.getText())) {
            audioQualityBadge.setVisibility(View.VISIBLE);
        }
        updateVinylPlaybackState(false);
    }

    private void reloadLyricsOffset() {
        final Context context = getContext();
        final Song song = MusicPlayerRemote.getCurrentSong();
        if (context == null || song.equals(Song.EMPTY_SONG) || TextUtils.isEmpty(song.data)) {
            currentLyricsOffsetMs = 0;
        } else {
            final VinylExtrasStore.LyricsMeta meta = VinylExtrasStore.getInstance(context).getLyricsMeta(song.data);
            currentLyricsOffsetMs = meta != null ? meta.offsetMs : 0;
        }
        updateOffsetLabel();
    }

    private void adjustLyricsOffset(final int deltaMs) {
        final Context context = getContext();
        final Song song = MusicPlayerRemote.getCurrentSong();
        currentLyricsOffsetMs = Math.max(-30_000, Math.min(30_000, currentLyricsOffsetMs + deltaMs));
        if (context != null && !song.equals(Song.EMPTY_SONG) && !TextUtils.isEmpty(song.data)) {
            VinylExtrasStore.getInstance(context).setLyricsOffset(song.data, currentLyricsOffsetMs);
        }
        updateOffsetLabel();
        lastSyncedIndex = -1;
    }

    private void resetLyricsOffset() {
        final Context context = getContext();
        final Song song = MusicPlayerRemote.getCurrentSong();
        currentLyricsOffsetMs = 0;
        if (context != null && !song.equals(Song.EMPTY_SONG) && !TextUtils.isEmpty(song.data)) {
            VinylExtrasStore.getInstance(context).setLyricsOffset(song.data, 0);
        }
        updateOffsetLabel();
        lastSyncedIndex = -1;
    }

    private void updateOffsetLabel() {
        if (offsetValueView != null && isAdded()) {
            offsetValueView.setText(getString(R.string.lyrics_offset_label, currentLyricsOffsetMs / 1000f));
        }
    }

    private void adjustLyricsFontSize(final int deltaSp) {
        final int next = Math.max(14, Math.min(24, PreferenceUtil.getInstance().getLyricsFontSizeSp() + deltaSp));
        PreferenceUtil.getInstance().setLyricsFontSizeSp(next);
        if (lyricsLineAdapter != null) {
            lyricsLineAdapter.setFontSizeSp(next);
        }
    }

    private void populateFullScreenLyrics() {
        if (lyricsLineAdapter == null || fullScreenLyricsRecycler == null || fullScreenLyricsEmpty == null) {
            return;
        }
        final List<LyricsLineAdapter.LineItem> items = new ArrayList<>();
        final boolean isSync = lyrics instanceof AbsSynchronizedLyrics && lyrics.isValid();
        if (isSync) {
            final AbsSynchronizedLyrics sync = (AbsSynchronizedLyrics) lyrics;
            for (int i = 0; i < sync.getLineCount(); i++) {
                final String text = sync.getLineText(i);
                if (!TextUtils.isEmpty(text)) {
                    items.add(new LyricsLineAdapter.LineItem(sync.getLineTime(i), text));
                }
            }
        } else if (lyrics != null) {
            final String plain = lyrics.getText();
            if (!TextUtils.isEmpty(plain)) {
                for (final String line : plain.split("\r?\n")) {
                    items.add(new LyricsLineAdapter.LineItem(-1, line));
                }
            }
        }

        final boolean showOffset = isSync;
        if (offsetMinusView != null) offsetMinusView.setVisibility(showOffset ? View.VISIBLE : View.GONE);
        if (offsetValueView != null) offsetValueView.setVisibility(showOffset ? View.VISIBLE : View.GONE);
        if (offsetPlusView != null) offsetPlusView.setVisibility(showOffset ? View.VISIBLE : View.GONE);

        if (items.isEmpty()) {
            fullScreenLyricsRecycler.setVisibility(View.GONE);
            fullScreenLyricsEmpty.setVisibility(View.VISIBLE);
        } else {
            fullScreenLyricsRecycler.setVisibility(View.VISIBLE);
            fullScreenLyricsEmpty.setVisibility(View.GONE);
            lyricsLineAdapter.setLines(items, isSync);
            lastSyncedIndex = -1;
        }
    }

    private boolean isLyricsLayoutVisible() {
        return !fullScreenLyricsVisible
                && lyrics != null
                && lyrics.isSynchronized()
                && lyrics.isValid()
                && PreferenceUtil.getInstance().synchronizedLyricsShow();
    }

    private boolean isLyricsLayoutBound() {
        return lyricsLayout != null && lyricsLine1 != null && lyricsLine2 != null;
    }

    private void hideLyricsLayout() {
        if (!isLyricsLayoutBound()) return;
        lyricsLayout.animate().alpha(0f).setDuration(PlayerAlbumCoverFragment.VISIBILITY_ANIM_DURATION).withEndAction(() -> {
            if (!isLyricsLayoutBound()) return;
            lyricsLayout.setVisibility(View.GONE);
            lyricsLine1.setText(null);
            lyricsLine2.setText(null);
        });
    }

    public void setLyrics(Lyrics l) {
        lyrics = l;
        reloadLyricsOffset();
        if (fullScreenLyricsVisible) {
            populateFullScreenLyrics();
        }

        if (!isLyricsLayoutBound()) return;

        if (!isLyricsLayoutVisible()) {
            hideLyricsLayout();
            return;
        }

        lyricsLine1.setText(null);
        lyricsLine2.setText(null);

        lyricsLayout.setVisibility(View.VISIBLE);
        lyricsLayout.animate().alpha(1f).setDuration(PlayerAlbumCoverFragment.VISIBILITY_ANIM_DURATION);
    }

    void notifyColorChange(int color) {
        if (vinylMode && vinylBackdrop != null) {
            final int darkTop = ColorUtils.blendARGB(color, Color.BLACK, 0.55f);
            final int darkBottom = ColorUtils.blendARGB(color, Color.BLACK, 0.85f);
            vinylBackdrop.setBackground(new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{darkTop, darkBottom}));
        }
        if (callbacks != null) callbacks.onColorChanged(color);
    }

    public void setCallbacks(Callbacks listener) {
        callbacks = listener;
    }

    @Override
    public void onUpdateProgressViews(int progress, int total) {
        if (fullScreenLyricsVisible) {
            if (lyrics instanceof AbsSynchronizedLyrics && lyrics.isValid() && lyricsLineAdapter != null && lyricsLayoutManager != null) {
                final AbsSynchronizedLyrics synchronizedLyrics = (AbsSynchronizedLyrics) lyrics;
                final int idx = synchronizedLyrics.findLineIndex(progress, currentLyricsOffsetMs);
                if (idx >= 0 && idx != lastSyncedIndex && idx < lyricsLineAdapter.getItemCount()) {
                    lastSyncedIndex = idx;
                    lyricsLineAdapter.setCurrentIndex(idx);
                    if (SystemClock.uptimeMillis() > userScrollingUntilMs) {
                        final int offsetPx = fullScreenLyricsRecycler.getHeight() / 3;
                        lyricsLayoutManager.scrollToPositionWithOffset(idx, offsetPx);
                    }
                }
            }
            return;
        }

        if (!isLyricsLayoutBound()) return;

        if (!isLyricsLayoutVisible()) {
            hideLyricsLayout();
            return;
        }

        if (!(lyrics instanceof AbsSynchronizedLyrics)) return;
        AbsSynchronizedLyrics synchronizedLyrics = (AbsSynchronizedLyrics) lyrics;

        lyricsLayout.setVisibility(View.VISIBLE);
        lyricsLayout.setAlpha(1f);

        String oldLine = lyricsLine2.getText().toString();
        String line = synchronizedLyrics.getLine(progress, currentLyricsOffsetMs);
        if (line == null) {
            line = "";
        }

        if (!oldLine.equals(line) || oldLine.isEmpty()) {
            lyricsLine1.setText(oldLine);
            lyricsLine2.setText(line);

            lyricsLine1.setVisibility(View.VISIBLE);
            lyricsLine2.setVisibility(View.VISIBLE);

            lyricsLine2.measure(View.MeasureSpec.makeMeasureSpec(lyricsLine2.getMeasuredWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
            int h = lyricsLine2.getMeasuredHeight();

            lyricsLine1.setAlpha(1f);
            lyricsLine1.setTranslationY(0f);
            lyricsLine1.animate().alpha(0f).translationY(-h).setDuration(PlayerAlbumCoverFragment.VISIBILITY_ANIM_DURATION);

            lyricsLine2.setAlpha(0f);
            lyricsLine2.setTranslationY(h);
            lyricsLine2.animate().alpha(1f).translationY(0f).setDuration(PlayerAlbumCoverFragment.VISIBILITY_ANIM_DURATION);
        }
    }

    public interface Callbacks {
        void onColorChanged(int color);

        void onToolbarToggled();

        void onRequestImportLyrics();
    }
}
