package kr.ivlis.ivlyricsandroid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class LrcParser {
    private static final Pattern LINE_BREAK_PATTERN = Pattern.compile("\\r?\\n");
    private static final Pattern LRC_TIME_PATTERN =
            Pattern.compile("\\[(\\d+):(\\d+)(?:[.,](\\d+))?\\](.*)");

    private static final String LYRIC_WHITESPACE = "\\p{Z}\\t-\\r\\u0085\\uFEFF";
    private static final Pattern WHITESPACE = Pattern.compile("[" + LYRIC_WHITESPACE + "]+");
    private static final Pattern NON_WHITESPACE = Pattern.compile("[^" + LYRIC_WHITESPACE + "]");
    // Part of LRCLIB cache keys, so lyrics cached before their spaces were restored reload.
    static final String LRCLIB_TEXT_CACHE_REVISION = "lrclib-spacing-1";

    private LrcParser() {
    }

    static List<LyricsLine> parseSynced(String lrc, long durationMs) {
        if (lrc == null || lrc.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String[] rawLines = LINE_BREAK_PATTERN.split(lrc);
        if (rawLines.length == 1) {
            return parseSingleSyncedLine(rawLines[0], durationMs);
        }

        List<LyricsLine> result = new ArrayList<>();
        long previousStartMs = 0L;
        String previousText = null;
        Matcher reusableMatcher = LRC_TIME_PATTERN.matcher("");
        for (String rawLine : rawLines) {
            Matcher matcher = reusableMatcher.reset(rawLine);
            if (!matcher.matches()) {
                continue;
            }
            long minutes = parseLong(matcher.group(1));
            long seconds = parseLong(matcher.group(2));
            String fraction = matcher.group(3);
            long millis = fractionToMillis(fraction);
            String text = matcher.group(4) == null ? "" : matcher.group(4).trim();
            long startMs = Math.max(0L, (minutes * 60_000L) + (seconds * 1_000L) + millis);
            if (previousText != null) {
                long fallbackEnd = durationMs > previousStartMs
                        ? durationMs
                        : previousStartMs + 4_000L;
                long end = startMs > previousStartMs ? startMs : fallbackEnd;
                result.add(new LyricsLine(previousStartMs, end, previousText, Collections.emptyList()));
            }
            previousStartMs = startMs;
            previousText = text;
        }
        if (previousText != null) {
            long fallbackEnd = durationMs > previousStartMs
                    ? durationMs
                    : previousStartMs + 4_000L;
            result.add(new LyricsLine(previousStartMs, fallbackEnd, previousText, Collections.emptyList()));
        }
        return result;
    }

    private static List<LyricsLine> parseSingleSyncedLine(String rawLine, long durationMs) {
        List<LyricsLine> result = new ArrayList<>();
        Matcher matcher = LRC_TIME_PATTERN.matcher(rawLine);
        if (!matcher.matches()) {
            return result;
        }
        long minutes = parseLong(matcher.group(1));
        long seconds = parseLong(matcher.group(2));
        long startMs = Math.max(0L,
                (minutes * 60_000L) + (seconds * 1_000L) + fractionToMillis(matcher.group(3)));
        String text = matcher.group(4) == null ? "" : matcher.group(4).trim();
        long fallbackEnd = durationMs > startMs ? durationMs : startMs + 4_000L;
        result.add(new LyricsLine(startMs, fallbackEnd, text, Collections.emptyList()));
        return result;
    }

    static List<LyricsLine> parsePlain(String plainLyrics) {
        if (plainLyrics == null || plainLyrics.trim().isEmpty()) {
            return Collections.emptyList();
        }

        List<LyricsLine> result = new ArrayList<>();
        String[] rawLines = LINE_BREAK_PATTERN.split(plainLyrics);
        for (String rawLine : rawLines) {
            String text = rawLine.trim();
            if (!text.isEmpty()) {
                result.add(new LyricsLine(0L, 0L, text, Collections.emptyList()));
            }
        }
        return result;
    }

    static List<LyricsLine> restoreLrclibSpacing(List<LyricsLine> synced, String plainLyrics) {
        if (synced.isEmpty() || plainLyrics == null) return synced;
        List<LyricsLine> plain = parsePlain(plainLyrics);
        Map<String, String> references = new HashMap<>();
        for (LyricsLine line : plain) {
            String key = withoutWhitespace(line.text);
            if (!references.containsKey(key)) {
                references.put(key, line.text);
            } else if (!line.text.equals(references.get(key))) {
                references.put(key, null);
            }
        }

        boolean sameLineCount = synced.stream().filter(line -> !line.text.isEmpty()).count() == plain.size();
        List<LyricsLine> repaired = new ArrayList<>(synced.size());
        int position = 0;
        for (LyricsLine line : synced) {
            if (line.text.isEmpty()) {
                repaired.add(line);
                continue;
            }
            String key = withoutWhitespace(line.text);
            String atPosition = sameLineCount ? plain.get(position).text : null;
            position++;
            String reference = atPosition != null && withoutWhitespace(atPosition).equals(key)
                    ? atPosition : references.get(key);
            String text = restoreMissingWhitespace(line.text, reference);
            repaired.add(text.equals(line.text) ? line : line.withDisplayText(text));
        }
        return repaired;
    }

    private static String withoutWhitespace(String text) {
        return WHITESPACE.matcher(text).replaceAll("");
    }

    private static String restoreMissingWhitespace(String text, String reference) {
        if (reference == null || reference.equals(text)) return text;
        List<String> chars = codePoints(text);
        List<String> added = addedWhitespace(text, reference);
        if (added.isEmpty()) return text;
        StringBuilder repaired = new StringBuilder(reference.length());
        for (int index = 0; index < chars.size(); index++) {
            repaired.append(chars.get(index)).append(added.get(index));
        }
        return repaired.toString();
    }

    /**
     * For each code point of the trimmed line source, the whitespace that the
     * trimmed line display adds after it. Empty when their other characters differ.
     */
    static List<String> addedWhitespace(String source, String display) {
        List<String> sourceChars = codePoints(source);
        List<String> displayChars = codePoints(display);
        List<Integer> sourceMarks = nonWhitespaceIndexes(sourceChars);
        List<Integer> displayMarks = nonWhitespaceIndexes(displayChars);
        if (sourceMarks.size() != displayMarks.size()) return Collections.emptyList();
        List<String> added = new ArrayList<>(Collections.nCopies(sourceChars.size(), ""));
        for (int mark = 0; mark < sourceMarks.size(); mark++) {
            int sourceIndex = sourceMarks.get(mark);
            int displayIndex = displayMarks.get(mark);
            if (!sourceChars.get(sourceIndex).equals(displayChars.get(displayIndex))) return Collections.emptyList();
            if (mark == 0) continue;
            // The source keeps its own whitespace, and the display's extra follows it.
            int missingFrom = displayMarks.get(mark - 1) + sourceIndex - sourceMarks.get(mark - 1);
            if (missingFrom < displayIndex) {
                added.set(sourceIndex - 1, String.join("", displayChars.subList(missingFrom, displayIndex)));
            }
        }
        return added;
    }

    private static List<String> codePoints(String text) {
        List<String> chars = new ArrayList<>(text.length());
        text.codePoints().forEach(codePoint -> chars.add(new String(Character.toChars(codePoint))));
        return chars;
    }

    private static List<Integer> nonWhitespaceIndexes(List<String> chars) {
        List<Integer> indexes = new ArrayList<>();
        for (int index = 0; index < chars.size(); index++) {
            if (NON_WHITESPACE.matcher(chars.get(index)).matches()) indexes.add(index);
        }
        return indexes;
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private static long fractionToMillis(String fraction) {
        if (fraction == null || fraction.isEmpty()) {
            return 0L;
        }
        int firstCharacter = fraction.charAt(0);
        boolean negative = firstCharacter == '-';
        int index = negative || firstCharacter == '+' ? 1 : 0;
        long millis = 0L;
        for (; index < 3; index++) {
            char character = index < fraction.length() ? fraction.charAt(index) : '0';
            int digit = character - '0';
            if (digit < 0 || digit > 9) {
                digit = Character.digit(character, 10);
                if (digit < 0) {
                    return 0L;
                }
            }
            millis = millis * 10L + digit;
        }
        return negative ? -millis : millis;
    }
}
