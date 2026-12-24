package kr.ivlis.ivlyricsandroid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Foreign words in a song that is already in the translation language, such as "I can't stop" in a
 * Korean song for a Korean reader. Only the rows with such words are requested: a translator that reads
 * the whole song takes it for translated text and returns every row untouched.
 *
 * <p>The rules are the desktop app's (src/providers/ai/sameLanguageLyrics.mjs). Only Korean is handled:
 * no other language writes Hangul, so any other letter marks a foreign word. Scripts shared by several
 * languages cannot tell a borrowed line from the song's own.</p>
 */
final class SameLanguageLyrics {
    /** Ends the cache keys of these songs. Results stored under the plain keys left the foreign words out. */
    static final String CACHE_SUFFIX = "|sameLanguage=1";

    private static final String VOCAL_SEPARATOR = " / ";
    private static final Pattern HANGUL = Pattern.compile("\\p{IsHangul}");
    // From a foreign letter to the last foreign letter, mark or digit before the next Hangul.
    private static final Pattern FOREIGN_PHRASE = Pattern.compile(
            "(?!\\p{IsHangul})\\p{L}(?:[^\\p{IsHangul}]*(?!\\p{IsHangul})[\\p{L}\\p{M}\\p{N}])?");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}]+");
    private static final Pattern INTERJECTION = Pattern.compile(
            "a+h*|o+h*|o+o+h+|u+h+|e+h+|h+m+|m+h*m*|ye+a+h*|ya+h*|yo+|he+y+|ha+|la+|na+|da+|du+|do+o+"
                    + "|wo+a*h*|who+a+h*|wo+w+|u+m+", Pattern.CASE_INSENSITIVE);

    private SameLanguageLyrics() {
    }

    static boolean applies(String sourceLang, String targetLang) {
        return isKorean(sourceLang) && isKorean(targetLang);
    }

    private static boolean isKorean(String language) {
        String code = language == null ? "" : language.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        return code.equals("ko") || code.startsWith("ko-");
    }

    /** Whether a row has foreign words worth a request. Interjections such as "oh yeah" are not. */
    static boolean hasForeignWords(String row) {
        Matcher phrase = FOREIGN_PHRASE.matcher(row);
        while (phrase.find()) if (needsTranslation(phrase.group())) return true;
        return false;
    }

    private static boolean needsTranslation(String phrase) {
        Matcher word = WORD.matcher(phrase);
        while (word.find()) if (!INTERJECTION.matcher(word.group()).matches()) return true;
        return false;
    }

    /**
     * Plans the rows to request for these lyric lines. Prompted providers get every line with foreign
     * words whole. With {@code phrasesOnly} a mostly Korean line contributes just its foreign phrases,
     * because plain-text translators leave such a line untouched.
     */
    static Plan plan(List<String> lines, boolean phrasesOnly) {
        return new Plan(lines, phrasesOnly);
    }

    /** The ranges of a line to request, none without foreign words. */
    private static List<int[]> ranges(String line, boolean phrasesOnly) {
        if (!hasForeignWords(line)) return Collections.emptyList();
        if (!phrasesOnly) return Collections.singletonList(new int[]{0, line.length()});
        List<int[]> ranges = new ArrayList<>();
        int start = 0;
        for (String part : line.split(VOCAL_SEPARATOR, -1)) {
            if (HANGUL.matcher(part).find()) {
                Matcher phrase = FOREIGN_PHRASE.matcher(part);
                while (phrase.find()) {
                    if (needsTranslation(phrase.group())) ranges.add(new int[]{start + phrase.start(), start + phrase.end()});
                }
            } else if (needsTranslation(part)) {
                ranges.add(new int[]{start, start + part.length()});
            }
            start += part.length() + VOCAL_SEPARATOR.length();
        }
        return ranges;
    }

    /** The rows to request, and how their translations return to the lyric lines. */
    static final class Plan {
        final List<String> rows = new ArrayList<>();
        private final List<String> lines;
        private final List<List<int[]>> rangesByLine = new ArrayList<>();
        private final List<Integer> lineByRow = new ArrayList<>();

        private Plan(List<String> lines, boolean phrasesOnly) {
            this.lines = lines;
            for (String line : lines) {
                List<int[]> ranges = ranges(line, phrasesOnly);
                for (int[] range : ranges) {
                    rows.add(line.substring(range[0], range[1]));
                    lineByRow.add(rangesByLine.size());
                }
                rangesByLine.add(ranges);
            }
        }

        /** One translation per line, empty for the lines that were not requested. */
        List<String> restore(List<String> results) {
            List<String> restored = new ArrayList<>(lines.size());
            for (int line = 0; line < lines.size(); line++) restored.add(render(line, results));
            return restored;
        }

        /** Takes rows as they arrive and passes a line on once all of its rows are there. */
        BiConsumer<Integer, String> stream(BiConsumer<Integer, String> onLine) {
            String[] received = new String[rows.size()];
            return (row, value) -> {
                received[row] = value;
                int line = lineByRow.get(row);
                String text = render(line, Arrays.asList(received));
                if (!text.isEmpty()) onLine.accept(line, text);
            };
        }

        /** The line with its rows translated. Empty when one is missing, so no line shows a gap. */
        private String render(int line, List<String> results) {
            List<int[]> ranges = rangesByLine.get(line);
            if (ranges.isEmpty()) return "";
            String source = lines.get(line);
            StringBuilder rendered = new StringBuilder();
            int row = lineByRow.indexOf(line);
            int end = 0;
            for (int[] range : ranges) {
                String result = row < results.size() ? results.get(row) : null;
                if (result == null || result.trim().isEmpty()) return "";
                rendered.append(source, end, range[0]).append(result.trim());
                end = range[1];
                row++;
            }
            return rendered.append(source, end, source.length()).toString();
        }
    }
}
