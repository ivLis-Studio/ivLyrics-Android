package kr.ivlis.ivlyricsandroid;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public final class LyricRadicalsTest {
    private static final String RADICAL_FOOT = "\u2F9C"; // Shown like 足.
    private static final String FOOT = "\u8DB3";

    @Test public void everyRadicalInBothBlocksFoldsToOneBmpIdeographOrStays() {
        int folded = 0;
        for (char value = 0x2E80; value <= 0x2FDF; value++) {
            String radical = String.valueOf(value);
            String result = LyricRadicals.fold(radical);
            assertEquals(Integer.toHexString(value), 1, result.length());
            if (result.equals(radical)) continue;
            folded++;
            assertTrue(Integer.toHexString(value), Character.isIdeographic(result.charAt(0)));
        }
        assertEquals("214 Kangxi radicals and two supplement radicals have one ideograph", 216, folded);
        assertEquals("\u6BCD", LyricRadicals.fold("\u2E9F"));
        assertEquals("\u2E80", LyricRadicals.fold("\u2E80"));
    }

    @Test public void ordinaryKanjiAndFullWidthTextStayTheSameInstance() {
        String text = FOOT + "\uFF21\uFF22\uFF23";
        assertSame(text, LyricRadicals.fold(text));
        LyricsResult result = new LyricsResult(Collections.singletonList(
                new LyricsLine(1000, 2000, text, Collections.emptyList())), "LRCLIB synced", "", false);
        assertSame(result, LyricRadicals.fold(result));
    }

    @Test public void syncedLinesKeepTheProviderTextAsTheirSyncSource() {
        LyricsLine line = new LyricsLine(1000, 3000, "還る切符が" + RADICAL_FOOT + "りない", Collections.emptyList());
        // LRCLIB's timed text lost a space, so this line already keeps it as sourceText.
        LyricsLine spaced = new LyricsLine(5000, 7000, "還る切符が" + RADICAL_FOOT + "りない 夜明けまで", Collections.emptyList(),
                "", "", "", "vocal", Collections.emptyList(), "", "", "", "還る切符が" + RADICAL_FOOT + "りない夜明けまで");
        LyricsResult result = new LyricsResult(List.of(line, spaced), "LRCLIB synced", "", false);

        LyricsResult folded = LyricRadicals.fold(result);
        assertEquals("還る切符が" + FOOT + "りない", folded.lines.get(0).text);
        assertEquals(line.text.length(), folded.lines.get(0).text.length());
        assertEquals(line.text, folded.lines.get(0).sourceText);
        assertEquals(1000, folded.lines.get(0).startTimeMs);
        assertEquals("還る切符が" + FOOT + "りない 夜明けまで", folded.lines.get(1).text);
        assertEquals("an existing sourceText stays", "還る切符が" + RADICAL_FOOT + "りない夜明けまで", folded.lines.get(1).sourceText);
        assertEquals("the provider's lines are not changed", "還る切符が" + RADICAL_FOOT + "りない", result.lines.get(0).text);
        assertSame("folding twice changes nothing", folded, LyricRadicals.fold(folded));
    }

    @Test public void karaokeSyllablesAndVocalPartsFoldWithoutBecomingSyncSources() {
        LyricsLine.Syllable syllable = new LyricsLine.Syllable(RADICAL_FOOT, 1000, 1500, true, true, "wave", "FEMALE 1", "", "");
        LyricsLine.VocalPart part = new LyricsLine.VocalPart("b", "background", "", "", "", "vocal", RADICAL_FOOT,
                Collections.singletonList(syllable), "", "", "");
        LyricsLine line = new LyricsLine(1000, 3000, RADICAL_FOOT + "り", List.of(syllable,
                new LyricsLine.Syllable("り", 1500, 2000)), "", "", "", "vocal", Collections.singletonList(part),
                "pronunciation", "translation", "", "");
        LyricsResult karaoke = new LyricsResult(Collections.singletonList(line), "lrc.red karaoke", "", true);

        LyricsLine folded = LyricRadicals.fold(karaoke).lines.get(0);
        assertEquals(FOOT + "り", folded.text);
        assertEquals("", folded.sourceText);
        assertEquals(FOOT, folded.syllables.get(0).text);
        assertTrue(folded.syllables.get(0).sourceWordUnit && folded.syllables.get(0).inlineStyle);
        assertEquals("wave", folded.syllables.get(0).styleKind);
        assertEquals(1500, folded.syllables.get(0).endTimeMs);
        assertSame(line.syllables.get(1), folded.syllables.get(1));
        assertEquals(FOOT, folded.vocalParts.get(0).text);
        assertEquals(FOOT, folded.vocalParts.get(0).syllables.get(0).text);
        assertEquals("translation", folded.translationText);
        assertEquals(RADICAL_FOOT, line.vocalParts.get(0).syllables.get(0).text);
    }
}
