package kr.ivlis.ivlyricsandroid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class LyricsLine {
    final long startTimeMs;
    final long endTimeMs;
    final String text;
    final List<Syllable> syllables;
    final String speaker;
    final String speakerColor;
    final String speakerFallback;
    final String kind;
    final List<VocalPart> vocalParts;
    final String pronunciationText;
    final String translationText;
    final String furiganaText;
    // LRCLIB can time a line whose text lost its spaces. Community sync offsets
    // index that timed text, kept here when the shown text adds whitespace to it.
    final String sourceText;

    LyricsLine(long startTimeMs, long endTimeMs, String text, List<Syllable> syllables) {
        this(startTimeMs, endTimeMs, text, syllables, "", "vocal", Collections.emptyList(), "", "", "");
    }

    LyricsLine(
            long startTimeMs,
            long endTimeMs,
            String text,
            List<Syllable> syllables,
            String speaker,
            String kind,
            List<VocalPart> vocalParts
    ) {
        this(startTimeMs, endTimeMs, text, syllables, speaker, kind, vocalParts, "", "", "");
    }

    LyricsLine(
            long startTimeMs,
            long endTimeMs,
            String text,
            List<Syllable> syllables,
            String speaker,
            String speakerColor,
            String speakerFallback,
            String kind,
            List<VocalPart> vocalParts
    ) {
        this(startTimeMs, endTimeMs, text, syllables, speaker, speakerColor, speakerFallback, kind, vocalParts, "", "", "");
    }

    LyricsLine(
            long startTimeMs,
            long endTimeMs,
            String text,
            List<Syllable> syllables,
            String speaker,
            String kind,
            List<VocalPart> vocalParts,
            String pronunciationText,
            String translationText,
            String furiganaText
    ) {
        this(startTimeMs, endTimeMs, text, syllables, speaker, "", "", kind, vocalParts, pronunciationText, translationText, furiganaText);
    }

    LyricsLine(
            long startTimeMs,
            long endTimeMs,
            String text,
            List<Syllable> syllables,
            String speaker,
            String speakerColor,
            String speakerFallback,
            String kind,
            List<VocalPart> vocalParts,
            String pronunciationText,
            String translationText,
            String furiganaText
    ) {
        this(startTimeMs, endTimeMs, text, syllables, speaker, speakerColor, speakerFallback, kind, vocalParts,
                pronunciationText, translationText, furiganaText, "");
    }

    LyricsLine(
            long startTimeMs,
            long endTimeMs,
            String text,
            List<Syllable> syllables,
            String speaker,
            String speakerColor,
            String speakerFallback,
            String kind,
            List<VocalPart> vocalParts,
            String pronunciationText,
            String translationText,
            String furiganaText,
            String sourceText
    ) {
        this.startTimeMs = Math.max(0L, startTimeMs);
        this.endTimeMs = Math.max(this.startTimeMs, endTimeMs);
        this.text = text == null ? "" : text;
        this.syllables = syllables == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(syllables));
        this.speaker = speaker == null ? "" : speaker;
        this.speakerColor = speakerColor == null ? "" : speakerColor;
        this.speakerFallback = speakerFallback == null ? "" : speakerFallback;
        this.kind = kind == null || kind.trim().isEmpty() ? "vocal" : kind.trim();
        this.vocalParts = vocalParts == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(vocalParts));
        this.pronunciationText = pronunciationText == null ? "" : pronunciationText;
        this.translationText = translationText == null ? "" : translationText;
        this.furiganaText = furiganaText == null ? "" : furiganaText;
        this.sourceText = sourceText == null ? "" : sourceText;
    }

    boolean isTimed() {
        return startTimeMs > 0 || endTimeMs > startTimeMs;
    }

    /** Mixed TTML retains source order for plain text. Only playback needs a sorted, timed view. */
    static List<LyricsLine> timedPlaybackLines(List<LyricsLine> lines) {
        long previous = Long.MIN_VALUE;
        for (LyricsLine line : lines) {
            if (!line.isTimed() || line.startTimeMs < previous) {
                List<LyricsLine> timed = new ArrayList<>();
                for (LyricsLine row : lines) if (row.isTimed()) timed.add(row);
                timed.sort((left, right) -> Long.compare(left.startTimeMs, right.startTimeMs));
                return timed;
            }
            previous = line.startTimeMs;
        }
        return lines;
    }

    /** The text that community sync offsets and fingerprints refer to. */
    String syncSourceText() {
        return sourceText.isEmpty() ? text : sourceText;
    }

    /** This line showing displayText, while sync offsets still refer to its source text. */
    LyricsLine withDisplayText(String displayText) {
        return new LyricsLine(startTimeMs, endTimeMs, displayText, syllables, speaker, speakerColor, speakerFallback,
                kind, vocalParts, pronunciationText, translationText, furiganaText, syncSourceText());
    }

    LyricsLine withSupplements(String pronunciation, String translation) {
        return withSupplements(pronunciation, translation, furiganaText);
    }

    LyricsLine withSupplements(String pronunciation, String translation, String furigana) {
        return new LyricsLine(
                startTimeMs,
                endTimeMs,
                text,
                syllables,
                speaker,
                speakerColor,
                speakerFallback,
                kind,
                vocalParts,
                pronunciation,
                translation,
                furigana,
                sourceText
        );
    }

    static final class Syllable {
        final String text;
        final long startTimeMs;
        final long endTimeMs;
        final boolean sourceWordUnit;
        final boolean inlineStyle;
        final String styleKind;
        final String styleSpeaker;
        final String styleSpeakerColor;
        final String styleSpeakerFallback;

        Syllable(String text, long startTimeMs, long endTimeMs) {
            this(text, startTimeMs, endTimeMs, false);
        }

        Syllable(String text, long startTimeMs, long endTimeMs, boolean sourceWordUnit) {
            this(text, startTimeMs, endTimeMs, sourceWordUnit, false, "", "", "", "");
        }

        Syllable(
                String text,
                long startTimeMs,
                long endTimeMs,
                boolean sourceWordUnit,
                boolean inlineStyle,
                String styleKind,
                String styleSpeaker,
                String styleSpeakerColor,
                String styleSpeakerFallback
        ) {
            this.text = text == null ? "" : text;
            this.startTimeMs = Math.max(0L, startTimeMs);
            this.endTimeMs = Math.max(this.startTimeMs, endTimeMs);
            this.sourceWordUnit = sourceWordUnit;
            this.inlineStyle = inlineStyle;
            this.styleKind = styleKind == null ? "" : styleKind.trim();
            this.styleSpeaker = styleSpeaker == null ? "" : styleSpeaker.trim();
            this.styleSpeakerColor = styleSpeakerColor == null ? "" : styleSpeakerColor.trim();
            this.styleSpeakerFallback = styleSpeakerFallback == null ? "" : styleSpeakerFallback.trim();
        }

        Syllable copy(String nextText, long nextStartTimeMs, long nextEndTimeMs, boolean nextSourceWordUnit) {
            return new Syllable(
                    nextText,
                    nextStartTimeMs,
                    nextEndTimeMs,
                    nextSourceWordUnit,
                    inlineStyle,
                    styleKind,
                    styleSpeaker,
                    styleSpeakerColor,
                    styleSpeakerFallback
            );
        }

        String styleKey() {
            return (inlineStyle ? "1" : "0") + '|' + styleKind + '|' + styleSpeaker + '|'
                    + styleSpeakerColor + '|' + styleSpeakerFallback;
        }
    }

    static final class VocalPart {
        final String id;
        final String role;
        final String speaker;
        final String speakerColor;
        final String speakerFallback;
        final String kind;
        final String text;
        final List<Syllable> syllables;
        final long startTimeMs;
        final long endTimeMs;
        final String pronunciationText;
        final String translationText;
        final String furiganaText;

        VocalPart(String id, String role, String speaker, String kind, String text, List<Syllable> syllables) {
            this(id, role, speaker, kind, text, syllables, "", "", "");
        }

        VocalPart(String id, String role, String speaker, String speakerColor, String speakerFallback, String kind, String text, List<Syllable> syllables) {
            this(id, role, speaker, speakerColor, speakerFallback, kind, text, syllables, "", "", "");
        }

        VocalPart(
                String id,
                String role,
                String speaker,
                String kind,
                String text,
                List<Syllable> syllables,
                String pronunciationText,
                String translationText,
                String furiganaText
        ) {
            this(id, role, speaker, "", "", kind, text, syllables, pronunciationText, translationText, furiganaText);
        }

        VocalPart(
                String id,
                String role,
                String speaker,
                String speakerColor,
                String speakerFallback,
                String kind,
                String text,
                List<Syllable> syllables,
                String pronunciationText,
                String translationText,
                String furiganaText
        ) {
            this.id = id == null ? "" : id;
            this.role = role == null ? "" : role;
            this.speaker = speaker == null ? "" : speaker;
            this.speakerColor = speakerColor == null ? "" : speakerColor;
            this.speakerFallback = speakerFallback == null ? "" : speakerFallback;
            this.kind = kind == null || kind.trim().isEmpty() ? "vocal" : kind.trim();
            this.text = text == null ? "" : text;
            this.syllables = syllables == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(syllables));
            this.startTimeMs = this.syllables.isEmpty() ? 0L : this.syllables.get(0).startTimeMs;
            this.endTimeMs = this.syllables.isEmpty()
                    ? this.startTimeMs
                    : this.syllables.get(this.syllables.size() - 1).endTimeMs;
            this.pronunciationText = pronunciationText == null ? "" : pronunciationText;
            this.translationText = translationText == null ? "" : translationText;
            this.furiganaText = furiganaText == null ? "" : furiganaText;
        }

        VocalPart withSupplements(String pronunciation, String translation) {
            return withSupplements(pronunciation, translation, furiganaText);
        }

        VocalPart withSupplements(String pronunciation, String translation, String furigana) {
            return new VocalPart(
                    id,
                    role,
                    speaker,
                    speakerColor,
                    speakerFallback,
                    kind,
                    text,
                    syllables,
                    pronunciation,
                    translation,
                    furigana
            );
        }
    }
}
