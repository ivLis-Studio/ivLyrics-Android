package kr.ivlis.ivlyricsandroid;

import android.graphics.Rect;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Every page, popup and sheet of the settings at real window sizes: nothing cut off, torn, too small to touch
 * or without a name. {@code -e languages all} looks at all languages of the app instead of the few that are
 * most likely to break (long German words, Arabic from right to left, tall Thai letters, Korean phrases,
 * the vowel signs of Bengali).
 */
@android.annotation.TargetApi(30)
public final class SettingsLayoutRegressionTest extends UiDriver {
    private static final String[] PAGES = {"home", "general", "providers", "ai", "appearance", "lyrics", "player", "vinyl", "system", "current_track"};
    private static final String[] TRACK_TABS = {"language", "video", "sync", "background", "lrclib"};
    private static final String[] SHEETS = {"language", "consent", "loading", "failure", "research", "update", "search",
            "choices", "few", "confirm", "color", "connection", "video", "guide"};
    /** Inside Spotify there is no search without a song, no update of its own and no setup. */
    private static final List<String> APP_ONLY_SHEETS = Arrays.asList("search", "update", "guide");

    @Test public void smallPhone() { check(320, 640, false, false, 1f, "de", "ko", "ar", "bn"); }
    @Test public void smallPhoneLargeText() { check(320, 640, false, false, 2f, "de", "th", "ar"); }
    @Test public void phoneLargerText() { check(411, 891, false, false, 1.3f, "en"); }
    @Test public void phoneOnItsSide() { check(360, 740, true, false, 1.3f, "ko"); }
    @Test public void tablet() { check(800, 1280, false, false, 1f, "ar"); }
    @Test public void insideSpotify() { check(360, 740, false, true, 1.3f, "de"); }

    @Test public void textIsReadableInTheDarkTheme() { contrast(SettingsPalette.DARK); }
    @Test public void textIsReadableInTheLightTheme() { contrast(SettingsPalette.LIGHT); }

    private void contrast(SettingsPalette palette) {
        animations(false);
        display(411, 891);
        // A permission that is there has a quieter row, and so far the other one is missing.
        String icon = InstrumentationRegistry.getInstrumentation().getTargetContext().getPackageName() + " SYSTEM_ALERT_WINDOW ";
        boolean allowed = android.provider.Settings.canDrawOverlays(InstrumentationRegistry.getInstrumentation().getTargetContext());
        shell("appops set " + icon + "allow");
        try { contrastOfEverything(palette); }
        finally { if (!allowed) shell("appops set " + icon + "default"); }
    }

    private void contrastOfEverything(SettingsPalette palette) {
        launch("en");
        assertTrue("the icon may float", android.provider.Settings.canDrawOverlays(activity));
        android.content.SharedPreferences chosen = activity.getSharedPreferences("settings_ui", 0);
        onMain(() -> {
            chosen.edit().putString("theme", palette.dark ? "dark" : "light").apply();
            activity.call("rebuildSettingsPanelInPlace");
        });
        LayoutInspector inspector = new LayoutInspector(activity, "en");
        for (String page : PAGES) {
            open(page);
            onMain(() -> {
                assertSame("the theme that was chosen", palette, kit().p);
                inspector.contrast(page, page(), palette.bg);
                inspector.contrast(page + " bar", (ViewGroup) activity.view("settingsNavBackButton").getParent(), palette.bg);
            });
        }
        for (AiLyricsSettings.Provider provider : AiLyricsSettings.PROVIDERS) {
            onMain(() -> activity.call("openAiProviderPage", new Class<?>[]{AiLyricsSettings.Provider.class}, provider));
            await(provider.id + " stands still", () -> still(page()));
            onMain(() -> inspector.contrast(provider.id, page(), palette.bg));
        }
        for (String name : SHEETS) {
            onMain(() -> activity.openSheet(name));
            SettingsSheet sheet = awaitSheet();
            onMain(() -> {
                inspector.contrast("sheet " + name, panel(sheet), palette.bg);
                sheet.dismiss();
            });
            awaitNoSheet();
        }
        // The next test starts in the theme the app starts with.
        chosen.edit().remove("theme").commit();
        assertNone(inspector.problems);
    }

