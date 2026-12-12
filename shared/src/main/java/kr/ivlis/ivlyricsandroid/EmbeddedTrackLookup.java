package kr.ivlis.ivlyricsandroid;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;

/** Resolve only exact Spotify track IDs when the host supplies no recording ID. */
final class EmbeddedTrackLookup {
    private static final Pattern TRACK_ID = Pattern.compile("[A-Za-z0-9]{22}");
    private static final long MISS_RETRY_MS = 60_000;
    private final Map<String, Long> misses = new LinkedHashMap<String, Long>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > 128;
        }
    };

    interface Fetch { String read(String trackId) throws IOException; }

    synchronized boolean canLookup(String trackId, long now) {
        if (trackId == null || !TRACK_ID.matcher(trackId).matches()) return false;
        Long retryAfter = misses.get(trackId);
        return retryAfter == null || now >= retryAfter;
    }

    String resolve(String trackId, long now, Fetch fetch) throws IOException, JSONException {
        if (!canLookup(trackId, now)) return "";
        String isrc;
        try {
            JSONObject response = new JSONObject(fetch.read(trackId));
            RequestCancellation.check();
            isrc = trackId.equals(response.optString("trackId"))
                    ? TrackSnapshot.normalizeIsrc(response.optString("isrc", "")) : "";
        } catch (IOException | JSONException e) {
            // A skip can disconnect the socket. Do not penalize this track on replay.
            RequestCancellation.check();
            synchronized (this) { misses.put(trackId, now + MISS_RETRY_MS); }
            throw e;
        }
        synchronized (this) {
            if (isrc.isEmpty()) misses.put(trackId, now + MISS_RETRY_MS);
            else misses.remove(trackId);
        }
        return isrc;
    }
}
