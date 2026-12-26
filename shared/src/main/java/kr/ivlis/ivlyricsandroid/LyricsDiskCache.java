package kr.ivlis.ivlyricsandroid;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class LyricsDiskCache {
    private static final int VERSION = 1;
    private static final int BASE_CONTRIBUTOR_SCHEMA_VERSION = 13;
    private static final char[] HEX_DIGITS = "0123456789abcdef".toCharArray();
    /** Quotes inside a JSON text are escaped, so lyrics cannot contain this. */
    private static final String KEY_FIELD = "\"cacheKey\":";
    private static final int KEY_READ_BYTES = 8 * 1024;

    private final File directory;
    private final File cacheRoot;
    private final long maxAgeMs;

    LyricsDiskCache(Context context, String namespace, int maxEntries) {
        this(context, namespace, maxEntries, DiskCachePolicy.MAX_AGE_MS);
    }

    LyricsDiskCache(Context context, String namespace, int maxEntries, long maxAgeMs) {
        File root = context.getApplicationContext().getFilesDir();
        String safeNamespace = safeNamespace(namespace);
        this.cacheRoot = new File(root, "lyrics_cache");
        this.directory = new File(cacheRoot, safeNamespace);
        // Retention is governed by the shared one-year / 10 GiB policy.
        // Keep the argument for source compatibility with existing callers.
        this.maxAgeMs = Math.max(0L, maxAgeMs);
    }

    synchronized LyricsResult get(String key) {
        File file = fileForKey(key);
        if (!file.isFile()) {
            return null;
        }
        try {
            JSONObject object = new JSONObject(readUtf8(file));
            if (object.optInt("version", 0) != VERSION) {
                return null;
            }
            if (object.optInt("contributorSchemaVersion", 0) < BASE_CONTRIBUTOR_SCHEMA_VERSION) {
                return null;
            }
            long savedAtMs = object.optLong("savedAtMs", 0L);
            if (maxAgeMs > 0L
                    && (savedAtMs <= 0L || System.currentTimeMillis() - savedAtMs > maxAgeMs)) {
                file.delete();
                return null;
            }
            LyricsResult result = resultFromJson(object);
            if (result.lines.isEmpty()) {
                return null;
            }
            file.setLastModified(System.currentTimeMillis());
            return result;
        } catch (Exception ignored) {
            file.delete();
            return null;
        }
    }

    synchronized void put(String key, LyricsResult result) {
        if (key == null || key.trim().isEmpty() || result == null || result.lines.isEmpty()) {
            return;
        }
        try {
            if (!directory.exists() && !directory.mkdirs()) {
                return;
            }
            JSONObject object = resultToJson(result);
            object.put("version", VERSION);
            object.put("contributorSchemaVersion", BASE_CONTRIBUTOR_SCHEMA_VERSION);
            object.put("cacheKey", key);
            object.put("savedAtMs", System.currentTimeMillis());
            File file = fileForKey(key);
            File temp = new File(directory, file.getName() + ".tmp");
            writeUtf8(temp, object.toString());
            if (!temp.renameTo(file)) {
                writeUtf8(file, object.toString());
                temp.delete();
            }
            DiskCachePolicy.schedulePrune(cacheRoot);
        } catch (Exception ignored) {
        }
    }

    synchronized void remove(String key) {
        if (key == null || key.trim().isEmpty()) {
            return;
        }
        File file = fileForKey(key);
        if (file.isFile()) {
            file.delete();
        }
    }

    synchronized void removeByKeyPrefix(String prefix) {
        String normalized = prefix == null ? "" : prefix.trim();
        if (normalized.isEmpty()) {
            return;
        }
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null) {
            return;
        }
        for (File file : files) {
            try {
                if (keyStartsWith(file, normalized)) {
                    file.delete();
                }
            } catch (Exception ignored) {
                file.delete();
            }
        }
    }

    /**
     * A file holds a whole song and stays for up to a year, while its key is written after the lines.
     * Reading only the end keeps clearing one song from parsing every song ever played.
     */
    private static boolean keyStartsWith(File file, String prefix) throws Exception {
        String end = readEndUtf8(file);
        int key = end.lastIndexOf(KEY_FIELD);
        if (key < 0) {
            return new JSONObject(readUtf8(file)).optString("cacheKey", "").startsWith(prefix);
        }
        String quoted = JSONObject.quote(prefix);
        return end.startsWith(quoted.substring(0, quoted.length() - 1), key + KEY_FIELD.length());
    }

    synchronized void clear() {
        File[] files = directory.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file.isFile()) {
                file.delete();
            }
        }
    }

    private File fileForKey(String key) {
        return new File(directory, sha256(key) + ".json");
    }

    private static JSONObject resultToJson(LyricsResult result) throws Exception {
        JSONObject object = new JSONObject();
        object.put("providerLabel", result.providerLabel);
        object.put("detail", result.detail);
        object.put("karaoke", result.karaoke);
        object.put("isrc", result.isrc);
        object.put("spotifyTrackId", result.spotifyTrackId);
        object.put("providerId", result.providerId);
        object.put("selectionPolicyKey", result.selectionPolicyKey);
        object.put("syncType", result.syncType);
        object.put("syncPoints", result.syncPoints);
        object.put("pronunciationProviderLabel", result.pronunciationProviderLabel);
        object.put("translationProviderLabel", result.translationProviderLabel);
        JSONArray contributors = new JSONArray();
        for (LyricsResult.SyncContributor contributor : result.contributors) {
            contributors.put(contributorToJson(contributor));
        }
        object.put("contributors", contributors);
        JSONArray lines = new JSONArray();
        for (LyricsLine line : result.lines) {
            lines.put(lineToJson(line));
        }
        object.put("lines", lines);
        return object;
    }

    private static LyricsResult resultFromJson(JSONObject object) {
        JSONArray array = object.optJSONArray("lines");
        List<LyricsLine> lines = new ArrayList<>();
        if (array != null) {
            for (int index = 0; index < array.length(); index++) {
                JSONObject line = array.optJSONObject(index);
                if (line != null) {
                    lines.add(lineFromJson(line));
                }
            }
        }
        return new LyricsResult(
                lines,
                object.optString("providerLabel", ""),
                object.optString("detail", ""),
                object.optBoolean("karaoke", false),
                object.optString("isrc", ""),
                object.optString("spotifyTrackId", ""),
                contributorsFromJson(object.optJSONArray("contributors")),
                object.optString("providerId", ""),
                object.optString("selectionPolicyKey", ""),
                object.optString("syncType", "unknown"),
                object.optInt("syncPoints", 0),
                object.optString("pronunciationProviderLabel", ""),
                object.optString("translationProviderLabel", "")
        );
    }

    private static JSONObject contributorToJson(LyricsResult.SyncContributor contributor) throws Exception {
        JSONObject object = new JSONObject();
        // A contributor can make their profile private while this seven-day
        // cache is still valid. Keep one anonymous object per list slot, but
        // never persist an identity that could become stale on another device.
        object.put("name", "Anonymous");
        object.put("userHash", "");
        object.put("profileAvailable", false);
        object.put("anonymous", true);
        object.put("isPrivate", contributor.isPrivate);
        object.put("identityRedacted", true);
		object.put("syncType", contributor.syncType);
		object.put("syncPoints", contributor.syncPoints);
        return object;
    }

    private static List<LyricsResult.SyncContributor> contributorsFromJson(JSONArray array) {
        if (array == null || array.length() == 0) {
            return new ArrayList<>();
        }
        List<LyricsResult.SyncContributor> contributors = new ArrayList<>();
        for (int index = 0; index < array.length(); index++) {
            JSONObject object = array.optJSONObject(index);
            if (object == null) {
                continue;
            }
            contributors.add(new LyricsResult.SyncContributor(
                    object.optString("name", ""),
                    object.optString("userHash", ""),
                    object.optBoolean("profileAvailable", false),
                    object.optBoolean("anonymous", false),
					object.optBoolean("isPrivate", false),
					null,
					object.optString("syncType", "unknown"),
					object.optInt("syncPoints", 0)
            ));
        }
        return contributors;
    }

    private static JSONObject lineToJson(LyricsLine line) throws Exception {
        JSONObject object = new JSONObject();
        object.put("startTimeMs", line.startTimeMs);
        object.put("endTimeMs", line.endTimeMs);
        object.put("text", line.text);
        object.put("speaker", line.speaker);
        object.put("speakerColor", line.speakerColor);
        object.put("speakerFallback", line.speakerFallback);
        object.put("kind", line.kind);
        object.put("pronunciationText", line.pronunciationText);
        object.put("translationText", line.translationText);
        object.put("furiganaText", line.furiganaText);
        if (!line.sourceText.isEmpty()) {
            object.put("sourceText", line.sourceText);
        }
        object.put("syllables", syllablesToJson(line.syllables));
        JSONArray parts = new JSONArray();
        for (LyricsLine.VocalPart part : line.vocalParts) {
            parts.put(vocalPartToJson(part));
        }
        object.put("vocalParts", parts);
        return object;
    }

    private static LyricsLine lineFromJson(JSONObject object) {
        return new LyricsLine(
                object.optLong("startTimeMs", 0L),
                object.optLong("endTimeMs", 0L),
                object.optString("text", ""),
                syllablesFromJson(object.optJSONArray("syllables")),
                object.optString("speaker", ""),
                object.optString("speakerColor", ""),
                object.optString("speakerFallback", ""),
                object.optString("kind", "vocal"),
                vocalPartsFromJson(object.optJSONArray("vocalParts")),
                object.optString("pronunciationText", ""),
                object.optString("translationText", ""),
                object.optString("furiganaText", ""),
                object.optString("sourceText", "")
        );
    }

    private static JSONObject vocalPartToJson(LyricsLine.VocalPart part) throws Exception {
        JSONObject object = new JSONObject();
        object.put("id", part.id);
        object.put("role", part.role);
        object.put("speaker", part.speaker);
        object.put("speakerColor", part.speakerColor);
        object.put("speakerFallback", part.speakerFallback);
        object.put("kind", part.kind);
        object.put("text", part.text);
        object.put("pronunciationText", part.pronunciationText);
        object.put("translationText", part.translationText);
        object.put("furiganaText", part.furiganaText);
        object.put("syllables", syllablesToJson(part.syllables));
        return object;
    }

    private static List<LyricsLine.VocalPart> vocalPartsFromJson(JSONArray array) {
        List<LyricsLine.VocalPart> parts = new ArrayList<>();
        if (array == null) {
            return parts;
        }
        for (int index = 0; index < array.length(); index++) {
            JSONObject object = array.optJSONObject(index);
            if (object == null) {
                continue;
            }
            parts.add(new LyricsLine.VocalPart(
                    object.optString("id", ""),
                    object.optString("role", ""),
                    object.optString("speaker", ""),
                    object.optString("speakerColor", ""),
                    object.optString("speakerFallback", ""),
                    object.optString("kind", "vocal"),
                    object.optString("text", ""),
                    syllablesFromJson(object.optJSONArray("syllables")),
                    object.optString("pronunciationText", ""),
                    object.optString("translationText", ""),
                    object.optString("furiganaText", "")
            ));
        }
        return parts;
    }

    private static JSONArray syllablesToJson(List<LyricsLine.Syllable> syllables) throws Exception {
        JSONArray array = new JSONArray();
        for (LyricsLine.Syllable syllable : syllables) {
            JSONObject object = new JSONObject();
            object.put("text", syllable.text);
            object.put("startTimeMs", syllable.startTimeMs);
            object.put("endTimeMs", syllable.endTimeMs);
            if (syllable.sourceWordUnit) {
                object.put("sourceWordUnit", true);
            }
            if (syllable.inlineStyle) {
                object.put("inlineStyle", true);
                object.put("styleKind", syllable.styleKind);
                object.put("styleSpeaker", syllable.styleSpeaker);
                object.put("styleSpeakerColor", syllable.styleSpeakerColor);
                object.put("styleSpeakerFallback", syllable.styleSpeakerFallback);
            }
            array.put(object);
        }
        return array;
    }

    private static List<LyricsLine.Syllable> syllablesFromJson(JSONArray array) {
        List<LyricsLine.Syllable> syllables = new ArrayList<>();
        if (array == null) {
            return syllables;
        }
        for (int index = 0; index < array.length(); index++) {
            JSONObject object = array.optJSONObject(index);
            if (object == null) {
                continue;
            }
            syllables.add(new LyricsLine.Syllable(
                    object.optString("text", ""),
                    object.optLong("startTimeMs", 0L),
                    object.optLong("endTimeMs", 0L),
                    object.optBoolean("sourceWordUnit", false),
                    object.optBoolean("inlineStyle", false),
                    object.optString("styleKind", ""),
                    object.optString("styleSpeaker", ""),
                    object.optString("styleSpeakerColor", ""),
                    object.optString("styleSpeakerFallback", "")
            ));
        }
        return syllables;
    }

    private static String readEndUtf8(File file) throws Exception {
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            byte[] bytes = new byte[(int) Math.min(input.length(), KEY_READ_BYTES)];
            input.seek(input.length() - bytes.length);
            input.readFully(bytes);
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    /**
     * Files.readAllBytes fails on an interrupted thread, as after a change of song, and get() would
     * then delete a file that is fine.
     */
    private static String readUtf8(File file) throws Exception {
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            byte[] bytes = new byte[(int) input.length()];
            input.readFully(bytes);
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private static void writeUtf8(File file, String value) throws Exception {
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String safeNamespace(String namespace) {
        String value = namespace == null ? "" : namespace.trim().toLowerCase(Locale.ROOT);
        value = value.replaceAll("[^a-z0-9_-]", "_");
        return value.isEmpty() ? "default" : value;
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
            char[] encoded = new char[bytes.length * 2];
            int offset = 0;
            for (byte item : bytes) {
                int unsigned = item & 0xff;
                encoded[offset++] = HEX_DIGITS[unsigned >>> 4];
                encoded[offset++] = HEX_DIGITS[unsigned & 0x0f];
            }
            return new String(encoded);
        } catch (Exception ignored) {
            return Integer.toHexString((value == null ? "" : value).hashCode());
        }
    }
}
