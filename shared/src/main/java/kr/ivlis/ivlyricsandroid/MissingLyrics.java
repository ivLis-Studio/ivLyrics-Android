package kr.ivlis.ivlyricsandroid;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Songs without lyrics and the providers that said so. A new release often gets its lyrics within hours, an
 * old song hardly ever does. The answers therefore count for as long as the song is known to be without
 * lyrics, but at least half an hour and at most a day.
 */
final class MissingLyrics {
    private static final int MAX_SONGS = 300;
    private static final long MIN_KEEP_MS = 30L * 60L * 1_000L;
    private static final long MAX_KEEP_MS = 24L * 60L * 60L * 1_000L;

    static final class Answer {
        final LyricsResult result;
        final Set<String> providers;
        final long sinceMs;
        final long askedAtMs;

        Answer(LyricsResult result, Set<String> providers, long sinceMs, long askedAtMs) {
            this.result = result;
            this.providers = providers;
            this.sinceMs = sinceMs;
            this.askedAtMs = askedAtMs;
        }
    }

    private final Map<String, Answer> songs = new LinkedHashMap<String, Answer>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Answer> eldest) {
            return size() > MAX_SONGS;
        }
    };

    /** The answers for this song, or null once the providers have to be asked again. */
    synchronized Answer find(String trackKey) {
        Answer answer = songs.get(trackKey);
        if (answer == null) return null;
        long age = System.currentTimeMillis() - answer.askedAtMs;
        long keepMs = Math.min(Math.max(answer.askedAtMs - answer.sinceMs, MIN_KEEP_MS), MAX_KEEP_MS);
        return age >= 0L && age < keepMs ? answer : null;
    }

    /** Providers that answered later join the known ones, and all of them end together. */
    synchronized void remember(String trackKey, LyricsResult result, Set<String> providers, Answer known) {
        long now = System.currentTimeMillis();
        Answer last = songs.get(trackKey);
        songs.put(trackKey, new Answer(result, providers, last == null ? now : last.sinceMs, known == null ? now : known.askedAtMs));
    }

    synchronized void forget(String trackKey) {
        songs.remove(trackKey);
    }

    synchronized void clear() {
        songs.clear();
    }
}
