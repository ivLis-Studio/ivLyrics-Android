package kr.ivlis.ivlyricsandroid;

import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Observes already-decoded native track metadata; never requests or reads credentials. */
public final class SpotifyMetadataBridge {
    private static final String TAG = "ivLyricsMetadata";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean MERGE_PENDING = new AtomicBoolean();
    private static final Map<String, String> ISRC = new LinkedHashMap<String, String>(32, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> entry) { return size() > 256; }
    };
    private static final Map<MediaController, MediaController.Callback> CONTROLLERS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final AtomicBoolean OBSERVING_PLAYER = new AtomicBoolean();

    private SpotifyMetadataBridge() {}

    public static void onMetadataClient(Object client) {
        SpotifyNativeMetadataClient.attach(client);
        observePlayer();
    }

    private static void observePlayer() {
        if (OBSERVING_PLAYER.compareAndSet(false, true)) {
            NowPlayingService.hostIsrcs = SpotifyMetadataBridge::knownIsrc;
            MAIN.post(() -> NowPlayingService.register(snapshot -> scheduleMerge()));
        }
    }

    private static String knownIsrc(String mediaId) {
        String isrc;
        synchronized (ISRC) { isrc = ISRC.get(NativeTrackIdentity.canonicalUri(mediaId)); }
        return isrc == null ? "" : isrc;
    }

    public static void onMediaSession(MediaSession session) {
        if (session == null) return;
        observePlayer();
        MediaController controller = session.getController();
        // Source bridge attachment is queued on MAIN. Register after it, and let its snapshot publication settle.
        MAIN.post(() -> {
            synchronized (CONTROLLERS) {
                if (CONTROLLERS.containsKey(controller)) return;
                MediaController.Callback callback = new MediaController.Callback() {
                    @Override public void onMetadataChanged(MediaMetadata metadata) { MAIN.post(SpotifyMetadataBridge::scheduleMerge); }
                    @Override public void onSessionDestroyed() { CONTROLLERS.remove(controller); }
                };
                CONTROLLERS.put(controller, callback);
                controller.registerCallback(callback, MAIN);
            }
            MAIN.post(SpotifyMetadataBridge::scheduleMerge);
        });
    }

    public static void onTrackMetadata(Object track, boolean compactClassic) {
        if (track == null) return;
        try {
            if (cache(NativeTrackIdentity.fromProto(track, compactClassic), "")) scheduleMerge();
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Public track identifier parse failed: " + error.getClass().getSimpleName());
        }
    }

    /** Nested protobuf messages are decoded without invoking Metadata.Track's static parser. */
    public static void onMetadataBatch(Object response) {
        boolean changed = false;
        try {
            for (Object item : (Iterable<?>) NativeTrackIdentity.field(response, "items_")) {
                if (((Integer) NativeTrackIdentity.field(item, "itemCase_")) == 4) {
                    try {
                        Object track = NativeTrackIdentity.field(item, "item_");
                        if (track != null) changed |= cache(NativeTrackIdentity.fromProto(track), "");
                    } catch (ReflectiveOperationException | RuntimeException error) {
                        Log.w(TAG, "Public track identifier parse failed: " + error.getClass().getSimpleName());
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Public metadata batch parse failed: " + error.getClass().getSimpleName());
        } finally {
            // A native response may contain hundreds of unrelated tracks. Commit its
            // cache updates before scheduling one lookup against the latest player.
            if (changed) scheduleMerge();
        }
    }

    static boolean onRequestedTrackV4(String requestUri, Object track) throws ReflectiveOperationException {
        return onRequestedTrackV4(requestUri, track, null);
    }

    static boolean onRequestedTrackV4(String requestUri, Object track, Class<?> externalIdType)
            throws ReflectiveOperationException {
        NativeTrackIdentity identity = NativeTrackIdentity.fromTrackV4(track, externalIdType);
        if (identity == null) return false;
        // The native response envelope was matched to requestUri before accepting a relinked GID.
        if (cache(identity, requestUri)) scheduleMerge();
        return true;
    }

    private static boolean cache(NativeTrackIdentity identity, String requestedUri) {
        if (identity == null) return false;
        synchronized (ISRC) {
            boolean changed = !identity.isrc.equals(ISRC.put(identity.uri, identity.isrc));
            String alias = NativeTrackIdentity.canonicalUri(requestedUri);
            if (!alias.isEmpty()) changed |= !identity.isrc.equals(ISRC.put(alias, identity.isrc));
            return changed;
        }
    }

    private static void scheduleMerge() {
        if (!MERGE_PENDING.compareAndSet(false, true)) return;
        MAIN.post(() -> {
            MERGE_PENDING.set(false);
            mergeCurrent();
        });
    }

    public static void onContextTrack(String trackUri, Map<String, String> metadata) {
        String uri = NativeTrackIdentity.canonicalUri(trackUri);
        if (uri.isEmpty()) return;
        String nativeIsrc = NativeTrackIdentity.normalizedIsrc(metadata == null ? null : metadata.get("isrc"));
        // A card can arrive before MediaSession switches to this URI. Keep its exact
        // identity for the later snapshot, without enriching the previous song.
        if (!nativeIsrc.isEmpty()) {
            synchronized (ISRC) { ISRC.put(uri, nativeIsrc); }
        }
        observePlayer();
        MAIN.post(() -> {
            TrackSnapshot current = NowPlayingService.getLatestSnapshot();
            if (current == null) return;
            String currentUri = NativeTrackIdentity.canonicalUri(current.mediaId);
            // A matching title/artist does not prove the same recording or album edition.
            if (!uri.equals(currentUri)) return;
            mergeCurrent();
        });
    }

    private static void mergeCurrent() {
        TrackSnapshot current = NowPlayingService.getLatestSnapshot();
        if (current == null) { SpotifyNativeMetadataClient.request("", false); return; }
        String uri = NativeTrackIdentity.canonicalUri(current.mediaId);
        if (uri.isEmpty()) { SpotifyNativeMetadataClient.request("", false); return; }
        String isrc;
        synchronized (ISRC) { isrc = ISRC.get(uri); }
        SpotifyNativeMetadataClient.request(uri, !current.isrc.isEmpty() || isrc != null);
        if (isrc == null || isrc.equals(current.isrc)) return;
        NowPlayingService.enrichEmbeddedIsrc(current.mediaId, isrc);
        Log.i(TAG, "Matched native ISRC to the current Spotify track");
    }
}
