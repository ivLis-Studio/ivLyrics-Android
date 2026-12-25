package kr.ivlis.ivlyricsandroid;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class ReleaseNotesTest {
    private static final String NOTES = String.join("\r\n",
            "# ivLyrics Android v9.9.9",
            "",
            "- Android version: `9.9.9` (`999`)",
            "- Compare: https://github.com/ivLis-Studio/ivLyrics-Android/compare/v9.9.8...v9.9.9",
            "",
            "## 한국어",
            "### 요약",
            "가사 번역을 보완했습니다.",
            "### 가사 번역",
            "- **외국어 구절**: `Google`에는 [구절](https://example.com)만 보냅니다.",
            "- 이름 없는 항목",
            "### 비어 있는 부분",
            "### 유지 관리",
            "- **9.9.9 (999)**: versionCode를 올렸습니다.",
            "### 다운로드",
            "- `ivLyrics-Android-v9.9.9-release.apk`: 서명된 APK입니다.",
            "",
            "## English",
            "### Summary",
            "Improves translations.",
            "### Lyrics Translation",
            "- **Foreign phrases**: Only phrases are sent.",
            "### Maintenance",
            "- Raised versionCode.",
            "### Downloads",
            "- `ivLyrics-Android-v9.9.9-release.apk`: Signed APK.",
            "",
            "## APK SHA-256",
            "- `ivLyrics-Android-v9.9.9-release.apk`: `f30595e0`",
            "",
            "**Full Changelog**: https://github.com/ivLis-Studio/ivLyrics-Android/compare/v9.9.8...v9.9.9");

    @Test public void showsWhatChangedInTheLanguageOfTheApp() {
        assertEquals("text  가사 번역을 보완했습니다.\n"
                + "heading  가사 번역\n"
                + "item 외국어 구절 Google에는 구절만 보냅니다.\n"
                + "item  이름 없는 항목", describe(ReleaseNotes.parse(NOTES, "ko")));
        String english = "text  Improves translations.\n"
                + "heading  Lyrics Translation\n"
                + "item Foreign phrases Only phrases are sent.";
        assertEquals(english, describe(ReleaseNotes.parse(NOTES, "en")));
        assertEquals(english, describe(ReleaseNotes.parse(NOTES, "ja")));
        assertEquals(english, describe(ReleaseNotes.parse(NOTES, null)));
    }

    @Test public void fallsBackToTheTextThatExists() {
        String korean = "## 한국어\n### 요약\n고쳤습니다.";
        assertEquals("text  고쳤습니다.", describe(ReleaseNotes.parse(korean, "en")));
        assertEquals("text  Fixed.", describe(ReleaseNotes.parse("## English\nFixed.", "ko")));
        assertEquals("text  First.\nheading  Fixes\nitem  One\nitem  Two",
                describe(ReleaseNotes.parse("First.\n## Fixes\n- One\n* Two\n## Downloads\n- app.apk", "ko")));
    }

    @Test public void acceptsNotesWithNothingToShow() {
        assertTrue(ReleaseNotes.parse(null, "ko").isEmpty());
        assertTrue(ReleaseNotes.parse(" \n\n", "en").isEmpty());
        assertTrue(ReleaseNotes.parse("## Downloads\n- app.apk", "en").isEmpty());
    }

    private static String describe(List<ReleaseNotes.Block> blocks) {
        StringBuilder text = new StringBuilder();
        for (ReleaseNotes.Block block : blocks) {
            if (text.length() > 0) text.append('\n');
            text.append(block.kind == ReleaseNotes.HEADING ? "heading" : block.kind == ReleaseNotes.ITEM ? "item" : "text")
                    .append(' ').append(block.title).append(' ').append(block.text);
        }
        return text.toString();
    }
}
