package kr.ivlis.ivlyricsandroid;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Kangxi and CJK radicals look like ordinary kanji but are different code points
 * (e.g. U+2F9C for U+8DB3), so tokenizers, furigana and translation skip them.
 * NFKC maps each one to its unified ideograph, one BMP character for one, so
 * lengths and sync offsets stay the same. ivLyrics PC applies the same rule.
 */
final class LyricRadicals {
    private LyricRadicals() {
    }

    private static boolean isRadical(char value) {
        return (value >= 0x2E80 && value <= 0x2EFF) || (value >= 0x2F00 && value <= 0x2FDF);
    }

    /** The text with each radical folded; the same instance when it has none. */
    static String fold(String text) {
        if (text == null) return null;
        char[] folded = null;
        for (int index = 0; index < text.length(); index++) {
            char value = text.charAt(index);
            if (!isRadical(value)) continue;
            String ideograph = Normalizer.normalize(String.valueOf(value), Normalizer.Form.NFKC);
            // Only a single BMP character keeps every offset in place.
            if (ideograph.length() != 1 || ideograph.charAt(0) == value) continue;
            if (folded == null) folded = text.toCharArray();
            folded[index] = ideograph.charAt(0);
        }
        return folded == null ? text : new String(folded);
    }

    /**
     * A copy of the result whose lines show folded text, or the result itself. A
     * folded synced or plain line keeps the provider's text as sourceText, which
     * community sync offsets and fingerprints refer to.
     */
    static LyricsResult fold(LyricsResult result) {
        if (result == null) return null;
        List<LyricsLine> lines = foldLines(result.lines, !result.karaoke);
        return lines == result.lines ? result : result.withLines(lines);
    }

    static List<LyricsLine> foldLines(List<LyricsLine> lines, boolean keepSource) {
        if (lines == null) return null;
        List<LyricsLine> folded = null;
        for (int index = 0; index < lines.size(); index++) {
            LyricsLine line = lines.get(index);
            LyricsLine next = fold(line, keepSource);
            if (next == line) continue;
            if (folded == null) folded = new ArrayList<>(lines);
            folded.set(index, next);
        }
        return folded == null ? lines : folded;
    }

    static LyricsLine fold(LyricsLine line, boolean keepSource) {
        if (line == null) return null;
        String text = fold(line.text);
        List<LyricsLine.Syllable> syllables = foldSyllables(line.syllables);
        List<LyricsLine.VocalPart> parts = foldParts(line.vocalParts);
        if (text == line.text && syllables == line.syllables && parts == line.vocalParts) return line;
        // An existing sourceText (LRCLIB's timed text) already is the provider's text.
        String sourceText = keepSource && text != line.text && line.sourceText.isEmpty() ? line.text : line.sourceText;
        return new LyricsLine(line.startTimeMs, line.endTimeMs, text, syllables, line.speaker, line.speakerColor,
                line.speakerFallback, line.kind, parts, line.pronunciationText, line.translationText,
                line.furiganaText, sourceText);
    }

    private static List<LyricsLine.Syllable> foldSyllables(List<LyricsLine.Syllable> syllables) {
        List<LyricsLine.Syllable> folded = null;
        for (int index = 0; index < syllables.size(); index++) {
            LyricsLine.Syllable syllable = syllables.get(index);
            String text = fold(syllable.text);
            if (text == syllable.text) continue;
            if (folded == null) folded = new ArrayList<>(syllables);
            folded.set(index, syllable.copy(text, syllable.startTimeMs, syllable.endTimeMs, syllable.sourceWordUnit));
        }
        return folded == null ? syllables : folded;
    }

    private static List<LyricsLine.VocalPart> foldParts(List<LyricsLine.VocalPart> parts) {
        List<LyricsLine.VocalPart> folded = null;
        for (int index = 0; index < parts.size(); index++) {
            LyricsLine.VocalPart part = parts.get(index);
            String text = fold(part.text);
            List<LyricsLine.Syllable> syllables = foldSyllables(part.syllables);
            if (text == part.text && syllables == part.syllables) continue;
            if (folded == null) folded = new ArrayList<>(parts);
            folded.set(index, new LyricsLine.VocalPart(part.id, part.role, part.speaker, part.speakerColor,
                    part.speakerFallback, part.kind, text, syllables, part.pronunciationText,
                    part.translationText, part.furiganaText));
        }
        return folded == null ? parts : folded;
    }
}
