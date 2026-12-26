package kr.ivlis.ivlyricsandroid;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NowPlayingService extends NotificationListenerService {
    private static final Pattern ISRC_PATTERN = Pattern.compile("[A-Z]{2}[A-Z0-9]{3}\\d{7}", Pattern.CASE_INSENSITIVE);
    private static final String SPOTIFY_PACKAGE_PREFIX = "com.spotify.";
    private static final String SPOTIFY_DJ_PLAYLIST_ID = "37i9dQZF1EYkqdzj48dyYq";
    private static final Set<Listener> LISTENERS = new CopyOnWriteArraySet<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long REBIND_COOLDOWN_MS = 5_000L;

    // The activity and notification listener callbacks both run on the main thread.
    private static WeakReference<NowPlayingService> connectedListener = new WeakReference<>(null);
    private static long nextRebindUptimeMs;
    private static volatile TrackSnapshot latestSnapshot;
    /** The newest player snapshot, kept while a searched song is shown instead. */
    private static volatile TrackSnapshot latestPlayerSnapshot;
    private static volatile TrackSnapshot lyricsSearchSnapshot;
    private static volatile String lyricsSearchHeldPlayerKey = "";
    private static final Runnable LYRICS_SEARCH_END = NowPlayingService::endLyricsSearchTimeline;
    private static final int SEARCH_TOGGLE = 0;
    private static final int SEARCH_PAUSE = 1;
    private static final int SEARCH_SEEK = 2;
    private static final int SEARCH_NEXT = 3;
    private static volatile MediaController activeController;
    private static volatile MediaController.Callback activeCallback;
    private static volatile boolean embeddedPlayback;
    /** The ISRC the host app named for a track, which may be before the track plays. */
    static volatile UnaryOperator<String> hostIsrcs = mediaId -> "";

    private final ExecutorService artworkExecutor = Executors.newSingleThreadExecutor();
    private final Map<String, Bitmap> artworkCache = new ConcurrentHashMap<>();
    private final Set<String> artworkLoading = ConcurrentHashMap.newKeySet();
    private final Runnable refreshAfterSessionChange = this::refreshSessions;
    private final MediaSessionManager.OnActiveSessionsChangedListener sessionChanges =
            controllers -> updateSessions(controllers, false);
    private MediaSessionManager sessionManager;
    private SpotifyShortcutOverlayController shortcutOverlayController;

    interface Listener {
        void onNowPlayingChanged(TrackSnapshot snapshot);
        default void onExplicitSeek(String trackKey, long positionMs, long elapsedRealtimeMs) {}
    }

    static void register(Listener listener) {
        LISTENERS.add(listener);
        TrackSnapshot snapshot = latestSnapshot;
        if (snapshot != null) {
            MAIN.post(() -> listener.onNowPlayingChanged(snapshot));
        }
    }

    static void unregister(Listener listener) {
        LISTENERS.remove(listener);
    }

    static TrackSnapshot getLatestSnapshot() {
        return latestSnapshot;
    }

    static void requestRefresh(Context context) {
        runOnMain(() -> {
            if (embeddedPlayback) {
                refreshEmbeddedController();
                return;
            }
            NowPlayingService service = connectedListener.get();
            if (service != null) service.refreshSessions();
        });
    }

    static void ensureNotificationListenerConnected(Context context) {
        if (embeddedPlayback || IvLyricsBridge.isEmbedded(context) || connectedListener.get() != null) return;
        long now = SystemClock.uptimeMillis();
        if (now < nextRebindUptimeMs) return;
        try {
            if (!isNotificationAccessEnabled(context)) return;
            nextRebindUptimeMs = now + REBIND_COOLDOWN_MS;
            requestRebind(new ComponentName(context, NowPlayingService.class));
        } catch (SecurityException | IllegalStateException ignored) {
            // Access can be revoked between the check and the request.
        }
    }

    static boolean isNotificationAccessEnabled(Context context) {
        if (IvLyricsBridge.isEmbedded(context)) return true;
        ComponentName expected = new ComponentName(context, NowPlayingService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            return manager != null && manager.isNotificationListenerAccessGranted(expected);
        }
        String enabled = Settings.Secure.getString(
                context.getContentResolver(),
                "enabled_notification_listeners"
        );
        if (enabled == null || enabled.isEmpty()) {
            return false;
        }

        String[] flattenedNames = enabled.split(":");
        for (String flattenedName : flattenedNames) {
            ComponentName componentName = ComponentName.unflattenFromString(flattenedName);
            if (expected.equals(componentName)) {
                return true;
            }
        }
        return false;
    }

    static boolean togglePlayback() {
        if (commandLyricsSearch(SEARCH_TOGGLE, 0L, null)) return true;
        MediaController controller = activeController;
        if (controller == null) return false;
        PlaybackState state = controller.getPlaybackState();
        int playbackState = state == null ? PlaybackState.STATE_NONE : state.getState();
        if (playbackState == PlaybackState.STATE_PLAYING || playbackState == PlaybackState.STATE_BUFFERING) {
            controller.getTransportControls().pause();
        } else {
            controller.getTransportControls().play();
        }
        return true;
    }

    static boolean pausePlayback() {
        if (commandLyricsSearch(SEARCH_PAUSE, 0L, null)) return true;
        MediaController controller = activeController;
        if (controller == null) return false;
        // Pause is idempotent. Sending it unconditionally avoids a stale
        // PlaybackState snapshot turning a tonearm ejection into a no-op.
        controller.getTransportControls().pause();
        return true;
    }

    static boolean skipToNext() {
        if (commandLyricsSearch(SEARCH_NEXT, 0L, null)) return true;
        MediaController controller = activeController;
        if (controller == null) return false;
        controller.getTransportControls().skipToNext();
        return true;
    }

    static boolean skipToPrevious() {
        // Previous on a searched song starts it again.
        if (commandLyricsSearch(SEARCH_SEEK, 0L, null)) return true;
        MediaController controller = activeController;
        if (controller == null) return false;
        controller.getTransportControls().skipToPrevious();
        return true;
    }

    static boolean seekTo(long positionMs) {
        TrackSnapshot snapshot = latestSnapshot;
        return snapshot != null && seekTo(snapshot.stableKey(), positionMs);
    }

    static boolean seekTo(String expectedTrackKey, long positionMs) {
        if (commandLyricsSearch(SEARCH_SEEK, positionMs, expectedTrackKey)) return true;
        MediaController controller = activeController;
        TrackSnapshot snapshot = latestSnapshot;
        if (controller == null || snapshot == null || !snapshot.stableKey().equals(expectedTrackKey)) return false;
        registerExplicitSeek(snapshot, positionMs);
        controller.getTransportControls().seekTo(Math.max(0L, positionMs));
        return true;
    }

    static void registerExplicitSeek(TrackSnapshot track, long positionMs) {
        if (track == null) return;
        String key = track.stableKey();
        long target = Math.max(0L, positionMs);
        long now = SystemClock.elapsedRealtime();
        Runnable notify = () -> {
            for (Listener listener : LISTENERS) listener.onExplicitSeek(key, target, now);
        };
        if (Looper.myLooper() == Looper.getMainLooper()) notify.run();
        else MAIN.post(notify);
    }

    // Lyrics search: a song found by title and artist plays on ivLyrics's own timer. It stays until
    // a player starts a song of its own; the song a player was already playing does not replace it.

    static void startLyricsSearch(String title, String artist) {
        runOnMain(() -> {
            TrackSnapshot player = latestPlayerSnapshot;
            lyricsSearchHeldPlayerKey = player != null && player.playing ? player.stableKey() : "";
            publishLyricsSearch(TrackSnapshot.lyricsSearch(title, artist));
        });
    }

    /** The first timed lyrics give a searched song its length and start its timer. */
    static void startLyricsSearchTimeline(String trackKey, long durationMs) {
        runOnMain(() -> {
            TrackSnapshot search = lyricsSearchSnapshot;
            if (search == null || durationMs <= 0L || search.durationMs > 0L
                    || !search.stableKey().equals(trackKey)) return;
            publishLyricsSearch(search.withSearchPlayback(0L, true, durationMs));
        });
    }

    private static boolean commandLyricsSearch(int command, long positionMs, String expectedTrackKey) {
        TrackSnapshot active = lyricsSearchSnapshot;
        if (active == null) return false;
        if (expectedTrackKey != null && !active.stableKey().equals(expectedTrackKey)) return false;
        runOnMain(() -> {
            TrackSnapshot search = lyricsSearchSnapshot;
            if (search == null || command == SEARCH_NEXT) return;
            long position = search.positionNow();
            boolean playing = search.playing;
            if (command == SEARCH_TOGGLE) {
                playing = !playing;
                // Play at the end of a searched song starts it again.
                if (playing && search.durationMs > 0L && position >= search.durationMs) position = 0L;
            } else if (command == SEARCH_PAUSE) {
                playing = false;
            } else {
                position = search.durationMs > 0L
                        ? Math.max(0L, Math.min(search.durationMs, positionMs)) : Math.max(0L, positionMs);
                registerExplicitSeek(search, position);
            }
            publishLyricsSearch(search.withSearchPlayback(position, playing, search.durationMs));
        });
        return true;
    }

    private static void publishLyricsSearch(TrackSnapshot snapshot) {
        lyricsSearchSnapshot = snapshot;
        latestSnapshot = snapshot;
        MAIN.removeCallbacks(LYRICS_SEARCH_END);
        if (snapshot.playing && snapshot.durationMs > 0L) {
            MAIN.postDelayed(LYRICS_SEARCH_END, Math.max(0L, snapshot.durationMs - snapshot.positionNow()) + 50L);
        }
        for (Listener listener : LISTENERS) listener.onNowPlayingChanged(snapshot);
    }

    private static void endLyricsSearchTimeline() {
        TrackSnapshot search = lyricsSearchSnapshot;
        if (search == null || !search.playing) return;
        publishLyricsSearch(search.withSearchPlayback(search.durationMs, false, search.durationMs));
    }

    private static void runOnMain(Runnable action) {
        if (Looper.myLooper() == Looper.getMainLooper()) action.run();
        else MAIN.post(action);
    }

    static String navigationDestination(boolean album) {
        MediaController controller = activeController;
        if (controller == null) return "";
        MediaMetadata metadata = controller.getMetadata();
        PlaybackState state = controller.getPlaybackState();
        Bundle extras = state == null ? null : state.getExtras();
        String key = album ? "album_uri" : "context_uri";
        String value = firstNamedPlaybackValue(metadata, extras, key);
        if (value.isEmpty()) value = firstNamedPlaybackValue(metadata, extras, album ? "album.uri" : "context.uri");
        return AppearanceOptions.spotifyDestination(value, album);
    }

    /** Uses Spotify's own media session; no notification-listener permission is needed. */
    static void attachEmbeddedController(MediaController controller) {
        MAIN.post(() -> {
            embeddedPlayback = true;
            if (controller == null || (activeController != null
                    && activeController.getSessionToken().equals(controller.getSessionToken()))) {
                refreshEmbeddedController();
                return;
            }
            if (activeController != null && activeCallback != null) {
                activeController.unregisterCallback(activeCallback);
            }
            activeController = controller;
            activeCallback = new MediaController.Callback() {
                @Override public void onMetadataChanged(MediaMetadata metadata) { refreshEmbeddedController(); }
                @Override public void onPlaybackStateChanged(PlaybackState state) { refreshEmbeddedController(); }
                @Override public void onExtrasChanged(Bundle extras) { refreshEmbeddedController(); }
                @Override public void onQueueTitleChanged(CharSequence title) { refreshEmbeddedController(); }
                @Override public void onSessionDestroyed() {
                    if (activeController == controller) {
                        activeController = null;
                        activeCallback = null;
                        publishEmbeddedSnapshot(null);
                    }
                }
            };
            controller.registerCallback(activeCallback, MAIN);
            refreshEmbeddedController();
        });
    }

    static void publishEmbeddedSnapshot(TrackSnapshot snapshot) {
        embeddedPlayback = true;
        MAIN.post(() -> {
            TrackSnapshot published = snapshot;
            TrackSnapshot current = latestSnapshot;
            // Session callbacks may have queued snapshots before native metadata resolved.
            // Preserve only that identity's ISRC, while keeping the incoming playback clock.
            if (snapshot != null && current != null && !snapshot.mediaId.isEmpty()
                    && snapshot.mediaId.equals(current.mediaId)
                    && snapshot.isrc.isEmpty() && !current.isrc.isEmpty()) {
                published = snapshot.withIsrc(current.isrc);
            } else if (snapshot != null && snapshot.isrc.isEmpty()) {
                // With it the song is looked up once, and no server is asked for its ISRC.
                String isrc = hostIsrcs.apply(snapshot.mediaId);
                if (!isrc.isEmpty()) published = snapshot.withIsrc(isrc);
            }
            latestSnapshot = published;
            for (Listener listener : LISTENERS) listener.onNowPlayingChanged(published);
        });
    }

    /** Enrich only the matching current track at commit time; never republish an older snapshot. */
    static void enrichEmbeddedIsrc(String expectedMediaId, String isrc) {
        Runnable commit = () -> {
            TrackSnapshot current = latestSnapshot;
            if (current == null || expectedMediaId == null || expectedMediaId.isEmpty()
                    || !expectedMediaId.equals(current.mediaId)) return;
            String normalized = TrackSnapshot.normalizeIsrc(isrc);
            if (normalized.isEmpty() || normalized.equals(current.isrc)) return;
            TrackSnapshot enriched = current.withIsrc(normalized);
            latestSnapshot = enriched;
            for (Listener listener : LISTENERS) listener.onNowPlayingChanged(enriched);
        };
        if (Looper.myLooper() == Looper.getMainLooper()) commit.run();
        else MAIN.post(commit);
    }

    private static void refreshEmbeddedController() {
        MediaController controller = activeController;
        if (controller == null) return;
        try {
            TrackSnapshot next = buildMetadataSnapshot(controller);
            TrackSnapshot previous = latestSnapshot;
            if (previous != null && next.title.equals(previous.title) && next.artist.equals(previous.artist)
                    && Math.abs(next.durationMs - previous.durationMs) < 1000L
                    && (next.mediaId.isEmpty() || next.mediaId.equals(previous.mediaId))) {
                // Platform notifications sometimes omit URI/ISRC available in PlayerState.
                next = new TrackSnapshot(next.title, next.artist, next.album, next.packageName,
                        firstNonEmpty(next.mediaId, previous.mediaId), firstNonEmpty(next.isrc, previous.isrc),
                        next.durationMs, next.positionMs, next.lastPositionUpdateElapsedMs,
                        next.playbackSpeed, next.playing, firstNonNull(next.artwork, previous.artwork),
                        firstNonEmpty(next.artworkUri, previous.artworkUri), next.spotifyAutomix, next.spotifyContextKnown,
                        next.automixFadeInStartMs, next.automixFadeInCueMs, next.automixFadeOverlapMs);
            }
            publishEmbeddedSnapshot(next.hasUsableMetadata() ? next : null);
        } catch (RuntimeException ignored) {
            // A releasing session must never crash the host player.
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // The Google Play build has no Spotify shortcut: no overlay permission or accessibility service.
        if (!DistributionChannel.isGooglePlay(this)) {
            shortcutOverlayController = new SpotifyShortcutOverlayController(this);
        }
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        if (embeddedPlayback || connectedListener.get() == this) return;
        connectedListener = new WeakReference<>(this);
        sessionManager = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
        if (sessionManager != null) {
            try {
                sessionManager.addOnActiveSessionsChangedListener(sessionChanges,
                        new ComponentName(this, NowPlayingService.class), MAIN);
            } catch (SecurityException ignored) {
                // A simultaneous permission change can reject registration.
            }
        }
        refreshSessions();
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        disconnectListener();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        super.onNotificationPosted(sbn);
        if (!isListening() || !affectsSpotifySession(sbn)) return;
        refreshSessions();
        scheduleRefreshBurst();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        super.onNotificationRemoved(sbn);
        if (!isListening() || !affectsSpotifySession(sbn)) return;
        refreshSessions();
    }

    /**
     * Only Spotify's own notifications can change which Spotify session plays: refreshSessions
     * considers no other app's session, and the selected session's changes arrive through its
     * callback. Any other app's notification (a message, a download's progress) used to re-read the
     * sessions four times and republish an unchanged snapshot to every listener.
     */
    private static boolean affectsSpotifySession(StatusBarNotification sbn) {
        return sbn == null || isSpotifyPackage(sbn.getPackageName());
    }

    @Override
    public void onDestroy() {
        disconnectListener();
        if (shortcutOverlayController != null) {
            shortcutOverlayController.destroy();
            shortcutOverlayController = null;
        }
        artworkExecutor.shutdownNow();
        super.onDestroy();
    }

    private boolean isListening() {
        return !embeddedPlayback && connectedListener.get() == this;
    }

    private void disconnectListener() {
        if (connectedListener.get() != this) return;
        connectedListener.clear();
        MAIN.removeCallbacks(refreshAfterSessionChange);
        if (sessionManager != null) {
            try {
                sessionManager.removeOnActiveSessionsChangedListener(sessionChanges);
            } catch (SecurityException ignored) {
                // Android may have already revoked notification access.
            }
            sessionManager = null;
        }
        if (embeddedPlayback) return;
        clearStandaloneSession();
        Context appContext = getApplicationContext();
        // A disconnect immediately after a successful rebind must still get
        // one recovery attempt once the cooldown expires. No polling loop.
        long delay = Math.max(0, nextRebindUptimeMs - SystemClock.uptimeMillis());
        MAIN.postDelayed(() -> ensureNotificationListenerConnected(appContext), delay);
    }

    private void refreshSessions() {
        if (!isListening() || sessionManager == null) return;
        try {
            updateSessions(sessionManager.getActiveSessions(new ComponentName(this, NowPlayingService.class)), true);
        } catch (SecurityException ignored) {
            clearStandaloneSession();
        }
    }

    private void updateSessions(List<MediaController> controllers, boolean refreshCurrent) {
        if (!isListening()) return;
        MediaController selected = selectController(controllers);
        if (selected == null) {
            clearStandaloneSession();
            return;
        }
        MediaController previous = activeController;
        MediaController current = registerActiveCallback(selected);
        if (refreshCurrent || current != previous) publish(buildSnapshot(current));
    }

    private void clearStandaloneSession() {
        unregisterActiveCallback();
        if (latestPlayerSnapshot != null) publish(null);
    }

    private MediaController selectController(List<MediaController> controllers) {
        if (controllers == null || controllers.isEmpty()) {
            return null;
        }

        MediaController pausedCandidate = null;
        MediaController pendingCandidate = null;
        for (MediaController controller : controllers) {
            if (controller == null || !isSpotifyPackage(controller.getPackageName())) continue;
            if (controller.getMetadata() == null) {
                // A new Spotify session can become active before it reports the current song.
                if (pendingCandidate == null) pendingCandidate = controller;
                continue;
            }
            PlaybackState state = controller.getPlaybackState();
            int playbackState = state == null ? PlaybackState.STATE_NONE : state.getState();
            if (playbackState == PlaybackState.STATE_PLAYING || playbackState == PlaybackState.STATE_BUFFERING) {
                return controller;
            }
            if (pausedCandidate == null && playbackState == PlaybackState.STATE_PAUSED) {
                pausedCandidate = controller;
            }
        }
        return pausedCandidate != null ? pausedCandidate : pendingCandidate;
    }

    private static boolean isSpotifyPackage(String packageName) {
        String value = packageName == null ? "" : packageName.trim().toLowerCase(Locale.ROOT);
        return value.startsWith(SPOTIFY_PACKAGE_PREFIX);
    }

    private MediaController registerActiveCallback(MediaController controller) {
        if (activeController != null && activeCallback != null
                && activeController.getSessionToken().equals(controller.getSessionToken())) {
            return activeController;
        }

        unregisterActiveCallback();
        activeController = controller;
        activeCallback = new MediaController.Callback() {
            @Override
            public void onPlaybackStateChanged(PlaybackState state) {
                onPlayerChanged();
            }

            @Override
            public void onMetadataChanged(MediaMetadata metadata) {
                onPlayerChanged();
            }

            @Override
            public void onQueueTitleChanged(CharSequence title) {
                onPlayerChanged();
            }

            @Override
            public void onExtrasChanged(Bundle extras) {
                onPlayerChanged();
            }

            @Override
            public void onSessionDestroyed() {
                if (!isListening() || activeCallback != this) return;
                unregisterActiveCallback();
                refreshSessions();
            }

            private void onPlayerChanged() {
                if (!isListening() || activeCallback != this) return;
                publish(buildSnapshot(controller));
                scheduleRefreshBurst();
            }
        };
        controller.registerCallback(activeCallback, MAIN);
        return controller;
    }

    private void unregisterActiveCallback() {
        MediaController controller = activeController;
        MediaController.Callback callback = activeCallback;
        if (controller != null && callback != null) {
            try {
                controller.unregisterCallback(callback);
            } catch (Exception ignored) {
            }
        }
        activeController = null;
        activeCallback = null;
    }

    private void scheduleRefreshBurst() {
        if (!isListening()) return;
        MAIN.removeCallbacks(refreshAfterSessionChange);
        MAIN.postDelayed(refreshAfterSessionChange, 80L);
        MAIN.postDelayed(refreshAfterSessionChange, 240L);
        MAIN.postDelayed(refreshAfterSessionChange, 560L);
    }

    private TrackSnapshot buildSnapshot(MediaController controller) {
        TrackSnapshot snapshot = buildMetadataSnapshot(controller);
        Bitmap artwork = snapshot.artwork;
        if (!snapshot.artworkUri.isEmpty()) {
            Bitmap uriArtwork = artworkCache.get(snapshot.artworkUri);
            if (isHigherResolutionArtwork(uriArtwork, artwork)) {
                artwork = uriArtwork;
            } else if (uriArtwork == null) {
                requestArtworkLoad(controller, snapshot.artworkUri);
            }
        }
        if (artwork == snapshot.artwork) return snapshot;
        return new TrackSnapshot(snapshot.title, snapshot.artist, snapshot.album,
                snapshot.packageName, snapshot.mediaId, snapshot.isrc, snapshot.durationMs,
                snapshot.positionMs, snapshot.lastPositionUpdateElapsedMs, snapshot.playbackSpeed,
                snapshot.playing, artwork, snapshot.artworkUri, snapshot.spotifyAutomix, snapshot.spotifyContextKnown,
                snapshot.automixFadeInStartMs, snapshot.automixFadeInCueMs, snapshot.automixFadeOverlapMs);
    }

    private static TrackSnapshot buildMetadataSnapshot(MediaController controller) {
        MediaMetadata metadata = controller.getMetadata();
        PlaybackState state = controller.getPlaybackState();
        boolean playing = state != null && (
                state.getState() == PlaybackState.STATE_PLAYING
                        || state.getState() == PlaybackState.STATE_BUFFERING
        );
        long position = state == null ? 0L : Math.max(0L, state.getPosition());
        long updateTime = state == null || state.getLastPositionUpdateTime() <= 0L
                ? SystemClock.elapsedRealtime()
                : state.getLastPositionUpdateTime();
        float speed = state == null || state.getPlaybackSpeed() <= 0f ? 1f : state.getPlaybackSpeed();

        String title = firstNonEmpty(
                metadataString(metadata, MediaMetadata.METADATA_KEY_TITLE),
                metadataString(metadata, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        );
        String artist = firstNonEmpty(
                metadataString(metadata, MediaMetadata.METADATA_KEY_ARTIST),
                firstNonEmpty(
                        metadataString(metadata, MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
                        metadataString(metadata, MediaMetadata.METADATA_KEY_AUTHOR)
                )
        );
        String album = metadataString(metadata, MediaMetadata.METADATA_KEY_ALBUM);
        String mediaId = firstNonEmpty(
                metadataString(metadata, MediaMetadata.METADATA_KEY_MEDIA_ID),
                metadataString(metadata, MediaMetadata.METADATA_KEY_MEDIA_URI)
        );
        String isrc = findIsrc(metadata);
        long duration = metadata == null ? 0L : Math.max(0L, metadata.getLong(MediaMetadata.METADATA_KEY_DURATION));
        Bitmap artwork = firstNonNull(
                metadataBitmap(metadata, MediaMetadata.METADATA_KEY_ALBUM_ART),
                firstNonNull(
                        metadataBitmap(metadata, MediaMetadata.METADATA_KEY_ART),
                        firstNonNull(
                                metadataBitmap(metadata, MediaMetadata.METADATA_KEY_DISPLAY_ICON),
                                descriptionIconBitmap(metadata)
                        )
                )
        );
        String artworkUri = firstNonEmpty(
                metadataString(metadata, MediaMetadata.METADATA_KEY_ALBUM_ART_URI),
                firstNonEmpty(
                        metadataString(metadata, MediaMetadata.METADATA_KEY_ART_URI),
                        firstNonEmpty(
                                metadataString(metadata, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI),
                                descriptionIconUri(metadata)
                        )
                )
        );
        SpotifyAutomixMetadata automix = spotifyAutomixMetadata(controller, metadata);

        return new TrackSnapshot(
                title,
                artist,
                album,
                controller.getPackageName(),
                mediaId,
                isrc,
                duration,
                position,
                updateTime,
                speed,
                playing,
                artwork,
                artworkUri,
                automix.enabled,
                automix.contextKnown,
                automix.fadeInStartMs,
                automix.fadeInCueMs,
                automix.fadeOverlapMs
        );
    }

    private void publish(TrackSnapshot snapshot) {
        latestPlayerSnapshot = snapshot;
        if (lyricsSearchSnapshot == null) latestSnapshot = snapshot;
        MAIN.post(() -> {
            if (snapshot != null && !isListening()) return;
            if (shortcutOverlayController != null) {
                shortcutOverlayController.update(snapshot);
            }
            if (lyricsSearchSnapshot != null) {
                // A player takes over from a searched song only by starting a song of its own.
                if (snapshot == null || !snapshot.playing
                        || snapshot.stableKey().equals(lyricsSearchHeldPlayerKey)) return;
                lyricsSearchSnapshot = null;
                MAIN.removeCallbacks(LYRICS_SEARCH_END);
                latestSnapshot = snapshot;
            }
            for (Listener listener : LISTENERS) {
                listener.onNowPlayingChanged(snapshot);
            }
        });
    }

    private void requestArtworkLoad(MediaController controller, String artworkUri) {
        if (controller == null || artworkUri == null || artworkUri.trim().isEmpty() || artworkExecutor.isShutdown()) {
            return;
        }
        String cacheKey = artworkUri.trim();
        if (!artworkLoading.add(cacheKey)) {
            return;
        }

        try {
            artworkExecutor.execute(() -> {
                Bitmap bitmap = loadArtworkBitmap(cacheKey);
                if (bitmap != null && !bitmap.isRecycled()) {
                    if (artworkCache.size() > 24) {
                        artworkCache.clear();
                    }
                    artworkCache.put(cacheKey, bitmap);
                }
                artworkLoading.remove(cacheKey);
                if (bitmap != null) {
                    MAIN.post(() -> {
                        if (isListening() && activeController == controller) publish(buildSnapshot(controller));
                    });
                }
            });
        } catch (RuntimeException ignored) {
            artworkLoading.remove(cacheKey);
        }
    }

    private boolean isHigherResolutionArtwork(Bitmap candidate, Bitmap current) {
        if (candidate == null || candidate.isRecycled()) {
            return false;
        }
        if (current == null || current.isRecycled()) {
            return true;
        }
        long candidateArea = (long) candidate.getWidth() * candidate.getHeight();
        long currentArea = (long) current.getWidth() * current.getHeight();
        return candidateArea > currentArea;
    }

    private Bitmap loadArtworkBitmap(String artworkUri) {
        String safeUri = artworkUri == null ? "" : artworkUri.trim();
        if (safeUri.isEmpty()) {
            return null;
        }
        if (safeUri.startsWith("spotify:image:")) {
            String imageId = safeUri.substring("spotify:image:".length()).trim();
            if (!imageId.isEmpty()) {
                return loadHttpBitmap("https://i.scdn.co/image/" + imageId);
            }
        }

        Uri uri;
        try {
            uri = Uri.parse(safeUri);
        } catch (Exception ignored) {
            return null;
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if ("http".equals(scheme) || "https".equals(scheme)) {
            return loadHttpBitmap(safeUri);
        }

        try (InputStream stream = getContentResolver().openInputStream(uri)) {
            return stream == null ? null : BitmapFactory.decodeStream(stream);
        } catch (Exception ignored) {
            return null;
        }
    }

    private Bitmap loadHttpBitmap(String urlValue) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(urlValue);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(7000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "ivLyrics-Android/0.1");
            try (InputStream stream = connection.getInputStream()) {
                return BitmapFactory.decodeStream(stream);
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String findIsrc(MediaMetadata metadata) {
        if (metadata == null) {
            return "";
        }

        for (String key : metadata.keySet()) {
            String normalizedKey = key == null ? "" : key.toLowerCase(Locale.ROOT);
            String value = "";
            if (normalizedKey.contains("isrc")) {
                value = metadataString(metadata, key);
                String normalized = TrackSnapshot.normalizeIsrc(value);
                if (!normalized.isEmpty()) {
                    return normalized;
                }
            }
            if (value.isEmpty() && isStringMetadataKey(key)) {
                value = metadataString(metadata, key);
            }
            if (value != null) {
                Matcher matcher = ISRC_PATTERN.matcher(value);
                if (matcher.find()) {
                    String normalized = TrackSnapshot.normalizeIsrc(matcher.group());
                    if (!normalized.isEmpty()) {
                        return normalized;
                    }
                }
            }
        }
        return "";
    }

    private static String metadataString(MediaMetadata metadata, String key) {
        if (metadata == null || key == null) {
            return "";
        }
        try {
            CharSequence value = metadata.getText(key);
            return value == null ? "" : value.toString().trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static SpotifyAutomixMetadata spotifyAutomixMetadata(
            MediaController controller,
            MediaMetadata metadata
    ) {
        Bundle extras = controller == null ? null : controller.getExtras();
        PlaybackState state = controller == null ? null : controller.getPlaybackState();
        Bundle playbackExtras = state == null ? null : state.getExtras();
        if (playbackExtras != null && !playbackExtras.isEmpty()) {
            Bundle combined = new Bundle();
            if (extras != null) combined.putAll(extras);
            combined.putAll(playbackExtras);
            extras = combined;
        }
        String productType = firstNamedPlaybackValue(
                metadata,
                extras,
                "agentic_product_type"
        );
        String itemAutomixMode = firstNamedPlaybackValue(
                metadata,
                extras,
                "audio.automix_mode"
        );
        String contextAutomixMode = firstNamedPlaybackValue(
                metadata,
                extras,
                "automix.mode"
        );
        String lexiconSetType = firstNamedPlaybackValue(
                metadata,
                extras,
                "lexicon_set_type"
        );
        String mixerEnabled = firstNamedPlaybackValue(
                metadata,
                extras,
                "mixer_enabled"
        );
        String contextTitle = firstNonEmpty(
                firstNamedPlaybackValue(metadata, extras, "context_title"),
                firstNamedPlaybackValue(metadata, extras, "context_description")
        );
        String contextUri = firstNonEmpty(
                firstNamedPlaybackValue(metadata, extras, "context_uri"),
                firstNamedPlaybackValue(metadata, extras, "context.uri")
        );
        CharSequence queueTitleValue = controller == null ? null : controller.getQueueTitle();
        String queueTitle = queueTitleValue == null
                ? ""
                : queueTitleValue.toString().trim().toLowerCase(Locale.ROOT);
        String normalizedProductType = productType.toLowerCase(Locale.ROOT);
        String normalizedItemAutomixMode = itemAutomixMode.toLowerCase(Locale.ROOT);
        String normalizedContextAutomixMode = contextAutomixMode.toLowerCase(Locale.ROOT);
        String normalizedLexiconSetType = lexiconSetType.toLowerCase(Locale.ROOT);
        boolean enabled =
                "dj".equals(normalizedProductType)
                || "your_dj".equals(normalizedLexiconSetType)
                || isEnabledAutomixMode(normalizedItemAutomixMode)
                || isEnabledAutomixMode(normalizedContextAutomixMode)
                || "true".equalsIgnoreCase(mixerEnabled)
                || isSpotifyDjContext(contextTitle, contextUri)
                || "dj".equals(queueTitle)
                || "spotify dj".equals(queueTitle);
        return new SpotifyAutomixMetadata(
                enabled,
                enabled || !contextTitle.isEmpty() || !contextUri.isEmpty(),
                namedPlaybackLong(metadata, extras, "audio.fade_in_start_time"),
                namedPlaybackLong(metadata, extras, "automix.fade_in_cuepoint.position"),
                namedPlaybackLong(metadata, extras, "audio.fade_overlap")
        );
    }

    private static boolean isEnabledAutomixMode(String value) {
        return value != null
                && !value.isEmpty()
                && !"off".equals(value)
                && !"none".equals(value);
    }

    private static boolean isSpotifyDjContext(String title, String uri) {
        String normalizedTitle = title == null
                ? ""
                : title.trim().toLowerCase(Locale.ROOT);
        if ("dj".equals(normalizedTitle) || "spotify dj".equals(normalizedTitle)) {
            return true;
        }
        return uri != null && uri.toLowerCase(Locale.ROOT)
                .contains(SPOTIFY_DJ_PLAYLIST_ID.toLowerCase(Locale.ROOT));
    }

    private static long namedPlaybackLong(
            MediaMetadata metadata,
            Bundle extras,
            String targetKey
    ) {
        String value = firstNamedPlaybackValue(metadata, extras, targetKey);
        if (value.isEmpty()) {
            return 0L;
        }
        try {
            return Math.max(0L, Long.parseLong(value));
        } catch (NumberFormatException ignored) {
            try {
                return Math.max(0L, Math.round(Double.parseDouble(value)));
            } catch (NumberFormatException ignoredAgain) {
                return 0L;
            }
        }
    }

    private static String firstNamedPlaybackValue(
            MediaMetadata metadata,
            Bundle extras,
            String targetKey
    ) {
        if (metadata != null) {
            for (String key : metadata.keySet()) {
                if (!playbackMetadataKeyMatches(key, targetKey)) {
                    continue;
                }
                String text = metadataString(metadata, key);
                if (!text.isEmpty()) {
                    return text;
                }
                try {
                    long value = metadata.getLong(key);
                    if (value != 0L) {
                        return String.valueOf(value);
                    }
                } catch (RuntimeException ignored) {
                }
            }
        }
        if (extras != null) {
            for (String key : extras.keySet()) {
                if (!playbackMetadataKeyMatches(key, targetKey)) {
                    continue;
                }
                Object value = extras.get(key);
                if (value != null) {
                    return String.valueOf(value).trim();
                }
            }
        }
        return "";
    }

    private static boolean playbackMetadataKeyMatches(String key, String targetKey) {
        String normalizedKey = key == null ? "" : key.trim().toLowerCase(Locale.ROOT);
        String normalizedTarget = targetKey == null ? "" : targetKey.trim().toLowerCase(Locale.ROOT);
        return normalizedKey.equals(normalizedTarget)
                || normalizedKey.endsWith("." + normalizedTarget)
                || normalizedKey.endsWith("/" + normalizedTarget)
                || normalizedKey.endsWith(":" + normalizedTarget);
    }

    private static final class SpotifyAutomixMetadata {
        final boolean enabled;
        final boolean contextKnown;
        final long fadeInStartMs;
        final long fadeInCueMs;
        final long fadeOverlapMs;

        SpotifyAutomixMetadata(
                boolean enabled,
                boolean contextKnown,
                long fadeInStartMs,
                long fadeInCueMs,
                long fadeOverlapMs
        ) {
            this.enabled = enabled;
            this.contextKnown = contextKnown;
            this.fadeInStartMs = fadeInStartMs;
            this.fadeInCueMs = fadeInCueMs;
            this.fadeOverlapMs = fadeOverlapMs;
        }
    }

    private static boolean isStringMetadataKey(String key) {
        if (key == null) {
            return false;
        }
        switch (key) {
            case MediaMetadata.METADATA_KEY_TITLE:
            case MediaMetadata.METADATA_KEY_ARTIST:
            case MediaMetadata.METADATA_KEY_ALBUM:
            case MediaMetadata.METADATA_KEY_ALBUM_ARTIST:
            case MediaMetadata.METADATA_KEY_AUTHOR:
            case MediaMetadata.METADATA_KEY_WRITER:
            case MediaMetadata.METADATA_KEY_COMPOSER:
            case MediaMetadata.METADATA_KEY_COMPILATION:
            case MediaMetadata.METADATA_KEY_DATE:
            case MediaMetadata.METADATA_KEY_GENRE:
            case MediaMetadata.METADATA_KEY_MEDIA_ID:
            case MediaMetadata.METADATA_KEY_MEDIA_URI:
            case MediaMetadata.METADATA_KEY_DISPLAY_TITLE:
            case MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE:
            case MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION:
                return true;
            default:
                return false;
        }
    }

    private static Bitmap metadataBitmap(MediaMetadata metadata, String key) {
        if (metadata == null || key == null) {
            return null;
        }
        try {
            return metadata.getBitmap(key);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Bitmap descriptionIconBitmap(MediaMetadata metadata) {
        if (metadata == null) {
            return null;
        }
        try {
            MediaDescription description = metadata.getDescription();
            return description == null ? null : description.getIconBitmap();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String descriptionIconUri(MediaMetadata metadata) {
        if (metadata == null) {
            return "";
        }
        try {
            MediaDescription description = metadata.getDescription();
            Uri uri = description == null ? null : description.getIconUri();
            return uri == null ? "" : uri.toString().trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String firstNonEmpty(String first, String second) {
        if (first != null && !first.trim().isEmpty()) {
            return first.trim();
        }
        return second == null ? "" : second.trim();
    }

    private static <T> T firstNonNull(T first, T second) {
        return first != null ? first : second;
    }
}