    private static void assertNone(List<String> problems) {
        for (String problem : problems) android.util.Log.e("SettingsLayout", problem);
        assertTrue(problems.size() + " problems\n" + TextUtils.join("\n", problems), problems.isEmpty());
    }

    private static String[] languages(String... few) {
        return "all".equals(InstrumentationRegistry.getArguments().getString("languages"))
                ? AppI18n.UI_LANGUAGES.stream().map(language -> language.code).toArray(String[]::new) : few;
    }

    private void check(int width, int height, boolean landscape, boolean embedded, float fontScale, String... languages) {
        languages = languages(languages);
        animations(false);
        display(width, height);
        launch("en", languages[0], fontScale, embedded, landscape);
        List<String> problems = new ArrayList<>();
        for (String language : languages) {
            LayoutInspector inspector = new LayoutInspector(activity, language);
            onMain(() -> {
                settings().setUiLang(language);
                activity.call("rebuildSettingsPanelInPlace");
            });
            pages(inspector, language, embedded);
            trackPopup(inspector, language);
            sheets(inspector, language, embedded);
            // The log speaks the language the app was started in.
            if (language.equals(languages[0])) log(inspector, language);
            assertTrue("the pages were there to look at", inspector.texts > 200 && inspector.controls > 200);
            problems.addAll(inspector.problems);
        }
        assertNone(problems);
    }

    private void pages(LayoutInspector inspector, String language, boolean embedded) {
        // Rows that apply only sometimes stand on the page too.
        onMain(() -> settings().setBackgroundMode(AiLyricsSettings.BACKGROUND_MODE_VIDEO));
        for (String page : PAGES) {
            if (embedded && "vinyl".equals(page)) continue;
            open(page);
            if ("appearance".equals(page)) onMain(() -> activity.call("openTypographyRow", new Class<?>[]{String.class}, AiLyricsSettings.TYPOGRAPHY_SLOTS.get(0).id));
            page(inspector, language, page);
        }
        for (LyricsProviderSettings.Provider provider : LyricsProviderSettings.PROVIDERS) {
            onMain(() -> activity.call("openLyricsProviderPage", new Class<?>[]{String.class}, provider.id));
            page(inspector, language, "provider " + provider.id);
        }
        for (AiLyricsSettings.Provider provider : AiLyricsSettings.PROVIDERS) {
            onMain(() -> activity.call("openAiProviderPage", new Class<?>[]{AiLyricsSettings.Provider.class}, provider));
            page(inspector, language, "ai provider " + provider.id);
        }
        open("home");
        onMain(() -> ((EditText) activity.view("settingsSearchInput")).setText(text("typography.size").substring(0, 2)));
        page(inspector, language, "search");
        onMain(() -> ((EditText) activity.view("settingsSearchInput")).setText(""));
    }

    private void page(LayoutInspector inspector, String language, String name) {
        await(name + " stands still", () -> still(page()));
        onMain(() -> {
            // The title in the bar repeats the one on the page, and the menu only hints at what is set.
            inspector.oneLine.add(activity.view("settingsNavTitle"));
            inspector.oneLine.add(activity.view("settingsHomeTrack"));
            for (Object summary : ((Map<?, ?>) activity.value("settingsHomeSummaries")).values()) inspector.oneLine.add((View) summary);
            inspector.inspect(language + " " + name, activity.view("settingsPanel"));
            assertDirection(language, page());
            assertDirection(language, activity.view("settingsNavBackButton"));
        });
    }

    private void trackPopup(LayoutInspector inspector, String language) {
        for (String tab : TRACK_TABS) {
            View[] popup = {null};
            onMain(() -> popup[0] = activity.popup(tab));
            await("the track popup is there", () -> still(popup[0]) && popup[0].getWidth() > 0);
            onMain(() -> {
                inspector.inspect(language + " popup " + tab, popup[0]);
                assertDirection(language, activity.view("lyricsLanguageSettingsPanel"));
                activity.dismissPopup();
            });
        }
    }

    private void sheets(LayoutInspector inspector, String language, boolean embedded) {
        for (String name : SHEETS) {
            if (embedded && APP_ONLY_SHEETS.contains(name)) continue;
            onMain(() -> activity.openSheet(name));
            SettingsSheet sheet = awaitSheet();
            onMain(() -> {
                inspector.inspect(language + " sheet " + name, panel(sheet));
                assertDirection(language, panel(sheet));
                sheet.dismiss();
            });
            awaitNoSheet();
        }
    }

