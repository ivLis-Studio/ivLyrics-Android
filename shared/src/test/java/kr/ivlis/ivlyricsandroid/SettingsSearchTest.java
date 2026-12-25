package kr.ivlis.ivlyricsandroid;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import org.junit.Test;
import static org.junit.Assert.*;

/** The search in the settings and in the sheets with many choices. */
public final class SettingsSearchTest {
    @Test public void everyTextIsFoundInTheLettersItsLanguageTypes() {
        for (AiLyricsSettings.Language language : AppI18n.UI_LANGUAGES) {
            Locale locale = Locale.forLanguageTag(language.code);
            for (String text : AppI18n.buildStrings(new LinkedHashSet<>(Arrays.asList("en", language.code))).get(language.code).values()) {
                String compared = SettingsKit.searchable(text);
                assertEquals("the place of a match fits the text: " + text, text.length(), compared.length());
                assertEquals(language.code, compared, SettingsKit.searchable(text.toLowerCase(locale)));
            }
        }
    }

    @Test public void bothTurkishIsAreOneLetterToTheSearch() {
        assertEquals("ispanyolca", SettingsKit.searchable("\u0130spanyolca"));
        assertEquals(SettingsKit.searchable("\u0131\u015f\u0131k"), SettingsKit.searchable("I\u015eIK"));
    }
}
