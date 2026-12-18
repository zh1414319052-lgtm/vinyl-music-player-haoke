package com.poupa.vinylmusicplayer.service;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.audiofx.AudioEffect;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.provider.MediaStore;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.util.Predicate;
import androidx.media.MediaBrowserServiceCompat;

import com.poupa.vinylmusicplayer.App;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.appwidgets.AppWidgetBig;
import com.poupa.vinylmusicplayer.appwidgets.AppWidgetCard;
import com.poupa.vinylmusicplayer.appwidgets.AppWidgetClassic;
import com.poupa.vinylmusicplayer.appwidgets.AppWidgetSmall;
import com.poupa.vinylmusicplayer.discog.Discography;
import com.poupa.vinylmusicplayer.discog.tagging.MultiValuesTagUtil;
import com.poupa.vinylmusicplayer.glide.audiocover.SongCover;
import com.poupa.vinylmusicplayer.glide.audiocover.SongCoverFetcher;
import com.poupa.vinylmusicplayer.helper.PendingIntentCompat;
import com.poupa.vinylmusicplayer.helper.WeakMethodReference;
import com.poupa.vinylmusicplayer.misc.queue.IndexedSong;
import com.poupa.vinylmusicplayer.misc.queue.StaticPlayingQueue;
import com.poupa.vinylmusicplayer.model.Album;
import com.poupa.vinylmusicplayer.model.Playlist;
import com.poupa.vinylmusicplayer.model.Song;
import com.poupa.vinylmusicplayer.provider.HistoryStore;
import com.poupa.vinylmusicplayer.provider.MusicPlaybackQueueStore;
import com.poupa.vinylmusicplayer.provider.SongPlayCountStore;
import com.poupa.vinylmusicplayer.provider.VinylExtrasStore;
import com.poupa.vinylmusicplayer.service.notification.CrashNotification;
import com.poupa.vinylmusicplayer.service.notification.IdleNotification;
import com.poupa.vinylmusicplayer.service.notification.PlayingNotification;
import com.poupa.vinylmusicplayer.service.notification.PlayingNotificationImplApi19;
import com.poupa.vinylmusicplayer.service.notification.PlayingNotificationImplApi24;
import com.poupa.vinylmusicplayer.service.playback.Playback;
import com.poupa.vinylmusicplayer.util.AppLocaleHelper;
import com.poupa.vinylmusicplayer.util.MusicUtil;
import com.poupa.vinylmusicplayer.util.OopsHandler;
import com.poupa.vinylmusicplayer.util.PackageValidator;
import com.poupa.vinylmusicplayer.util.PlaylistsUtil;
import com.poupa.vinylmusicplayer.util.PrefKey;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;
import com.poupa.vinylmusicplayer.util.SafeToast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;

/**
 * @author Karim Abou Zeid (kabouzeid), Andrew Neal
 */
public class MusicService extends MediaBrowserServiceCompat implements SharedPreferences.OnSharedPreferenceChangeListener, Playback.PlaybackCallbacks {

    public static final String TAG = MusicService.class.getSimpleName();

    static final String VINYL_MUSIC_PLAYER_PACKAGE_NAME = "com.poupa.vinylmusicplayer";
    private static final String MUSIC_PACKAGE_NAME = "com.android.music";

    public static final String ACTION_TOGGLE_PAUSE = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".togglepause";
    static final String ACTION_PLAY = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".play";
    public static final String ACTION_PLAY_PLAYLIST = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".play.playlist";
    static final String ACTION_PAUSE = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".pause";
    static final String ACTION_STOP = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".stop";
    public static final String ACTION_SKIP = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".skip";
    public static final String ACTION_REWIND = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".rewind";
    public static final String ACTION_QUIT = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".quitservice";
    public static final String ACTION_FADE_QUIT = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".fadequitservice";
    public static final String ACTION_PENDING_QUIT = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".pendingquitservice";
    public static final String INTENT_EXTRA_PLAYLIST = VINYL_MUSIC_PLAYER_PACKAGE_NAME + "intentextra.playlist";
    public static final String INTENT_EXTRA_SHUFFLE_MODE = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".intentextra.shufflemode";

    public static final String APP_WIDGET_UPDATE = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".appwidgetupdate";
    public static final String EXTRA_APP_WIDGET_NAME = VINYL_MUSIC_PLAYER_PACKAGE_NAME + "app_widget_name";

    // Do not change these three strings as it will break support with other apps (e.g. last.fm scrobbling)
    public static final String META_CHANGED = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".metachanged";
    public static final String QUEUE_CHANGED = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".queuechanged";
    public static final String PLAY_STATE_CHANGED = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".playstatechanged";

    public static final String FAVORITE_STATE_CHANGED = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".favoritestatechanged";

    public static final String REPEAT_MODE_CHANGED = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".repeatmodechanged";
    public static final String SHUFFLE_MODE_CHANGED = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".shufflemodechanged";
    public static final String MEDIA_STORE_CHANGED = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".mediastorechanged";

    static final String CYCLE_REPEAT = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".cyclerepeat";
    static final String TOGGLE_SHUFFLE = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".toggleshuffle";
    public static final String TOGGLE_FAVORITE = VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".togglefavorite";

    private static final String SAVED_POSITION = PrefKey.nonExportableKey("POSITION");
    private static final String SAVED_POSITION_IN_TRACK = PrefKey.nonExportableKey("POSITION_IN_TRACK");
    private static final String SAVED_SHUFFLE_MODE = PrefKey.exportableKey("SHUFFLE_MODE");
    private static final String SAVED_REPEAT_MODE = PrefKey.exportableKey("REPEAT_MODE");

    static final int RELEASE_WAKELOCK = 0;
    static final int TRACK_ENDED = 1;
    static final int TRACK_WENT_TO_NEXT = 2;
    static final int PLAY_SONG = 3;
    static final int PREPARE_NEXT = 4;
    static final int SET_POSITION = 5;
    static final int FOCUS_CHANGE = 6;
    static final int DUCK = 7;
    static final int UNDUCK = 8;
    static final int SLEEP_FADE_TICK = 9;
    static final int PLAYBACK_MONITOR_TICK = 10;

    private static final long SLEEP_FADE_INTERVAL_MS = 100L;
    private static final float SLEEP_FADE_STEP = 1.0f / 150.0f; // ~15 seconds
    private static final long PLAYBACK_MONITOR_INTERVAL_MS = 250L;
    private static final long HEADSET_CONNECT_GRACE_MS = 2000L;
    private static final int BOOKMARK_MARGIN_MS = 5000;

    private float sleepFadeFactor = 1.0f;
    private boolean sleepFadeActive = false;
    private long serviceCreateElapsedMs = 0L;
    private boolean restoringPositionFlag = false;

    private long abSongId = -1L;
    private int abPointA = -1;
    private int abPointB = -1;