    private void log(LayoutInspector inspector, String language) {
        onMain(() -> activity.call("toggleDebugPanel"));
        await("the log is open", () -> activity.view("debugPanel").isShown() && still(activity.view("debugPanel")));
        onMain(() -> {
            inspector.inspect(language + " log", activity.view("debugPanel"));
            assertTrue("the log has a place: " + activity.view("logScrollView").getHeight(), activity.view("logScrollView").getHeight() >= dp(60));
            activity.call("toggleDebugPanel");
        });
        await("the log is closed", () -> !activity.view("debugPanel").isShown());
    }

    @Test public void motionLyricsOptions() {
        MotionLyricsModeView motion = motionOptions(360, 1.3f, "de");
        View options = (View) read(motion, "optionsPanel");
        LayoutInspector inspector = new LayoutInspector(activity, "de");
        onMain(() -> inspector.inspect("motion options", options));
        screenshot("motion-options");
        assertTrue(inspector.controls >= 8);
        assertNone(inspector.problems);
        assertSafeModeInSight("de, large text", motion);
        // What does not fit above it can be scrolled to.
        for (View choice : (View[]) read(motion, "rotationChips")) target(choice);
        assertSafeModeInSight("de, large text, scrolled", motion);
    }

    /** Safe mode is for people whom flashes can harm. On a phone in landscape it must not wait below the edge. */
    @Test public void motionLyricsShowSafeModeWithoutScrolling() {
        for (String language : languages("en", "ko", "ja", "ar")) {
            MotionLyricsModeView motion = motionOptions(411, 1f, language);
            Switch direction = (Switch) read(motion, "directionSwitch");
            onMain(() -> {
                assertDirection(language, (View) read(motion, "optionsPanel"));
                for (String row : new String[]{"intensityChips", "rotationChips"}) {
                    for (TextView choice : (TextView[]) read(motion, row)) assertEquals(language + ": lines of " + label(choice), 1, choice.getLineCount());
                }
            });
            onMain(() -> direction.setChecked(false));
            assertSafeModeInSight(language + ", built-in direction", motion);
            onMain(() -> direction.setChecked(true));
            assertSafeModeInSight(language + ", directed by AI", motion);
            onMain(() -> settings().setProviderProfile("chatgpt", "", "", "", 1024, 0.2f));
            await("no provider is left", () -> !direction.isEnabled());
            assertSafeModeInSight(language + ", no provider", motion);
            onMain(activity::finish);
            await("the fixture is gone", activity::isDestroyed);
        }
    }

    private void assertSafeModeInSight(String state, MotionLyricsModeView motion) {
        View safe = (View) read(motion, "safeSwitch");
        await(state + ": the options stand still", () -> still((View) read(motion, "optionsPanel")));
        screenshot("motion-options-" + state.replaceAll("[^a-zA-Z]+", "-"));
        onMain(() -> {
            Rect seen = new Rect();
            assertTrue(state + ": safe mode is out of sight", safe.getLocalVisibleRect(seen));
            assertEquals(state + ": safe mode is cut off", safe.getHeight(), seen.height());
        });
    }

    /** The options of motion lyrics on a phone in landscape of this height. */
    private MotionLyricsModeView motionOptions(int height, float fontScale, String language) {
        animations(true);
        display(height, 891);
        Bundle extras = new Bundle();
        extras.putString("uiTrackTheme", "dark");
        extras.putBoolean("uiMotionOptions", true);
        extras.putBoolean("uiMotionProvider", true);
        launch("en", language, fontScale, false, true, extras);
        await("the options are open", () -> activity.view("motionLyricsModeView") != null
                && ((View) read(activity.view("motionLyricsModeView"), "optionsPanel")).isShown());
        await("they stand still", () -> still((View) read(activity.view("motionLyricsModeView"), "optionsPanel")));
        return (MotionLyricsModeView) activity.view("motionLyricsModeView");
    }

    /** The app's language decides, and here the phone is in English. */
    private static void assertDirection(String language, View view) {
        assertEquals(language + ": " + label(view), TextUtils.getLayoutDirectionFromLocale(Locale.forLanguageTag(language)), view.getLayoutDirection());
    }
}
