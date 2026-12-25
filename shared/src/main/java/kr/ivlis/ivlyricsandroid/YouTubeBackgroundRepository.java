package kr.ivlis.ivlyricsandroid;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONObject;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Collections;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class YouTubeBackgroundRepository {
    private static final String PREFS_NAME = "youtube_background_cache";
    private static final String YOUTUBE_ENDPOINT = "https://ivlis.kr/ivLyrics/openvideo/youtube";
    private static final String SPOTIFY_ORIGIN = "https://xpui.app.spotify.com";
    private static final String SPOTIFY_REFERER = "https://xpui.app.spotify.com/";
    private static final long MISS_RETRY_MS = 60_000L;
    private static final int MAX_REMEMBERED_MISSES = 16;

    private final Context appContext;
    private final SharedPreferences cachePrefs;
    private final SharedPreferences selections;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final String clientVersion;
    private volatile String latestRequestKey = "";
    /**
     * Requests that found no video, with their time. The page asks again whenever lyrics, metadata or
     * settings change, and the server searches several sites anew for every such request.
     */
    private final Map<String, Long> misses = Collections.synchronizedMap(new LinkedHashMap<String, Long>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > MAX_REMEMBERED_MISSES;
        }
    });

    YouTubeBackgroundRepository(Context context) {
        appContext = context.getApplicationContext();
        cachePrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        selections = appContext.getSharedPreferences("youtube_background_selections", Context.MODE_PRIVATE);
        clientVersion = resolveClientVersion(appContext);
    }

    void load(
            String requestKey,
            TrackSnapshot track,
            LyricsResult lyricsResult,
            Callback callback
    ) {
        String safeRequestKey = requestKey == null ? "" : requestKey;
        if (track == null || lyricsResult == null) {
            notifyError(callback, safeRequestKey, "youtube background: missing track metadata");
            return;
        }
        VideoInfo selected = selectedVideo(track.stableKey());
        if (selected != null) {
            notifyLoaded(callback, safeRequestKey, selected, true);
            return;
        }
        String isrc = firstNonEmpty(lyricsResult.isrc, track.isrc);
        if (isrc.isEmpty()) {
            notifyError(callback, safeRequestKey, "youtube background: missing ISRC");
            return;
        }
        String spotifyTrackId = firstNonEmpty(lyricsResult.spotifyTrackId, track.trackId);
        latestRequestKey = safeRequestKey;
        executor.execute(() -> {
            // The page only takes the answer of its latest request, so a skipped song needs no lookup.
            if (!safeRequestKey.equals(latestRequestKey)) return;
            String requestUrl = "";
            try {
                VideoInfo cached = readCache(isrc);
                if (cached != null) {
                    notifyLoaded(callback, safeRequestKey, cached, true);
                    return;
                }

                Uri.Builder builder = Uri.parse(YOUTUBE_ENDPOINT).buildUpon()
                        .appendQueryParameter("isrc", isrc)
                        .appendQueryParameter("useCommunity", "true")
                        .appendQueryParameter("client", "ivLyrics")
                        .appendQueryParameter("clientVersion", clientVersion)
                        .appendQueryParameter("requestVersion", "2");
                if (!spotifyTrackId.isEmpty()) {
                    builder.appendQueryParameter("trackId", spotifyTrackId);
                }
                if (!track.title.isEmpty()) {
                    builder.appendQueryParameter("trackName", track.title);
                }
                if (!track.artist.isEmpty()) {
                    builder.appendQueryParameter("trackArtists", track.artist);
                }
                if (!track.album.isEmpty()) {
                    builder.appendQueryParameter("album", track.album);
                }

                requestUrl = builder.build().toString();
                Long missedAt = misses.get(requestUrl);
                if (missedAt != null && SystemClock.elapsedRealtime() - missedAt < MISS_RETRY_MS) {
                    notifyError(callback, safeRequestKey, "youtube background: video not found");
                    return;
                }
                notifyLog(callback, safeRequestKey, "youtube background request: isrc=" + isrc
                        + (spotifyTrackId.isEmpty() ? "" : " / trackId=" + spotifyTrackId));
                JSONObject response = new JSONObject(get(requestUrl));
                if (!response.optBoolean("success", false)) {
                    notifyError(callback, safeRequestKey, "youtube background: video not found");
                    return;
                }
                JSONObject data = response.optJSONObject("data");
                VideoInfo info = VideoInfo.fromJson(isrc, data);
                if (info == null || info.youtubeVideoId.isEmpty()) {
                    notifyError(callback, safeRequestKey, "youtube background: invalid response");
                    return;
                }
                writeCache(info);
                notifyLoaded(callback, safeRequestKey, info, false);
            } catch (Exception error) {
                if (error instanceof NotFoundException) misses.put(requestUrl, SystemClock.elapsedRealtime());
                notifyError(callback, safeRequestKey, "youtube background failed: " + error.getMessage());
            }
        });
    }

    VideoInfo selectedVideo(String trackKey) {
        try {
            VideoInfo info = VideoInfo.fromJson("", new JSONObject(selections.getString(trackKey, "")));
            return info == null || info.youtubeVideoId.isEmpty() ? null : info;
        } catch (Exception ignored) { return null; }
    }

    void selectVideo(String trackKey, VideoInfo info) {
        if (trackKey == null || trackKey.isEmpty()) return;
        if (info == null) { selections.edit().remove(trackKey).apply(); return; }
        if (info.youtubeVideoId.isEmpty()) return;
        try { selections.edit().putString(trackKey, info.toJson().toString()).apply(); }
        catch (Exception ignored) { }
    }

    void loadCommunityVideos(String isrc, TrackSnapshot track,
            java.util.function.BiConsumer<List<VideoInfo>, String> callback) {
        executor.execute(() -> {
            try {
                if (TrackSnapshot.normalizeIsrc(isrc).isEmpty()) throw new IOException("Missing ISRC");
                String url = Uri.parse("https://ivlis.kr/ivLyrics/openvideo/community").buildUpon()
                        .appendQueryParameter("isrc", isrc)
                        .appendQueryParameter("trackId", track.trackId)
                        .appendQueryParameter("title", track.title)
                        .appendQueryParameter("artist", track.artist)
                        .appendQueryParameter("album", track.album)
                        .appendQueryParameter("requestVersion", "2")
                        .build().toString();
                JSONObject response = new JSONObject(get(url));
                if (!response.optBoolean("success")) throw new IOException("Video lookup failed");
                JSONObject data = response.optJSONObject("data");
                JSONArray videos = data == null ? null : data.optJSONArray("videos");
                List<VideoInfo> choices = new ArrayList<>();
                java.util.Set<String> ids = new java.util.HashSet<>();
                for (int index = 0; videos != null && index < videos.length(); index++) {
                    VideoInfo info = VideoInfo.fromJson(isrc, videos.optJSONObject(index));
                    if (info != null && !info.youtubeVideoId.isEmpty() && ids.add(info.youtubeVideoId)) choices.add(info);
                }
                mainHandler.post(() -> callback.accept(choices, null));
            } catch (Exception error) {
                mainHandler.post(() -> callback.accept(Collections.emptyList(), "Video lookup failed"));
            }
        });
    }

    void shutdown() {
        executor.shutdownNow();
    }

    void clearCache() {
        misses.clear();
        cachePrefs.edit().clear().apply();
    }

    void clearCacheForIsrc(String isrc) {
        misses.clear();
        String key = TrackSnapshot.normalizeIsrc(isrc);
        if (!key.isEmpty()) {
            cachePrefs.edit().remove(key).apply();
        }
    }

    private VideoInfo readCache(String isrc) {
        String key = TrackSnapshot.normalizeIsrc(isrc);
        if (key.isEmpty()) {
            return null;
        }
        String raw = cachePrefs.getString(key, "");
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            JSONObject object = new JSONObject(raw);
            return VideoInfo.fromJson(key, object);
        } catch (Exception ignored) {
            cachePrefs.edit().remove(key).apply();
            return null;
        }
    }

    private void writeCache(VideoInfo info) {
        if (info == null || info.isrc.isEmpty() || info.youtubeVideoId.isEmpty()) {
            return;
        }
        try {
            JSONObject object = info.toJson();
            object.put("cachedAt", System.currentTimeMillis());
            cachePrefs.edit().putString(info.isrc, object.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private String get(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(16_000);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("Origin", SPOTIFY_ORIGIN);
        connection.setRequestProperty("Referer", SPOTIFY_REFERER);
        connection.setRequestProperty("X-ivLyrics-Client", "ivLyrics");
        connection.setRequestProperty("X-ivLyrics-Request-Version", "2");
        connection.setRequestProperty("X-ivLyrics-Client-Version", clientVersion);
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
        String body = readAll(stream);
        connection.disconnect();
        if (code < 200 || code >= 300) {
            String message = "HTTP " + code + (body.isEmpty() ? "" : ": " + body);
            throw code == 404 ? new NotFoundException(message) : new IOException(message);
        }
        return body;
    }

    private static final class NotFoundException extends IOException {
        NotFoundException(String message) {
            super(message);
        }
    }

    private static String readAll(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }

    private static String firstNonEmpty(String first, String second) {
        String safeFirst = first == null ? "" : first.trim();
        if (!safeFirst.isEmpty()) {
            return safeFirst;
        }
        return second == null ? "" : second.trim();
    }

    @SuppressWarnings("deprecation")
    private static String resolveClientVersion(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info == null || info.versionName == null || info.versionName.trim().isEmpty()
                    ? "unknown"
                    : info.versionName.trim();
        } catch (Exception ignored) {
            return "unknown";
        }
    }

    private void notifyLoaded(Callback callback, String requestKey, VideoInfo info, boolean fromCache) {
        if (callback == null) {
            return;
        }
        mainHandler.post(() -> callback.onYouTubeBackgroundLoaded(requestKey, info, fromCache));
    }

    private void notifyError(Callback callback, String requestKey, String message) {
        if (callback == null) {
            return;
        }
        mainHandler.post(() -> callback.onYouTubeBackgroundError(requestKey, message));
    }

    private void notifyLog(Callback callback, String requestKey, String message) {
        if (callback == null) {
            return;
        }
        mainHandler.post(() -> callback.onYouTubeBackgroundLog(requestKey, message));
    }

    interface Callback {
        void onYouTubeBackgroundLoaded(String requestKey, VideoInfo info, boolean fromCache);

        void onYouTubeBackgroundError(String requestKey, String message);

        void onYouTubeBackgroundLog(String requestKey, String message);
    }

    static final class VideoInfo {
        final String isrc;
        final String spotifyTrackId;
        final String youtubeVideoId;
        final String youtubeTitle;
        final boolean hasCaptionStartTime;
        final double captionStartTimeSeconds;
        final boolean autoGenerated;
        final String submitterId;

        VideoInfo(
                String isrc,
                String spotifyTrackId,
                String youtubeVideoId,
                String youtubeTitle,
                boolean hasCaptionStartTime,
                double captionStartTimeSeconds,
                boolean autoGenerated,
                String submitterId
        ) {
            this.isrc = TrackSnapshot.normalizeIsrc(isrc);
            this.spotifyTrackId = spotifyTrackId == null ? "" : spotifyTrackId.trim();
            this.youtubeVideoId = validYouTubeId(youtubeVideoId) ? youtubeVideoId.trim() : "";
            this.youtubeTitle = youtubeTitle == null ? "" : youtubeTitle.trim();
            this.hasCaptionStartTime = hasCaptionStartTime;
            this.captionStartTimeSeconds = hasCaptionStartTime && Double.isFinite(captionStartTimeSeconds) ? Math.max(0d, captionStartTimeSeconds) : 0d;
            this.autoGenerated = autoGenerated;
            this.submitterId = submitterId == null ? "" : submitterId.trim();
        }

        static VideoInfo fromJson(String fallbackIsrc, JSONObject object) {
            if (object == null) {
                return null;
            }
            String captionKey = object.has("captionStartTime") ? "captionStartTime" : "startTime";
            boolean hasCaption = object.has(captionKey) && !object.isNull(captionKey);
            return new VideoInfo(
                    firstNonEmpty(text(object, "isrc"), fallbackIsrc),
                    firstNonEmpty(text(object, "spotifyTrackId"), text(object, "trackId")),
                    firstNonEmpty(text(object, "youtubeVideoId"), text(object, "videoId")),
                    firstNonEmpty(text(object, "youtubeTitle"), text(object, "title")),
                    hasCaption,
                    hasCaption ? object.optDouble(captionKey, 0d) : 0d,
                    object.optBoolean("isAutoGenerated", false),
                    text(object, "submitterId")
            );
        }

        /**
         * The server sends null for an unknown title or track ID. Android's optString returns the text "null"
         * for it, which earlier versions also stored with the chosen video.
         */
        private static String text(JSONObject object, String key) {
            String value = object.optString(key, "");
            return "null".equals(value) ? "" : value;
        }

        JSONObject toJson() throws Exception {
            JSONObject object = new JSONObject();
            object.put("isrc", isrc);
            object.put("spotifyTrackId", spotifyTrackId);
            object.put("youtubeVideoId", youtubeVideoId);
            object.put("youtubeTitle", youtubeTitle);
            if (hasCaptionStartTime) {
                object.put("captionStartTime", captionStartTimeSeconds);
            }
            object.put("isAutoGenerated", autoGenerated);
            object.put("submitterId", submitterId);
            return object;
        }

        VideoInfo withManualTiming(long firstLyricMs) {
            boolean needsAnchor = !hasCaptionStartTime || isAutoMatchedUnknownCaptionStart();
            if (needsAnchor && firstLyricMs < 0L) return null;
            return new VideoInfo(isrc, spotifyTrackId, youtubeVideoId, youtubeTitle, true,
                    needsAnchor ? firstLyricMs / 1000d : captionStartTimeSeconds, false, submitterId);
        }

        boolean isAutoMatchedUnknownCaptionStart() {
            return autoGenerated && hasCaptionStartTime && Math.abs(captionStartTimeSeconds) < 0.001d;
        }

        private static boolean validYouTubeId(String value) {
            return value != null && value.trim().matches("[A-Za-z0-9_-]{11}");
        }
    }
}