    @Nullable
    private Object audioDeviceCallback; // AudioDeviceCallback on API 23+
    private boolean headsetPlugReceiverRegistered = false;
    private final BroadcastReceiver headsetPlugReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context context, final Intent intent) {
            if (isInitialStickyBroadcast()) {
                return;
            }
            if (Intent.ACTION_HEADSET_PLUG.equals(intent.getAction()) && intent.getIntExtra("state", 0) == 1) {
                onHeadsetConnected();
            }
        }
    };

    public static final int RANDOM_START_POSITION_ON_SHUFFLE = StaticPlayingQueue.INVALID_POSITION;
    public static final int SHUFFLE_MODE_NONE = StaticPlayingQueue.SHUFFLE_MODE_NONE;
    public static final int SHUFFLE_MODE_SHUFFLE = StaticPlayingQueue.SHUFFLE_MODE_SHUFFLE;

    public static final int REPEAT_MODE_NONE = StaticPlayingQueue.REPEAT_MODE_NONE;
    public static final int REPEAT_MODE_ALL = StaticPlayingQueue.REPEAT_MODE_ALL;
    public static final int REPEAT_MODE_THIS = StaticPlayingQueue.REPEAT_MODE_THIS;

    private static final int SKIP_THRESHOLD_MS = 5000;

    @RequiresApi(Build.VERSION_CODES.O)
    static AudioAttributes PLAYBACK_ATTRIBUTE;

    private final IBinder musicBind = new MusicBinder();

    public boolean pendingQuit = false;

    final AppWidgetBig appWidgetBig = AppWidgetBig.getInstance();
    final AppWidgetClassic appWidgetClassic = AppWidgetClassic.getInstance();
    final AppWidgetSmall appWidgetSmall = AppWidgetSmall.getInstance();
    final AppWidgetCard appWidgetCard = AppWidgetCard.getInstance();

    private StaticPlayingQueue playingQueue = new StaticPlayingQueue();

    private boolean queuesRestored;
    private boolean pausedByTransientLossOfFocus;

    private PlayingNotification playingNotification;
    private IdleNotification idleNotification;
    private CrashNotification crashNotification;

    private AudioManager audioManager;
    MediaSessionCompat mediaSession;
    private PowerManager.WakeLock wakeLock;

    @Nullable private Playback playback;
    PlaybackHandler playbackHandler;
    HandlerThread playbackHandlerThread;
    private final AudioManager.OnAudioFocusChangeListener audioFocusListener = new AudioManager.OnAudioFocusChangeListener() {
        @Override
        public void onAudioFocusChange(final int focusChange) {
            synchronized (MusicService.this) {
                if (playbackHandlerThread.isAlive()) {
                    playbackHandler.obtainMessage(FOCUS_CHANGE, focusChange, 0).sendToTarget();
                }
            }
        }
    };
    @RequiresApi(Build.VERSION_CODES.O)
    private AudioFocusRequest focusRequest;

    private QueueSaveHandler queueSaveHandler;
    private HandlerThread queueSaveHandlerThread;

    private final SongPlayCountHelper songPlayCountHelper = new SongPlayCountHelper();
    private ThrottledSeekHandler throttledSeekHandler;
    private boolean becomingNoisyReceiverRegistered;
    private final IntentFilter becomingNoisyReceiverIntentFilter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
    private final BroadcastReceiver becomingNoisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, @NonNull Intent intent) {
            if (intent.getAction().equals(AudioManager.ACTION_AUDIO_BECOMING_NOISY)) {
                pause();
            }
        }
    };
    private ContentObserver mediaStoreObserver;
    private boolean notHandledMetaChangedForCurrentTrack;

    private final WeakMethodReference<MusicService> onDiscographyChanged = new WeakMethodReference<>(this, MusicService::onDiscographyChanged);

    private Handler uiThreadHandler;

    private PackageValidator mPackageValidator;
    private BrowsableMusicProvider mBrowsableMusicProvider;

    private static String getTrackUri(@NonNull Song song) {
        return MusicUtil.getSongFileUri(song.id).toString();
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLocaleHelper.wrapContext(base));
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        AppLocaleHelper.applyToApplication(this);
        final App app = App.getInstance();
        if (app != null) {
            app.refreshLocalizedStaticStrings();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        AppLocaleHelper.applyToApplication(this);
        serviceCreateElapsedMs = SystemClock.elapsedRealtime();

        final PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, getClass().getName());
        wakeLock.setReferenceCounted(false);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PLAYBACK_ATTRIBUTE = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(PLAYBACK_ATTRIBUTE)
                    .setOnAudioFocusChangeListener(audioFocusListener)
                    .build();
        }
        synchronized (this) {
            playbackHandlerThread = new HandlerThread("PlaybackHandler");
            playbackHandlerThread.start();
            playbackHandler = new PlaybackHandler(this, playbackHandlerThread.getLooper());

            playback = new MultiPlayer(this);
            playback.setCallbacks(this);
            playback.setAudioBalance(PreferenceUtil.getInstance().getAudioBalance());
            playback.setPlaybackSpeed(PreferenceUtil.getInstance().getPlaybackSpeed());
            if (PreferenceUtil.getInstance().useBuiltinEqualizer() || PreferenceUtil.getInstance().isEqEnabled()) {
                AudioEffectsManager.getInstance().attachToSession(playback.getAudioSessionId());
            }
        }

        setupMediaSession();

        // queue saving needs to run on a separate thread so that it doesn't block the playback handler events
        queueSaveHandlerThread = new HandlerThread("QueueSaveHandler", Process.THREAD_PRIORITY_BACKGROUND);
        queueSaveHandlerThread.start();
        queueSaveHandler = new QueueSaveHandler(this, queueSaveHandlerThread.getLooper());

        uiThreadHandler = new Handler();

        registerReceiver(widgetIntentReceiver, new IntentFilter(APP_WIDGET_UPDATE));
        registerReceiver(updateFavoriteReceiver, new IntentFilter(FAVORITE_STATE_CHANGED));

        initNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Android O+ requires a foreground service to post a notification asap
            updateNotification();
        }
        mediaStoreObserver = new MediaStoreObserver(this, playbackHandler);
        throttledSeekHandler = new ThrottledSeekHandler(this, playbackHandler);
        getContentResolver().registerContentObserver(
                MediaStore.Audio.Media.INTERNAL_CONTENT_URI, true, mediaStoreObserver);
        getContentResolver().registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, mediaStoreObserver);

        PreferenceUtil.getInstance().registerOnSharedPreferenceChangedListener(this);

        restoreState();

        mPackageValidator = new PackageValidator(this, R.xml.allowed_media_browser_callers);
        mBrowsableMusicProvider = new BrowsableMusicProvider(this);

        sendBroadcast(new Intent(VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".VINYL_MUSIC_PLAYER_MUSIC_SERVICE_CREATED"));

        Discography.getInstance().addChangedListener(onDiscographyChanged);
        mediaStoreObserver.onChange(true);
        registerHeadsetAutoPlayListener();
    }

    private AudioManager getAudioManager() {
        if (audioManager == null) {
            audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        }
        return audioManager;
    }

    private void setupMediaSession() {
        ComponentName mediaButtonReceiverComponentName = new ComponentName(this, MediaButtonIntentReceiver.class);

        Intent mediaButtonIntent = new Intent(Intent.ACTION_MEDIA_BUTTON);
        mediaButtonIntent.setComponent(mediaButtonReceiverComponentName);

        PendingIntent mediaButtonReceiverPendingIntent = PendingIntentCompat.getBroadcast(this, 0, mediaButtonIntent, 0);

        MediaSessionCallback mMediaSessionCallback = new MediaSessionCallback(this);
        mediaSession = new MediaSessionCompat(this, "VinylMusicPlayer", mediaButtonReceiverComponentName, mediaButtonReceiverPendingIntent);
        mediaSession.setCallback(mMediaSessionCallback);
        mediaSession.setActive(true);
        mediaSession.setMediaButtonReceiver(mediaButtonReceiverPendingIntent);
        setSessionToken(mediaSession.getSessionToken());
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        if (intent != null) {
            if (intent.getAction() != null) {
                // Just in case the async queue restore has not been excuted yet
                synchronized (this) {
                    if (!queuesRestored) {
                        restoreQueuesAndPosition();
                        queuesRestored = true;
                    }
                }

                String action = intent.getAction();
                switch (action) {
                    case ACTION_TOGGLE_PAUSE:
                        if (isPlaying()) {
                            pause();
                        } else {
                            play();
                        }
                        break;
                    case ACTION_PAUSE:
                        pause();
                        break;
                    case ACTION_PLAY:
                        play();
                        break;
                    case ACTION_PLAY_PLAYLIST:
                        Playlist playlist = intent.getParcelableExtra(INTENT_EXTRA_PLAYLIST);
                        if (playlist != null) {
                            List<? extends Song> playlistSongs = playlist.getSongs(this);
                            if (!playlistSongs.isEmpty()) {
                                synchronized (this) {
                                    int shuffleMode = intent.getIntExtra(INTENT_EXTRA_SHUFFLE_MODE, playingQueue.getShuffleMode());
                                    openQueue(playlistSongs, RANDOM_START_POSITION_ON_SHUFFLE, true, shuffleMode);
                                }
                            } else {
                                SafeToast.show(this, R.string.playlist_is_empty);
                            }
                        } else {
                            SafeToast.show(this, R.string.playlist_is_empty);
                        }
                        break;
                    case ACTION_REWIND:
                        back(true);
                        break;
                    case ACTION_SKIP:
                        playNextSong(true);
                        break;
                    case TOGGLE_FAVORITE:
                        MusicUtil.toggleFavorite(this, getCurrentSong());
                        break;
                    case ACTION_STOP:
                    case ACTION_QUIT:
                        cancelSleepFade();
                        pendingQuit = false;
                        quit();
                        break;
                    case ACTION_FADE_QUIT:
                        startSleepFade();
                        break;
                    case ACTION_PENDING_QUIT:
                        cancelSleepFade();
                        pendingQuit = true;
                        if (PreferenceUtil.getInstance().gaplessPlayback()) {
                            synchronized (this) {
                                if (playback != null) {
                                    playback.setNextDataSource(null);
                                }
                            }
                        }
                        break;
                }
            }
        }

        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Discography.getInstance().removeChangedListener(onDiscographyChanged);
        unregisterHeadsetAutoPlayListener();
        cancelSleepFade();

        unregisterReceiver(widgetIntentReceiver);
        unregisterReceiver(updateFavoriteReceiver);

        synchronized (this) {
            if (becomingNoisyReceiverRegistered) {
                unregisterReceiver(becomingNoisyReceiver);
                becomingNoisyReceiverRegistered = false;
            }
        }
        mediaSession.setActive(false);
        quit();
        releaseResources();
        getContentResolver().unregisterContentObserver(mediaStoreObserver);
        PreferenceUtil.getInstance().unregisterOnSharedPreferenceChangedListener(this);
        wakeLock.release();

        sendBroadcast(new Intent(VINYL_MUSIC_PLAYER_PACKAGE_NAME + ".VINYL_MUSIC_PLAYER_MUSIC_SERVICE_DESTROYED"));
    }

    @Override
    public IBinder onBind(Intent intent) {
        // For Android auto, need to call super, or onGetRoot won't be called.
        if (intent != null && "android.media.browse.MediaBrowserService".equals(intent.getAction())) {
            return super.onBind(intent);
        }

        return musicBind;
    }

    void saveQueuesImpl() {
        ArrayList<IndexedSong> queue;
        ArrayList<IndexedSong> originalQueue;
        synchronized (this) {
            // Get a copy of the queues
            queue = new ArrayList<>(playingQueue.getPlayingQueue());
            originalQueue = new ArrayList<>(playingQueue.getOriginalPlayingQueue());
        }
        MusicPlaybackQueueStore.getInstance(this).saveQueues(
                queue,
                originalQueue
        );
    }

    private void savePosition() {
        PreferenceManager.getDefaultSharedPreferences(this).edit().putInt(SAVED_POSITION, getPosition()).apply();
    }

    void savePositionInTrack() {
        PreferenceManager.getDefaultSharedPreferences(this).edit().putInt(SAVED_POSITION_IN_TRACK, getSongProgressMillis()).apply();
    }

    private void saveState() {
        saveQueues();
        savePosition();
        savePositionInTrack();
    }

    private void saveQueues() {
        queueSaveHandler.removeMessages(QueueSaveHandler.SAVE_QUEUES);
        queueSaveHandler.sendEmptyMessage(QueueSaveHandler.SAVE_QUEUES);
    }

    private void restoreState() {
        final int shuffleMode = PreferenceManager.getDefaultSharedPreferences(this).getInt(SAVED_SHUFFLE_MODE, 0);
        final int repeateMode = PreferenceManager.getDefaultSharedPreferences(this).getInt(SAVED_REPEAT_MODE, 0);

        synchronized (this) {
            playingQueue.restoreMode(shuffleMode, repeateMode);

            if (queueSaveHandlerThread.isAlive()) {
                queueSaveHandler.removeMessages(QueueSaveHandler.RESTORE_QUEUES);
                queueSaveHandler.sendEmptyMessage(QueueSaveHandler.RESTORE_QUEUES);
            }
        }

        handleAndSendChangeInternal(SHUFFLE_MODE_CHANGED);
        handleAndSendChangeInternal(REPEAT_MODE_CHANGED);
    }

    void restoreQueuesAndPosition() {
        synchronized (this) {
            try {
                // The current playback state
                final long savedSongId = getCurrentSong().id;

                // The saved state
                final MusicPlaybackQueueStore queueStore = MusicPlaybackQueueStore.getInstance(this);
                final ArrayList<IndexedSong> restoredQueue = queueStore.getSavedPlayingQueue();
                final ArrayList<IndexedSong> restoredOriginalQueue = queueStore.getSavedOriginalPlayingQueue();
                final int restoredPosition = PreferenceManager.getDefaultSharedPreferences(this)
                        .getInt(SAVED_POSITION, StaticPlayingQueue.INVALID_POSITION);
                final int restoredPositionInTrack = PreferenceManager.getDefaultSharedPreferences(this)
                        .getInt(SAVED_POSITION_IN_TRACK, -1);

                playingQueue = new StaticPlayingQueue(
                        restoredQueue,
                        restoredOriginalQueue,
                        restoredPosition,
                        playingQueue.getShuffleMode(),
                        playingQueue.getRepeatMode()
                );
                queuesRestored = true;

                // Before altering the player state, check that it is really necessary
                // ie. we are changing song in between
                // This prevents changing the player state, as it will stop the playback
                final long currentSongId = getCurrentSong().id;
                if (currentSongId != savedSongId) {
                    restoringPositionFlag = true;
                    try {
                        if (openCurrent() && (restoredPositionInTrack > 0)) {
                            seek(restoredPositionInTrack);
                        }
                    } finally {
                        restoringPositionFlag = false;
                    }
                    notHandledMetaChangedForCurrentTrack = true;
                    sendChangeInternal(META_CHANGED);
                } // else just leave the playback with the current song

                prepareNext();
                sendChangeInternal(QUEUE_CHANGED);
            } catch (ArrayIndexOutOfBoundsException | IllegalArgumentException queueCopiesOutOfSync) {
                // fallback, when the copies of the restored queues are out of sync or the queues are corrupted
                OopsHandler.collectStackTrace(queueCopiesOutOfSync);
                SafeToast.show(this, R.string.failed_restore_playing_queue);

                final int shuffleMode = playingQueue.getShuffleMode();
                playingQueue = new StaticPlayingQueue();
                playingQueue.setShuffle(shuffleMode);
            }
        }
    }

    public void quit() {
        saveBookmarkIfNeeded(getCurrentSong(), getSongProgressMillis());
        cancelSleepFade();
        stopPlaybackMonitor();
        AudioEffectsManager.getInstance().release();
        pause();

        playingNotification.stop();
        idleNotification.stop();
        crashNotification.stop();
        stopForeground(true);

        closeAudioEffectSession();
        getAudioManager().abandonAudioFocus(audioFocusListener);
        stopSelf();
    }

    private void releaseResources() {
        queueSaveHandler.removeCallbacksAndMessages(null);
        queueSaveHandlerThread.quitSafely();

        synchronized (this) {
            playbackHandler.removeCallbacksAndMessages(null);
            playbackHandlerThread.quitSafely();

            playback.release();
            playback = null;
        }

        mediaSession.release();
    }

    public boolean isPlaying() {
        synchronized (this) {
            return (playback != null) && playback.isPlaying();
        }
    }

    public boolean isPlaying(@NonNull Song song) {
        synchronized (this) {
            if (!isPlaying()) {
                return false;
            }

            return getCurrentSong().isQuickEqual(song);
        }
    }

    public int getPosition() {
        synchronized (this) {
            return playingQueue.getCurrentPosition();
        }
    }

    public void playNextSong(boolean skippedLast) {
        synchronized (this) {
            playSongAt(playingQueue.getNextPosition(skippedLast), skippedLast);
        }
    }

    boolean openTrackAndPrepareNextAt(int position) {
        synchronized (this) {
            final Song previousSong = getCurrentSong();
            final int previousPos = getSongProgressMillis();
            if (!restoringPositionFlag) {
                saveBookmarkIfNeeded(previousSong, previousPos);
            }
            playingQueue.setCurrentPosition(position);
            boolean prepared = openCurrent();
            if (prepared) {
                if (!restoringPositionFlag) {
                    restoreBookmarkIfAvailable(getCurrentSong());
                }
                prepareNextImpl();
            }
            notifyChange(META_CHANGED);
            notHandledMetaChangedForCurrentTrack = false;
            return prepared;
        }
    }

    private boolean openCurrent() {
        synchronized (this) {
            try {
                return (playback != null) && playback.setDataSource(getTrackUri(getCurrentSong()));
            } catch (Exception e) {
                OopsHandler.collectStackTrace(e);
                return false;
            }
        }
    }

    private void prepareNext() {
        synchronized (this) {
            if (playbackHandlerThread.isAlive()) {
                playbackHandler.removeMessages(PREPARE_NEXT);
                playbackHandler.obtainMessage(PREPARE_NEXT).sendToTarget();
            }
        }
    }

    void prepareNextImpl() {
        synchronized (this) {
            try {
                int nextPosition = playingQueue.getNextPosition(false);
                if (getRepeatMode() == REPEAT_MODE_NONE && playingQueue.isLastTrack()) {
                    playback.setNextDataSource(null);
                } else {
                    playback.setNextDataSource(getTrackUri(getSongAt(nextPosition)));
                }
                playingQueue.setNextPosition(nextPosition);
            } catch (Exception e) {
                OopsHandler.collectStackTrace(e);
            }
        }
    }

    private void closeAudioEffectSession() {
        int sessionId = 0;
        synchronized (this) {
            if (playback != null) {
                sessionId = playback.getAudioSessionId();
            }
        }
        if (sessionId != 0) {
            final Intent audioEffectsIntent = new Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
            audioEffectsIntent.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId);
            audioEffectsIntent.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, getPackageName());
            sendBroadcast(audioEffectsIntent);
        }
    }

    private boolean requestFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return (getAudioManager().requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        } else {
            return (getAudioManager().requestAudioFocus(audioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        }
    }

    private void initNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !PreferenceUtil.getInstance().classicNotification()) {
            playingNotification = new PlayingNotificationImplApi24();
        } else {
            playingNotification = new PlayingNotificationImplApi19();
        }
        playingNotification.init(this,
                PlayingNotification.NOTIFICATION_CHANNEL_ID,
                R.string.playing_notification_name,
                R.string.playing_notification_description);

        idleNotification = new IdleNotification();
        idleNotification.init(this,
                IdleNotification.NOTIFICATION_CHANNEL_ID,
                R.string.idle_notification_name,
                R.string.idle_notification_description);

        crashNotification = new CrashNotification();
        crashNotification.init(this,
                CrashNotification.NOTIFICATION_CHANNEL_ID,
                R.string.app_crashed,
                R.string.report_a_crash_invitation);
    }

    private void updateNotification() {
        if (!getPlayingQueue().isEmpty()) {
            idleNotification.stop();
            playingNotification.update();
        } else {
            playingNotification.stop();
            idleNotification.update();
        }
    }

    private void updateCrashNotification() {
        final List<String> crashReports = PreferenceUtil.getInstance().getOopsHandlerReports();
        if (crashReports != null && !crashReports.isEmpty()) {
            crashNotification.update();
        } else {
            crashNotification.stop();
        }
    }

    private final BroadcastReceiver updateFavoriteReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context context, final Intent intent) {
            updateNotification();
        }
    };

    void updateMediaSessionPlaybackState() {
        PlaybackStateCompat.Builder stateBuilder = new PlaybackStateCompat.Builder()
                .setActions(MEDIA_SESSION_ACTIONS)
                .setState(isPlaying() ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED,
                        getSongProgressMillis(), 1);

        setCustomAction(stateBuilder);

        mediaSession.setPlaybackState(stateBuilder.build());
    }

    private void setCustomAction(PlaybackStateCompat.Builder stateBuilder) {
        int repeatIcon;
        int shuffleIcon;
        int favoriteIcon;

        synchronized(this) {
            final int repeatMode = getRepeatMode();
            if (repeatMode == REPEAT_MODE_THIS) {
                repeatIcon = R.drawable.ic_repeat_one_white_circle_48dp;
            } else if (repeatMode == REPEAT_MODE_ALL) {
                repeatIcon = R.drawable.ic_repeat_white_circle_48dp;
            } else {
                repeatIcon = R.drawable.ic_repeat_white_nocircle_48dp;  // REPEAT_MODE_NONE
            }

            shuffleIcon = playingQueue.getShuffleMode() == SHUFFLE_MODE_NONE ? R.drawable.ic_shuffle_white_nocircle_48dp : R.drawable.ic_shuffle_white_circle_48dp;
            favoriteIcon = MusicUtil.isFavorite(this, getCurrentSong()) ? R.drawable.ic_favorite_white_circle_48dp : R.drawable.ic_favorite_border_white_nocircle_48dp;
        }

        stateBuilder.addCustomAction(new PlaybackStateCompat.CustomAction.Builder(
                CYCLE_REPEAT, getString(R.string.action_cycle_repeat), repeatIcon)
                .build());
        stateBuilder.addCustomAction(new PlaybackStateCompat.CustomAction.Builder(
                TOGGLE_SHUFFLE, getString(R.string.action_toggle_shuffle), shuffleIcon)
                .build());
        stateBuilder.addCustomAction(new PlaybackStateCompat.CustomAction.Builder(
                TOGGLE_FAVORITE, getString(R.string.action_toggle_favorite), favoriteIcon)
                .build());
    }

    private void updateMediaSessionMetaData() {
        final Song song = getCurrentSong();

        if (song.id == Song.EMPTY_SONG.id) {
            mediaSession.setMetadata(null);
            return;
        }

        final MediaMetadataCompat.Builder metaData = new MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, MultiValuesTagUtil.infoStringAsArtists(song.artistNames))
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM_ARTIST, MultiValuesTagUtil.infoStringAsArtists(song.albumArtistNames))
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, Album.getTitle(song.albumName))
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, song.getTitle())
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, song.duration)
                .putLong(MediaMetadataCompat.METADATA_KEY_TRACK_NUMBER, getPosition() + 1)
                .putLong(MediaMetadataCompat.METADATA_KEY_YEAR, song.year);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            synchronized (this) {
                metaData.putLong(MediaMetadataCompat.METADATA_KEY_NUM_TRACKS, playingQueue.size());
            }
        }

        // Note: For Android Auto and for Android 13, it is necessary to provide METADATA_KEY_ALBUM_ART
        //       or similar to the MediaSession to have a hi-res cover image displayed,
        //       respectively on the Auto's now playing screen and Android 13's now playing notification/lockscreen
        final SongCoverFetcher fetcher = new SongCoverFetcher(new SongCover(song));
        final InputStream data = fetcher.loadData();
        if (data != null) {
            final Bitmap bitmap = BitmapFactory.decodeStream(data);
            metaData.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, bitmap);
        }

        mediaSession.setMetadata(metaData.build());
   }

    public void runOnUiThread(Runnable runnable) {
        uiThreadHandler.post(runnable);
    }

    public Song getCurrentSong() {
        return getSongAt(getPosition());
    }

    private Song getSongAt(int position) {
        return getIndexedSongAt(position);
    }

    public IndexedSong getIndexedSongAt(int position) {
        synchronized (this) {
            if (position >= 0 && position < playingQueue.size()) {
                return playingQueue.getPlayingQueue().get(position);
            } else {
                return IndexedSong.EMPTY_INDEXED_SONG;
            }
        }
    }

    boolean isLastTrack() {
        synchronized (this) {
            return playingQueue.isLastTrack();
        }
    }

    public List<? extends Song> getPlayingQueue() {
        synchronized (this) {
            return playingQueue.getPlayingQueue();
        }
    }

    public int getRepeatMode() {
        synchronized (this) {
            return playingQueue.getRepeatMode();
        }
    }

    public void cycleRepeatMode() {
        synchronized (this) {
            playingQueue.cycleRepeatMode();
        }
        propagateRepeatChange();
    }

    private void propagateRepeatChange() {
        int repeatMode;
        synchronized (this) {
            repeatMode = playingQueue.getRepeatMode();
        }
        PreferenceManager.getDefaultSharedPreferences(this).edit()
                .putInt(SAVED_REPEAT_MODE, repeatMode)
                .apply();
        prepareNext();
        handleAndSendChangeInternal(REPEAT_MODE_CHANGED);
    }

    private void propagateShuffleChange() {
        int shuffleMode;
        synchronized (this) {
            shuffleMode = playingQueue.getShuffleMode();
        }
        PreferenceManager.getDefaultSharedPreferences(this).edit()
                .putInt(SAVED_SHUFFLE_MODE, shuffleMode)
                .apply();
        handleAndSendChangeInternal(SHUFFLE_MODE_CHANGED);
        notifyChange(QUEUE_CHANGED);
    }

    public int getShuffleMode() {
        synchronized (this) {
            return playingQueue.getShuffleMode();
        }
    }

    public void toggleShuffle() {
        synchronized (this) {
            playingQueue.toggleShuffle();
        }
        propagateShuffleChange();
    }

    public void setShuffleMode(final int shuffleMode) {
        synchronized (this) {
            playingQueue.setShuffle(shuffleMode);
        }
        propagateShuffleChange();
    }

    public void openQueue(@Nullable final Collection<? extends Song> queue, final int startPosition, final boolean startPlaying, final int shuffleMode) {
        int position;
        if (queue != null && shuffleMode != SHUFFLE_MODE_NONE && startPosition == RANDOM_START_POSITION_ON_SHUFFLE) {
            position = new Random().nextInt(queue.size());
        } else {
            position = startPosition;
        }

        synchronized (this) {
            if (playingQueue.openQueue(queue, position, shuffleMode)) {
                if (startPlaying) {
                    playSongAt(playingQueue.getCurrentPosition(), false);
                } else {
                    setPosition(position);
                }
                notifyChange(QUEUE_CHANGED);
            }
        }
    }

    public void openQueue(@Nullable final Collection<? extends Song> queue, final int startPosition, final boolean startPlaying) {
        synchronized (this) {
            openQueue(queue, startPosition, startPlaying, playingQueue.getShuffleMode());
        }
    }

    public void addSongAfter(int position, Song song) {
        synchronized (this) {
            playingQueue.addAfter(position, song);
        }
        notifyChange(QUEUE_CHANGED);
    }

    public void addSongBackTo(int position, IndexedSong song) {
        synchronized (this) {
            playingQueue.addSongBackTo(position, song);
        }
        notifyChange(QUEUE_CHANGED);
    }

    public void addSongsAfter(int position, Collection<? extends Song> songs) {
        synchronized (this) {
            playingQueue.addAllAfter(position, songs);
        }
        notifyChange(QUEUE_CHANGED);
    }

    public void addSong(Song song) {
        synchronized (this) {
            playingQueue.add(song);
        }
        notifyChange(QUEUE_CHANGED);
    }

    public void addSongs(Collection<? extends Song> songs) {
        synchronized (this) {
            playingQueue.addAll(songs);
            notifyChange(QUEUE_CHANGED);
        }
    }

    public void removeSong(int position) { // better to test is playing here and have only one signal than calling playNextSong and then removeSong (two signal need time in between to work ok)
        synchronized (this) {
            boolean isPlaying = isPlaying(playingQueue.getPlayingQueue().get(position));

            int newPosition = playingQueue.remove(position);
            if (newPosition != -1) {
                if (isPlaying) {playSongAt(newPosition, false);}
                else {setPosition(newPosition);}
            }
        }
        notifyChange(QUEUE_CHANGED);
    }

    public void removeSongs(@NonNull List<Song> songs) {
        synchronized (this) {
            int newPosition = playingQueue.removeSongs(songs);
            if (newPosition != -1) {
                setPosition(newPosition);
            }
        }
        notifyChange(QUEUE_CHANGED);
    }

    public void moveSong(int from, int to) {
        synchronized (this) {
            playingQueue.move(from, to);
        }
        notifyChange(QUEUE_CHANGED);
    }

    public void clearQueue() {
        synchronized (this) {
            playingQueue.clear();
            setPosition(-1);
        }
        notifyChange(QUEUE_CHANGED);
    }

    public void playSongAt(final int position, boolean skippedLast) {
        if (skippedLast && PreferenceUtil.getInstance().maintainSkippedSongsPlaylist()) {
            final int songProgressMs;
            final int songDurationMs;
            final Song song;
            synchronized (this) {
                songProgressMs = getSongProgressMillis();
                songDurationMs = getSongDurationMillis();
                song = getCurrentSong();
            }

            if ((songProgressMs > SKIP_THRESHOLD_MS) // not just started
                    && (songDurationMs - songProgressMs > SKIP_THRESHOLD_MS) // not about to end
            ) {
                // Mark the current song as skipped
                final long playlistId = MusicUtil.getOrCreateSkippedPlaylist(this).id;
                if (!PlaylistsUtil.doesPlaylistContain(playlistId, song.id)) {
                    PlaylistsUtil.addToPlaylist(this, song, playlistId, true);
                }
            }
        }

        synchronized (this) {
            if (playbackHandlerThread.isAlive()) {
                playbackHandler.removeMessages(PLAY_SONG);
                playbackHandler.obtainMessage(PLAY_SONG, position, 0).sendToTarget();
            }
        }
    }

    public void setPosition(final int position) {
        synchronized (this) {
            if (playbackHandlerThread.isAlive()) {
                playbackHandler.removeMessages(SET_POSITION);
                playbackHandler.obtainMessage(SET_POSITION, position, 0).sendToTarget();
            }
        }
    }

    void setPositionToNextPosition() {
        synchronized (this) {
            playingQueue.setPositionToNextPosition();
        }
    }

    void playSongAtImpl(int position) {
        if (openTrackAndPrepareNextAt(position)) {
            play();
        } else {
            SafeToast.show(this, getResources().getString(R.string.unplayable_file));
        }
    }

    public void pause() {
        synchronized (this) {
            pausedByTransientLossOfFocus = false;
            stopPlaybackMonitor();
            if (playback != null && playback.isPlaying()) {
                saveBookmarkIfNeeded(getCurrentSong(), getSongProgressMillis());
                playback.pause();
                notifyChange(PLAY_STATE_CHANGED);
            }
        }
    }

    public void play() {
        synchronized (this) {
            cancelSleepFade();
            if (requestFocus()) {
                if (playback != null && !playback.isPlaying()) {
                    if (!playback.isInitialized()) {
                        playSongAt(getPosition(), false);
                    } else {
                        playback.start();
                        if (!becomingNoisyReceiverRegistered) {
                            registerReceiver(becomingNoisyReceiver, becomingNoisyReceiverIntentFilter);
                            becomingNoisyReceiverRegistered = true;
                        }
                        if (notHandledMetaChangedForCurrentTrack) {
                            handleChangeInternal(META_CHANGED);
                            notHandledMetaChangedForCurrentTrack = false;
                        }
                        notifyChange(PLAY_STATE_CHANGED);

                        // fixes a bug where the volume would stay ducked because the AudioManager.AUDIOFOCUS_GAIN event is not sent
                        if (playbackHandlerThread.isAlive()) {
                            playbackHandler.removeMessages(DUCK);
                            playbackHandler.sendEmptyMessage(UNDUCK);
                        }
                        schedulePlaybackMonitor();
                    }
                }
            } else {
                SafeToast.show(this, getResources().getString(R.string.audio_focus_denied));
            }
        }
    }

    private void applyReplayGain() {
        synchronized (this) {
            if (playback == null) {return;}

            final String mode = PreferenceUtil.getInstance().getReplayGainSourceMode();
            if (mode != null && !PreferenceUtil.RG_SOURCE_MODE_NONE.equals(mode)) {
                Song song = getCurrentSong();

                float adjustDB = 0.0f;
                float peak = 1.0f;

                float rgTrack = song.replayGainTrack;
                float rgAlbum = song.replayGainAlbum;
                float rgpTrack = song.replayGainPeakTrack;
                float rgpAlbum = song.replayGainPeakAlbum;

                if (rgTrack == 0.0f && rgAlbum == 0.0f && !TextUtils.isEmpty(song.data)) {
                    final VinylExtrasStore.ReplayGainEntry cached =
                            VinylExtrasStore.getInstance(this).getReplayGain(song.data, song.dateModified);
                    if (cached != null) {
                        rgTrack = cached.trackGain;
                        rgpTrack = cached.trackPeak;
                        rgAlbum = cached.albumGain;
                        rgpAlbum = cached.albumPeak;
                    }
                }

                if (PreferenceUtil.RG_SOURCE_MODE_ALBUM.equals(mode)) {
                    adjustDB = (rgTrack == 0.0f || Float.isNaN(rgTrack) ? adjustDB : rgTrack);
                    adjustDB = (rgAlbum == 0.0f || Float.isNaN(rgAlbum) ? adjustDB : rgAlbum);
                    peak = (rgpTrack == 1.0f || Float.isNaN(rgpTrack) ? peak : rgpTrack);
                    peak = (rgpAlbum == 1.0f || Float.isNaN(rgpAlbum) ? peak : rgpAlbum);
                } else if (PreferenceUtil.RG_SOURCE_MODE_TRACK.equals(mode)) {
                    adjustDB = (rgAlbum == 0.0f || Float.isNaN(rgAlbum) ? adjustDB : rgAlbum);
                    adjustDB = (rgTrack == 0.0f || Float.isNaN(rgTrack) ? adjustDB : rgTrack);
                    peak = (rgpAlbum == 1.0f || Float.isNaN(rgpAlbum) ? peak : rgpAlbum);
                    peak = (rgpTrack == 1.0f || Float.isNaN(rgpTrack) ? peak : rgpTrack);
                }

                if (adjustDB == 0.0f || Float.isNaN(adjustDB)) {
                    adjustDB = PreferenceUtil.getInstance().getRgPreampWithoutTag();
                } else {
                    adjustDB += PreferenceUtil.getInstance().getRgPreampWithTag();

                    if (peak > 0.0f && !Float.isNaN(peak)) {
                        float peakDB = -20.0f * ((float) Math.log10(peak));
                        adjustDB = Math.min(adjustDB, peakDB);
                    }
                }

                playback.setReplayGain(adjustDB);
            } else {
                playback.setReplayGain(Float.NaN);
            }
        }
    }

    public void playPreviousSong(boolean skippedLast) {
        synchronized (this) {
            playSongAt(playingQueue.getPreviousPosition(skippedLast), skippedLast);
        }
    }

    public void back(boolean skippedLast) {
        if (getSongProgressMillis() > SKIP_THRESHOLD_MS) {
            seek(0);
        } else {
            playPreviousSong(skippedLast);
        }
    }

    public int getSongProgressMillis() {
        synchronized (this) {
            return (playback != null ? playback.position() : -1);
        }
    }

    public int getSongDurationMillis() {
        synchronized (this) {
            return (playback != null ? playback.duration() : -1);
        }
    }

    private long getQueueDurationMillis(int position) {
        synchronized (this) {
            return playingQueue.getQueueDurationMillis(position);
        }
    }

    public void seek(int millis) {
        synchronized (this) {
            if (playback != null) {
                playback.seek(millis);
            }
        }
        throttledSeekHandler.notifySeek();
    }

    void notifyChange(@NonNull final String what) {
        handleAndSendChangeInternal(what);
        sendPublicIntent(what);
    }

    void handleAndSendChangeInternal(@NonNull final String what) {
        handleChangeInternal(what);
        sendChangeInternal(what);
    }

    // to let other apps know whats playing. i.E. last.fm (scrobbling) or musixmatch
    void sendPublicIntent(@NonNull final String what) {
        final Intent intent = new Intent(what.replace(VINYL_MUSIC_PLAYER_PACKAGE_NAME, MUSIC_PACKAGE_NAME));

        final Song song = getCurrentSong();

        intent.putExtra("id", song.id);

        intent.putExtra("artist", MultiValuesTagUtil.infoStringAsArtists(song.artistNames));
        intent.putExtra("album", Album.getTitle(song.albumName));
        intent.putExtra("track", song.getTitle());

        intent.putExtra("duration", song.duration);
        intent.putExtra("position", (long) getSongProgressMillis());

        intent.putExtra("playing", isPlaying());

        intent.putExtra("scrobbling_source", VINYL_MUSIC_PLAYER_PACKAGE_NAME);

        sendStickyBroadcast(intent);
    }

    private void sendChangeInternal(final String what) {
        sendBroadcast(new Intent(what));
        appWidgetBig.notifyChange(this, what);
        appWidgetClassic.notifyChange(this, what);
        appWidgetSmall.notifyChange(this, what);
        appWidgetCard.notifyChange(this, what);
    }

    private static final long MEDIA_SESSION_ACTIONS = PlaybackStateCompat.ACTION_PLAY
            | PlaybackStateCompat.ACTION_PAUSE
            | PlaybackStateCompat.ACTION_PLAY_PAUSE
            | PlaybackStateCompat.ACTION_SKIP_TO_NEXT
            | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
            | PlaybackStateCompat.ACTION_STOP
            | PlaybackStateCompat.ACTION_SEEK_TO;

    private void handleChangeInternal(@NonNull final String what) {
        switch (what) {
            case PLAY_STATE_CHANGED:
                updateNotification();
                updateMediaSessionPlaybackState();
                final boolean isPlaying = isPlaying();
                if (!isPlaying && getSongProgressMillis() > 0) {
                    savePositionInTrack();
                }
                songPlayCountHelper.notifyPlayStateChanged(isPlaying);
                break;
            case FAVORITE_STATE_CHANGED:
                updateNotification();
                break;
            case META_CHANGED:
                updateNotification();
                updateMediaSessionMetaData();
                updateMediaSessionPlaybackState();

                savePosition();
                savePositionInTrack();
                applyReplayGain();

                final Song currentSong = getCurrentSong();
                if (abSongId != currentSong.id) {
                    clearAbRepeat();
                }
                HistoryStore.getInstance(this).addSongId(currentSong.id);
                if (PreferenceUtil.getInstance().maintainTopTrackPlaylist() && songPlayCountHelper.shouldBumpPlayCount()) {
                    SongPlayCountStore.getInstance(this).bumpPlayCount(songPlayCountHelper.getSong().id);
                }
                songPlayCountHelper.notifySongChanged(currentSong);
                break;
            case QUEUE_CHANGED:
                updateMediaSessionMetaData(); // because playing queue size might have changed
                saveState();
                int queueSize = 0;
                synchronized (this) {
                    queueSize = playingQueue.size();
                }

                if (queueSize > 0) {
                    prepareNext();
                } else {
                    updateNotification();
                }
                break;
        }
    }

    public int getAudioSessionId() {
        synchronized (this) {
            return (playback != null ? playback.getAudioSessionId() : -1);
        }
    }

    public MediaSessionCompat getMediaSession() {
        return mediaSession;
    }

    void releaseWakeLock() {
        if (wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    private void acquireWakeLock(long milli) {
        wakeLock.acquire(milli);
    }

    @Override
    public void onSharedPreferenceChanged(final SharedPreferences sharedPreferences, @Nullable final String key) {
        if (TextUtils.equals(key, PreferenceUtil.GAPLESS_PLAYBACK)) {
            synchronized (this) {
                if (sharedPreferences.getBoolean(key, false)) {
                    prepareNext();
                } else {
                    if (playback != null) {playback.setNextDataSource(null);}
                }
            }
        } else if (TextUtils.equals(key, PreferenceUtil.COLORED_NOTIFICATION)) {
            updateNotification();
        } else if (TextUtils.equals(key, PreferenceUtil.OOPS_HANDLER_ENABLED)
                || TextUtils.equals(key, PreferenceUtil.OOPS_HANDLER_EXCEPTIONS)
        ) {
            updateCrashNotification();
        } else if (TextUtils.equals(key, PreferenceUtil.CLASSIC_NOTIFICATION)) {
            initNotification();
            updateNotification();
        } else if (TextUtils.equals(key, PreferenceUtil.TRANSPARENT_BACKGROUND_WIDGET)) {
            sendChangeInternal(META_CHANGED);
        } else if (TextUtils.equals(key, PreferenceUtil.RG_SOURCE_MODE_V2)
                || TextUtils.equals(key, PreferenceUtil.RG_PREAMP_WITH_TAG)
                || TextUtils.equals(key, PreferenceUtil.RG_PREAMP_WITHOUT_TAG)
        ) {
            applyReplayGain();
        } else if (TextUtils.equals(key, PreferenceUtil.AUDIO_BALANCE)) {
            synchronized (this) {
                if (playback != null) {
                    playback.setAudioBalance(PreferenceUtil.getInstance().getAudioBalance());
                }
            }
        } else if (TextUtils.equals(key, PreferenceUtil.CROSSFADE_DURATION_SECONDS)) {
            synchronized (this) {
                if (PreferenceUtil.getInstance().getCrossfadeDurationMs() > 0) {
                    if (playback != null) {
                        playback.setNextDataSource(null);
                    }
                    if (isPlaying()) {
                        schedulePlaybackMonitor();
                    }
                } else {
                    if (playback != null) {
                        playback.cancelCrossfade();
                    }
                    prepareNext();
                }
            }
        } else if (TextUtils.equals(key, PreferenceUtil.MIN_SONG_DURATION_SECONDS)) {
            sendBroadcast(new Intent(MEDIA_STORE_CHANGED));
        } else if (TextUtils.equals(key, PreferenceUtil.USE_BUILTIN_EQUALIZER)) {
            if (PreferenceUtil.getInstance().useBuiltinEqualizer()) {
                synchronized (this) {
                    if (playback != null) {
                        AudioEffectsManager.getInstance().attachToSession(playback.getAudioSessionId());
                    }
                }
            }
        }
    }

    @Override
    public void onAudioSessionIdChanged(final int sessionId) {
        if (PreferenceUtil.getInstance().useBuiltinEqualizer() || PreferenceUtil.getInstance().isEqEnabled()) {
            AudioEffectsManager.getInstance().attachToSession(sessionId);
        }
    }

    public boolean setPlaybackSpeed(final float speed) {
        synchronized (this) {
            return playback != null && playback.setPlaybackSpeed(speed);
        }
    }

    public float getPlaybackSpeed() {
        synchronized (this) {
            return playback != null ? playback.getPlaybackSpeed() : PreferenceUtil.getInstance().getPlaybackSpeed();
        }
    }

    public void refreshReplayGain() {
        applyReplayGain();
    }

    public void setAbRepeatA(final int posMs) {
        final Song song = getCurrentSong();
        if (abSongId != song.id) {
            abPointB = -1;
        }
        abSongId = song.id;
        abPointA = Math.max(0, posMs);
    }

    public boolean setAbRepeatB(final int posMs) {
        final Song song = getCurrentSong();
        if (abSongId != song.id || abPointA < 0) {
            return false;
        }
        if (posMs <= abPointA + 500) {
            return false;
        }
        abPointB = posMs;
        if (isPlaying()) {
            schedulePlaybackMonitor();
        }
        return true;
    }

    public void clearAbRepeat() {
        abSongId = -1L;
        abPointA = -1;
        abPointB = -1;
    }

    public int getAbRepeatA() {
        return getCurrentSong().id == abSongId ? abPointA : -1;
    }

    public int getAbRepeatB() {
        return getCurrentSong().id == abSongId ? abPointB : -1;
    }

    public void startSleepFade() {
        synchronized (this) {
            if (!isPlaying()) {
                pendingQuit = false;
                quit();
                return;
            }
            sleepFadeActive = true;
            sleepFadeFactor = 1.0f;
            if (playback != null) {
                playback.setSleepFadeFactor(1.0f);
            }
            if (playbackHandlerThread.isAlive()) {
                playbackHandler.removeMessages(SLEEP_FADE_TICK);
                playbackHandler.sendEmptyMessageDelayed(SLEEP_FADE_TICK, SLEEP_FADE_INTERVAL_MS);
            }
        }
    }

    public void cancelSleepFade() {
        synchronized (this) {
            sleepFadeActive = false;
            sleepFadeFactor = 1.0f;
            if (playbackHandler != null) {
                playbackHandler.removeMessages(SLEEP_FADE_TICK);
            }
            if (playback != null) {
                playback.setSleepFadeFactor(1.0f);
            }
        }
    }

    void onSleepFadeTick() {
        final boolean shouldQuit;
        synchronized (this) {
            if (!sleepFadeActive || playback == null || !isPlaying()) {
                sleepFadeActive = false;
                sleepFadeFactor = 1.0f;
                if (playback != null) {
                    playback.setSleepFadeFactor(1.0f);
                }
                return;
            }
            sleepFadeFactor -= SLEEP_FADE_STEP;
            if (sleepFadeFactor <= 0.0f) {
                sleepFadeActive = false;
                sleepFadeFactor = 1.0f;
                playback.setSleepFadeFactor(1.0f);
                shouldQuit = true;
            } else {
                playback.setSleepFadeFactor(sleepFadeFactor);
                if (playbackHandlerThread.isAlive()) {
                    playbackHandler.sendEmptyMessageDelayed(SLEEP_FADE_TICK, SLEEP_FADE_INTERVAL_MS);
                }
                shouldQuit = false;
            }
        }
        if (shouldQuit) {
            pendingQuit = false;
            quit();
        }
    }

    private void schedulePlaybackMonitor() {
        synchronized (this) {
            if (playbackHandlerThread != null && playbackHandlerThread.isAlive() && isPlaying()) {
                final boolean needAb = abPointA >= 0 && abPointB > abPointA + 500;
                final boolean needCrossfade = PreferenceUtil.getInstance().getCrossfadeDurationMs() > 0;
                if (needAb || needCrossfade) {
                    playbackHandler.removeMessages(PLAYBACK_MONITOR_TICK);
                    playbackHandler.sendEmptyMessageDelayed(PLAYBACK_MONITOR_TICK, PLAYBACK_MONITOR_INTERVAL_MS);
                }
            }
        }
    }

    private void stopPlaybackMonitor() {
        synchronized (this) {
            if (playbackHandler != null) {
                playbackHandler.removeMessages(PLAYBACK_MONITOR_TICK);
            }
        }
    }

    void onPlaybackMonitorTick() {
        synchronized (this) {
            if (playback == null || !isPlaying()) {
                return;
            }
            final Song current = getCurrentSong();
            final int pos = playback.position();
            final int dur = playback.duration();

            // 1. A-B repeat loop
            if (abPointA >= 0 && abPointB > abPointA + 500 && current.id == abSongId && pos >= abPointB) {
                seek(abPointA);
            } else {
                // 2. Crossfade trigger
                final int crossfadeMs = PreferenceUtil.getInstance().getCrossfadeDurationMs();
                if (!pendingQuit
                        && crossfadeMs > 0
                        && !playback.isCrossfading()
                        && dur > crossfadeMs + 2000
                        && pos >= 0
                        && (dur - pos) <= crossfadeMs
                        && !(getRepeatMode() == REPEAT_MODE_NONE && playingQueue.isLastTrack())) {
                    final int nextPos = playingQueue.getNextPosition(false);
                    final Song nextSong = getSongAt(nextPos);
                    if (!nextSong.equals(Song.EMPTY_SONG)) {
                        saveBookmarkIfNeeded(current, pos);
                        if (playback.startCrossfadeTo(getTrackUri(nextSong), crossfadeMs)) {
                            playingQueue.setCurrentPosition(nextPos);
                            notifyChange(META_CHANGED);
                        }
                    }
                }
            }

            schedulePlaybackMonitor();
        }
    }

    private void saveBookmarkIfNeeded(@Nullable final Song song, final int positionMs) {
        if (song == null || song.equals(Song.EMPTY_SONG) || TextUtils.isEmpty(song.data)) {
            return;
        }
        final long thresholdMs = PreferenceUtil.getInstance().getBookmarkThresholdMs();
        if (thresholdMs <= 0 || song.duration < thresholdMs) {
            return;
        }
        final String path = song.data;
        final long dur = song.duration;
        final long pos = positionMs;
        if (pos <= BOOKMARK_MARGIN_MS) {
            return;
        }
        final VinylExtrasStore store = VinylExtrasStore.getInstance(this);
        if (pos >= dur - BOOKMARK_MARGIN_MS) {
            queueSaveHandler.post(() -> store.removeBookmark(path));
        } else {
            queueSaveHandler.post(() -> store.saveBookmark(path, pos, dur));
        }
    }

    private void restoreBookmarkIfAvailable(@Nullable final Song song) {
        if (song == null || song.equals(Song.EMPTY_SONG) || TextUtils.isEmpty(song.data)) {
            return;
        }
        final long thresholdMs = PreferenceUtil.getInstance().getBookmarkThresholdMs();
        if (thresholdMs <= 0 || song.duration < thresholdMs) {
            return;
        }
        final VinylExtrasStore.BookmarkEntry entry = VinylExtrasStore.getInstance(this).getBookmark(song.data);
        if (entry != null && entry.positionMs > BOOKMARK_MARGIN_MS && entry.positionMs < song.duration - BOOKMARK_MARGIN_MS) {
            seek((int) entry.positionMs);
            final String readable = MusicUtil.getReadableDurationString(entry.positionMs);
            if (uiThreadHandler != null) {
                uiThreadHandler.post(() -> SafeToast.show(this, getString(R.string.bookmark_restored, readable)));
            }
        }
    }

    private void registerHeadsetAutoPlayListener() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            final AudioDeviceCallback callback = new AudioDeviceCallback() {
                @Override
                public void onAudioDevicesAdded(final AudioDeviceInfo[] addedDevices) {
                    if (SystemClock.elapsedRealtime() - serviceCreateElapsedMs < HEADSET_CONNECT_GRACE_MS) {
                        return;
                    }
                    if (addedDevices == null) return;
                    for (final AudioDeviceInfo device : addedDevices) {
                        if (!device.isSink()) continue;
                        final int type = device.getType();
                        final boolean isHeadset = type == AudioDeviceInfo.TYPE_WIRED_HEADSET
                                || type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                                || type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                                || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && type == AudioDeviceInfo.TYPE_USB_HEADSET)
                                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET);
                        if (isHeadset) {
                            onHeadsetConnected();
                            break;
                        }
                    }
                }
            };
            audioDeviceCallback = callback;
            getAudioManager().registerAudioDeviceCallback(callback, uiThreadHandler);
        } else {
            if (!headsetPlugReceiverRegistered) {
                registerReceiver(headsetPlugReceiver, new IntentFilter(Intent.ACTION_HEADSET_PLUG));
                headsetPlugReceiverRegistered = true;
            }
        }
    }

    private void unregisterHeadsetAutoPlayListener() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && audioDeviceCallback != null) {
            getAudioManager().unregisterAudioDeviceCallback((AudioDeviceCallback) audioDeviceCallback);
            audioDeviceCallback = null;
        }
        if (headsetPlugReceiverRegistered) {
            try {
                unregisterReceiver(headsetPlugReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            headsetPlugReceiverRegistered = false;
        }
    }

    private void onHeadsetConnected() {
        if (!PreferenceUtil.getInstance().autoPlayOnHeadsetConnect()) {
            return;
        }
        synchronized (this) {
            if (!isPlaying() && playingQueue.size() > 0) {
                play();
            }
        }
    }

    @Override
    public void onTrackWentToNext() {
        synchronized (this) {
            if (playbackHandlerThread.isAlive()) {
                playbackHandler.sendEmptyMessage(TRACK_WENT_TO_NEXT);
            }
        }
    }

    @Override
    public void onTrackEnded() {
        acquireWakeLock(30000);
        synchronized (this) {
            if (playbackHandlerThread.isAlive()) {
                playbackHandler.sendEmptyMessage(TRACK_ENDED);
            }
        }
    }

    public class MusicBinder extends Binder {
        @NonNull
        public MusicService getService() {
            return MusicService.this;
        }
    }

    private final BroadcastReceiver widgetIntentReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context context, final Intent intent) {
            final String command = intent.getStringExtra(EXTRA_APP_WIDGET_NAME);
            if (command == null) {return;}

            final int[] ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS);
            switch (command) {
                case AppWidgetClassic.NAME: {
                    appWidgetClassic.performUpdate(MusicService.this, ids);
                    break;
                }
                case AppWidgetSmall.NAME: {
                    appWidgetSmall.performUpdate(MusicService.this, ids);
                    break;
                }
                case AppWidgetBig.NAME: {
                    appWidgetBig.performUpdate(MusicService.this, ids);
                    break;
                }
                case AppWidgetCard.NAME: {
                    appWidgetCard.performUpdate(MusicService.this, ids);
                    break;
                }
            }
        }
    };

    @Nullable
    @Override
    public BrowserRoot onGetRoot(@NonNull String clientPackageName, int clientUid, @Nullable Bundle rootHints) {
        // Check origin to ensure we're not allowing any arbitrary app to browse app contents
        if (!mPackageValidator.isKnownCaller(clientPackageName, clientUid)) {
            return null;
        }

        // System UI query (Android 11+)
        Predicate<Bundle> isSystemMediaQuery = (hints) -> {
            if (hints == null) {return false;}
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {return false;}
            if (hints.getBoolean(BrowserRoot.EXTRA_RECENT)) {return true;}
            if (hints.getBoolean(BrowserRoot.EXTRA_SUGGESTED)) {return true;}
            if (hints.getBoolean(BrowserRoot.EXTRA_OFFLINE)) {return true;}
            return false;
        };
        if (isSystemMediaQuery.test(rootHints)) {
            // By returning null, we explicitly disable support for content discovery/suggestions
            return null;
        }

        return new BrowserRoot(BrowsableMediaIDHelper.MEDIA_ID_ROOT, null);
    }

    @Override
    public void onLoadChildren(@NonNull final String parentId, @NonNull final Result<List<MediaBrowserCompat.MediaItem>> result) {
        result.sendResult(mBrowsableMusicProvider.getChildren(parentId, getResources()));
    }

    Playback getPlayback() {
        synchronized (this) {
            return playback;
        }
    }

    void setPausedByTransientLossOfFocus(boolean pausedByTransientLossOfFocus) {
        synchronized (this) {
            this.pausedByTransientLossOfFocus = pausedByTransientLossOfFocus;
        }
    }

    boolean isPausedByTransientLossOfFocus() {
        synchronized (this) {
            return pausedByTransientLossOfFocus;
        }
    }

    @NonNull
    public String getQueueInfoString() {
        final long duration;
        final int position;
        final int size;
        synchronized (this) {
            duration = getQueueDurationMillis(getPosition());
            position = getPosition() + 1;
            size = playingQueue.size();
        }
        return MusicUtil.buildInfoString(
                getResources().getString(R.string.up_next),
                MusicUtil.getReadableDurationString(duration),
                position + "/" + size
        );
    }

    private void onDiscographyChanged() {
        final boolean resync = PreferenceUtil.getInstance().isQueueSyncWithMediaStoreEnabled();
        if (resync) {
            // If a song is removed from the MediaStore, or updated (tags edited)
            // reload the queues so that they reflects the latest change
            saveState();
            restoreState();
        }
    }
}
