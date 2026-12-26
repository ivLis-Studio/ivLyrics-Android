package kr.ivlis.ivlyricsandroid;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Switch;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/** Fingers, keys and screen readers on the settings pages. */
@android.annotation.TargetApi(30)
public final class SettingsInteractionRegressionTest extends UiDriver {
    /** Long after any test: while it lies ahead, a page counts as still coming in. */
    private void pageArrives(boolean arrives) {
        onMain(() -> activity.put("settingsPageSettledAt", arrives ? SystemClock.uptimeMillis() + 600000L : 0L));
    }

    @Test public void anEarlySwipeScrollsTheNewPage() {
        launch("en");
        open("system");
        pageArrives(true);
        View host = activity.view("settingsPageHost");
        float x = onScreen(host).exactCenterX(), y = onScreen(host).centerY();
        swipe(x, y + dp(140), x, y - dp(140));
        await("the page follows the finger", () -> scroll().getScrollY() > dp(80));
        assertEquals("system", route());
        assertTrue("nothing was pressed", sheets().isEmpty());
    }

    @Test public void anEarlyTapPressesNothing() {
        launch("en");
        open("general");
        Switch translate = (Switch) activity.view("metadataTranslationSwitch");
        boolean before = translate.isChecked();
        float[] point = target(translate);
        pageArrives(true);
        touch(MotionEvent.ACTION_DOWN, point[0], point[1]);
        touch(MotionEvent.ACTION_UP, point[0], point[1]);
        SystemClock.sleep(300);
        onMain(() -> assertEquals("the second half of a double tap", before, translate.isChecked()));
        pageArrives(false);
        tap(translate);
        onMain(() -> {
            assertEquals("the same touch a moment later", !before, translate.isChecked());
            assertEquals(!before, settings().snapshot().metadataTranslationEnabled);
        });
    }

    @Test public void aDoubleTapOpensOnePageAndOneSheet() {
        animations(true);
        launch("en");
        open("home");
        float[] menu = target(activity.view("settingsHomeMenus").findViewWithTag("menu:general"));
        doubleTap(menu, 60);
        await("one page is open", () -> "general".equals(route()) && page().isShown());
        SystemClock.sleep(500);
        assertTrue("the second tap did not open a sheet of the new page", sheets().isEmpty());
        for (int gap : new int[]{0, 60, 150, 230}) {
            float[] row = target(activity.view("uiLanguageSelectButton"));
            doubleTap(row, gap);
            awaitSheet();
            SystemClock.sleep(200);
            onMain(() -> assertEquals("one sheet, " + gap + "ms apart", 1, sheets().size()));
            key(KeyEvent.KEYCODE_BACK);
            awaitNoSheet();
        }
        useKeys();
        onMain(() -> assertTrue(activity.view("uiLanguageSelectButton").requestFocus()));
        doublePress(KeyEvent.KEYCODE_DPAD_CENTER);
        SettingsSheet byKeys = awaitSheet();
        onMain(() -> assertEquals("keys start at the current choice", "en",
                String.valueOf(panel(byKeys).findFocus() == null ? null : panel(byKeys).findFocus().getTag())));
        key(KeyEvent.KEYCODE_BACK);
        awaitNoSheet();
        onMain(() -> assertEquals("no language was chosen", "en", settings().snapshot().uiLang));
    }

    @Test public void thePlayerIsOutOfReachOnlyWhileSettingsCoverIt() { coveredPlayer(true); }
    @Test public void thePlayerIsOutOfReachOnlyWhileSettingsCoverItWithoutAnimations() { coveredPlayer(false); }

    private void coveredPlayer(boolean animated) {
        animations(animated);
        launch("en");
        String play = text("debug.play_pause");
        onMain(() -> activity.call("showSettingsPanel", new Class<?>[]{boolean.class}, false));
        await("settings are closed", () -> activity.view("settingsPanel").getVisibility() == View.GONE);
        assertReach(play, true);
        tap(find(activity.view("mainPage"), View.class, text("settings.title")), 44);
        await("settings are open", () -> activity.view("settingsPanel").isShown() && activity.view("settingsPanel").getAlpha() == 1f);
        assertReach(play, false);
        assertNotNull("settings are read out", node(text("tab.general")));
        tap(activity.view("settingsNavBackButton"));
        await("settings are closed again", () -> activity.view("settingsPanel").getVisibility() == View.GONE);
        assertReach(play, true);
        // The log is the other full page over the player.
        onMain(() -> activity.call("toggleDebugPanel"));
        await("the log is open", () -> activity.view("debugPanel").isShown());
        assertReach(null, false);
        key(KeyEvent.KEYCODE_BACK);
        await("Back closes the log", () -> !activity.view("debugPanel").isShown());
        assertFalse(activity.isFinishing());
        assertReach(play, true);
    }

    private void assertReach(String control, boolean reachable) { assertReach(control, reachable, "mainPage"); }

    private void assertReach(String control, boolean reachable, String page) {
        ViewGroup player = (ViewGroup) activity.view(page);
        await("the player is " + (reachable ? "" : "not ") + "reachable", () ->
                (player.getDescendantFocusability() == ViewGroup.FOCUS_BLOCK_DESCENDANTS) != reachable
                        && (player.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS) != reachable);
        if (control != null) await(control + " for a screen reader: " + reachable, () -> (node(control) != null) == reachable);
        useKeys();
        for (int press = 0; press < 8; press++) {
            key(KeyEvent.KEYCODE_DPAD_DOWN);
            boolean[] inside = {false};
            onMain(() -> {
                for (View each = activity.getCurrentFocus(); each != null; each = each.getParent() instanceof View ? (View) each.getParent() : null) {
                    inside[0] |= each == player;
                }
            });
            if (!reachable) assertFalse("the focus went behind the page, press " + press, inside[0]);
            else if (inside[0]) break;
            else assertTrue("keys reach the player", press < 7);
        }
        instrumentation.setInTouchMode(true);
    }

    /** What a screen reader finds in the active window. */
    private AccessibilityNodeInfo node(String label) {
        List<AccessibilityNodeInfo> open = new ArrayList<>(Collections.singletonList(instrumentation.getUiAutomation().getRootInActiveWindow()));
        while (!open.isEmpty()) {
            AccessibilityNodeInfo node = open.remove(0);
            if (node == null) continue;
            CharSequence name = node.getContentDescription() == null ? node.getText() : node.getContentDescription();
            // The test connection also sees what is marked as hidden; a screen reader leaves that out.
            if (name != null && name.toString().startsWith(label) && node.isVisibleToUser()
                    && node.isImportantForAccessibility()) return node;
            for (int index = 0; index < node.getChildCount(); index++) open.add(node.getChild(index));
        }
        return null;
    }

    // ------------------------------------------------------------------ what unfolds

    @Test public void whatUnfoldsSaysWhetherItIsOpen() {
        launch("en");
        open("appearance");
        useKeys();
        String slot = AiLyricsSettings.TYPOGRAPHY_SLOTS.get(0).id;
        View head = ((ViewGroup) ((java.util.Map<?, ?>) activity.value("typographyRows")).get(slot)).getChildAt(0);
        assertUnfolds(head, false);
        onMain(() -> assertTrue(head.performAccessibilityAction(AccessibilityNodeInfo.ACTION_EXPAND, null)));
        assertUnfolds(head, true);
        onMain(() -> assertTrue(head.performAccessibilityAction(AccessibilityNodeInfo.ACTION_COLLAPSE, null)));
        assertUnfolds(head, false);
        // The preview has one button to fold it and another one to bring it back.
        View fold = activity.view("settingsPreviewToggle"), unfold = activity.view("settingsPreviewClosed");
        for (View[] step : new View[][]{{fold, unfold}, {unfold, fold}}) {
            onMain(() -> assertTrue(step[0].requestFocus()));
            assertUnfolds(step[0], step[0] == fold);
            key(KeyEvent.KEYCODE_ENTER);
            await("the keys go on at the button that undoes it", () -> step[1].isShown() && step[1].isFocused() && !step[0].isShown());
        }
    }

    private void assertUnfolds(View button, boolean open) {
        onMain(() -> {
            List<AccessibilityNodeInfo.AccessibilityAction> actions = button.createAccessibilityNodeInfo().getActionList();
            assertEquals(open, actions.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE));
            assertEquals(!open, actions.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND));
        });
    }

    // ------------------------------------------------------------------ values

    @Test public void aNumberCanBeTypedBesideItsSlider() {
        launch("en");
        open("vinyl");
        SeekBar slider = (SeekBar) activity.view("vinylAlbumSizeSeekBar");
        EditText number = (EditText) find((View) slider.getParent(), view -> view instanceof EditText);
        assertValue(slider, number, 100);
        type(number, "250");
        assertValue(slider, number, 140);
        type(number, "85");
        assertValue(slider, number, 85);
        type(number, "");
        assertValue(slider, number, 85);
        // Going on to another number keeps what was typed, as Done does.
        tap(number);
        instrumentation.sendStringSync("12");
        tap(find((View) activity.view("vinylRecordSizeSeekBar").getParent(), view -> view instanceof EditText));
        assertValue(slider, number, 70);
        useKeys();
        onMain(() -> assertTrue(slider.requestFocus()));
        for (int press = 0; press < 3; press++) key(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue("keys move the slider", slider.getProgress() > 0);
        assertValue(slider, number, 70 + slider.getProgress());
    }

    private void type(EditText number, String value) {
        tap(number);
        await("the number can be edited", () -> number.hasFocus() && number.getSelectionEnd() - number.getSelectionStart() == number.length());
        if (value.isEmpty()) key(KeyEvent.KEYCODE_DEL);
        else instrumentation.sendStringSync(value);
        key(KeyEvent.KEYCODE_ENTER);
        onMain(number::clearFocus);
    }

    private void assertValue(SeekBar slider, EditText number, int value) {
        await("the size is " + value, () -> settings().snapshot().vinyl.albumSizePercent == value && slider.getProgress() == value - 70
                && String.valueOf(value).contentEquals(number.getText()));
        onMain(() -> {
            AccessibilityNodeInfo said = slider.createAccessibilityNodeInfo();
            assertEquals("a screen reader says the value, not the place on the track", value + "%", String.valueOf(said.getStateDescription()));
            assertEquals(text("vinyl.settings.album_size"), said.getContentDescription().toString());
        });
    }

    @Test public void theKeyboardLeavesTheFieldInView() {
        launch("en");
        for (String route : new String[]{"home", "providers", "vinyl", "system", "ai.item"}) {
            if ("ai.item".equals(route)) {
                onMain(() -> activity.call("openAiProviderPage", new Class<?>[]{AiLyricsSettings.Provider.class}, AiLyricsSettings.aiProviderById("chatgpt")));
                await("the provider is open", () -> route.equals(route()) && still(page()));
            } else {
                open(route);
            }
            List<View> fields = new ArrayList<>();
            onMain(() -> { for (View view : shown(page())) if (view instanceof EditText && view.isEnabled()) fields.add(view); });
            assertFalse(route + " has a field", fields.isEmpty());
            // The last one is the one the keyboard would cover.
            View field = fields.get(fields.size() - 1);
            tap(field);
            await(route + ": the keyboard is open under " + label(field), () -> field.hasFocus() && keyboard(field) > dp(120));
            await(route + ": the field stands above the keyboard", () -> onScreen(field).bottom <= onScreen(field.getRootView()).bottom - keyboard(field)
                    && onScreen(field).top >= onScreen(scroll()).top);
            key(KeyEvent.KEYCODE_BACK);
            await(route + ": Back closes only the keyboard", () -> keyboard(field) == 0 && route.equals(route()));
        }
    }

    // ------------------------------------------------------------------ the menus over the lyrics

    @Test public void theSongMenuKeepsWhatWasTypedInBothThemes() {
        launch("en");
        SharedPreferences chosen = activity.getSharedPreferences("settings_ui", 0);
        for (String theme : new String[]{"dark", "light"}) {
            onMain(() -> {
                chosen.edit().putString("theme", theme).apply();
                activity.call("rebuildSettingsPanelInPlace");
                activity.popup("lrclib");
                ((EditText) activity.view("lyricsManualSearchTitleInput")).setText("typed in the " + theme + " theme");
                ((ViewGroup) activity.view("lyricsManualSearchResultsContainer")).addView(new View(activity));
                View panel = activity.view("lyricsLanguageSettingsPanel");
                activity.dismissPopup();
                activity.popup("sync");
                activity.dismissPopup();
                activity.popup("lrclib");
                assertSame("the menu is not built again", panel, activity.view("lyricsLanguageSettingsPanel"));
                assertEquals("typed in the " + theme + " theme", ((EditText) activity.view("lyricsManualSearchTitleInput")).getText().toString());
                assertEquals("results stay", 1, ((ViewGroup) activity.view("lyricsManualSearchResultsContainer")).getChildCount());
                assertEquals("dark over the lyrics", SettingsPalette.DARK, ((SettingsKit) activity.value("trackPanelKit")).p);
                activity.dismissPopup();
            });
        }
        chosen.edit().remove("theme").commit();
    }

    @Test public void theSwitchesOfMotionLyricsFollowADraggedThumb() {
        animations(true);
        Bundle extras = new Bundle();
        extras.putString("uiTrackTheme", "dark");
        extras.putBoolean("uiMotionOptions", true);
        extras.putBoolean("uiMotionProvider", true);
        launch("en", "en", 1f, false, true, extras);
        await("the options are open", () -> activity.view("motionLyricsModeView") != null
                && ((View) read(activity.view("motionLyricsModeView"), "optionsPanel")).isShown());
        View motion = activity.view("motionLyricsModeView");
        SharedPreferences saved = activity.getSharedPreferences("ivlyrics_motion_lyrics", 0);
        for (int round = 0; round < 2; round++) {
            boolean safe = (Boolean) read(motion, "motionSafe"), ai = (Boolean) read(motion, "preferAiDirection");
            dragThumb((Switch) read(motion, "safeSwitch"));
            await("calm movement " + !safe, () -> (Boolean) read(motion, "motionSafe") != safe && saved.getBoolean("safe", safe) != safe);
            dragThumb((Switch) read(motion, "directionSwitch"));
            await("directed by AI " + !ai, () -> (Boolean) read(motion, "preferAiDirection") != ai
                    && saved.getString("direction", "").equals(ai ? "local" : "ai"));
        }
    }

    private void dragThumb(Switch toggle) {
        target(toggle, 44);
        android.graphics.Rect thumb = toggle.getThumbDrawable().getBounds(), place = onScreen(toggle);
        float x = place.left + thumb.exactCenterX(), y = place.top + thumb.exactCenterY();
        float end = x + dp(toggle.isChecked() ? -60 : 60);
        boolean before = toggle.isChecked();
        swipe(x, y, end, y);
        await("the switch has turned", () -> toggle.isChecked() != before);
    }

    // ------------------------------------------------------------------ rows that apply only sometimes

    @Test public void rowsThatApplyOnlySometimesComeAndGo() {
        animations(true);
        launch("en");
        open("appearance");
        String[] video = {"videoFallbackChoice", "videoAspectChoice"};
        assertRows(false, false);
        tap(((SettingsKit.Choice) activity.value("backgroundModeChoice")).items.get(modeIndex(AiLyricsSettings.BACKGROUND_MODE_VIDEO)));
        assertRows(true, false);
        SettingsKit.Choice fallback = (SettingsKit.Choice) activity.value(video[0]);
        tap(fallback.items.get(2));
        assertRows(true, true);
        tap(((SettingsKit.Choice) activity.value("backgroundModeChoice")).items.get(modeIndex(AiLyricsSettings.BACKGROUND_MODE_GRADIENT)));
        assertRows(false, false);
        // Search shows such a row and says what it depends on.
        String name = text("appearance.video_aspect");
        open("home");
        onMain(() -> ((EditText) activity.view("settingsSearchInput")).setText(name));
        tap(find(activity.view("settingsSearchResults"), View.class, name + ", "));
        await("the row is shown with its condition", () -> "appearance".equals(route())
                && ((SettingsKit.Choice) activity.value(video[1])).view.isShown()
                && find(page(), view -> label(view).equals(text("settings.shown_when_format").replace("{value}", text("setting.background_mode"))
                        .replace("%s", text("setting.background_mode")))) != null);
    }

    /** In lower case the first letter of İznini has a second character that no keyboard types. */
    @Test public void aTurkishTitleIsFoundAsItIsTyped() {
        launch("tr");
        open("home");
        String title = text("button.open_overlay_permission");
        assertTrue(title, title.contains("İzni"));
        tap(activity.view("settingsSearchInput"));
        instrumentation.sendStringSync("izni");
        await("the row is found", () -> find(activity.view("settingsSearchResults"), view -> label(view).startsWith(title + ", ")) != null);
    }

    private static int modeIndex(String mode) {
        for (int index = 0; index < AiLyricsSettings.BACKGROUND_MODES.size(); index++) {
            if (AiLyricsSettings.BACKGROUND_MODES.get(index).id.equals(mode)) return index;
        }
        throw new AssertionError(mode);
    }

    private void assertRows(boolean video, boolean solid) {
        await("video rows " + video + ", colour row " + solid, () -> {
            View aspect = ((SettingsKit.Choice) activity.value("videoAspectChoice")).view;
            View color = activity.view("backgroundSolidColorGroup");
            return aspect.isShown() == video && activity.view("backgroundVideoScaleGroup").isShown() == video
                    && color.isShown() == solid && opaque(aspect) && opaque(color) && !page().isLayoutRequested();
        });
    }

    private static boolean opaque(View view) {
        for (View each = view; each != null; each = each.getParent() instanceof View ? (View) each.getParent() : null) {
            if (each.getAlpha() != 1f || each.getTransitionAlpha() != 1f) return !view.isShown();
        }
        return true;
    }

    // ------------------------------------------------------------------ rotation, language, keys

    @Test public void rotationAndALanguageChangeKeepThePage() {
        animations(true);
        launch("en");
        open("home");
        tap(activity.view("settingsHomeMenus").findViewWithTag("menu:lyrics"));
        // In the middle of the page's movement.
        rotate(true);
        await("the page is open in landscape", () -> isLandscape() && "lyrics".equals(route()) && page().isShown()
                && activity.view("settingsPanel").getAlpha() == 1f);
        rotate(false);
        await("and upright again", () -> !isLandscape() && "lyrics".equals(route()) && page().isShown());
        open("general");
        float[] seen = {1f};
        tap(activity.view("uiLanguageSelectButton"));
        SettingsSheet languages = awaitSheet();
        instrumentation.setInTouchMode(true);
        tap(find(panel(languages), view -> "sheet.search".equals(view.getTag())));
        instrumentation.sendStringSync("germ");
        await("one language is left", () -> choices(languages).size() == 1);
        onMain(() -> choices(languages).get(0).performClick());
        onMain(() -> seen[0] = activity.view("settingsPanel").getAlpha());
        assertEquals("the player does not show through", 1f, seen[0], 0f);
        awaitNoSheet();
        await("the page is there in German", () -> "general".equals(route()) && page().isShown()
                && label(page().getChildAt(0)).equals(AppI18n.t("de", "tab.general")));
        assertEquals("de", settings().snapshot().uiLang);
        assertReach(null, false);
    }

    @Test public void settingsAreOpenAgainAfterTheSystemRecreatesTheApp() {
        launch("en");
        open("system");
        onMain(() -> scroll().scrollTo(0, dp(300)));
        int place = scroll().getScrollY();
        assertTrue(place > 0);
        recreate();
        await("the same page at the same place", () -> "system".equals(route()) && activity.view("settingsPanel").isShown()
                && page().isLaidOut() && Math.abs(scroll().getScrollY() - place) < dp(2));
        assertReach(null, false);
        open("providers");
        onMain(() -> {
            SettingsProviderList list = (SettingsProviderList) activity.value("lyricsProviderList");
            list.opener((String) list.used().getChildAt(0).getTag()).performClick();
        });
        await("the provider is open", () -> "providers.item".equals(route()) && still(page()));
        String title = label(page().getChildAt(0));
        recreate();
        await("it is open again", () -> "providers.item".equals(route()) && still(page()));
        assertEquals(title, label(page().getChildAt(0)));
        key(KeyEvent.KEYCODE_BACK);
        await("Back goes on to the list", () -> "providers".equals(route()) && still(page()));
        // Settings that were closed stay closed.
        onMain(() -> activity.call("showSettingsPanel", new Class<?>[]{boolean.class}, false));
        recreate();
        assertTrue(activity.view("settingsPanel") == null || !activity.view("settingsPanel").isShown());
        assertReach(text("debug.play_pause"), true);
    }

    @Test public void settingsOpenedFromTheLyricsPageStayInFrontOfIt() {
        animations(true);
        launch("en");
        onMain(() -> activity.call("showSettingsPanel", new Class<?>[]{boolean.class}, false));
        await("settings are closed", () -> activity.view("settingsPanel").getVisibility() == View.GONE);
        onMain(() -> activity.call("showLyricsPage", new Class<?>[]{boolean.class}, true));
        await("the lyrics page is open", () -> still(activity.view("lyricsPage")));
        onMain(() -> activity.call("showSettingsPanel", new Class<?>[]{boolean.class}, true));
        open("general");
        assertInFront("settingsPanel");
        onMain(() -> {
            settings().setUiLang("de");
            activity.call("applyUiLanguageChange");
        });
        assertInFront("settingsPanel");
        assertEquals("general", route());
        key(KeyEvent.KEYCODE_BACK);
        key(KeyEvent.KEYCODE_BACK);
        await("Back leads to the lyrics page", () -> activity.view("settingsPanel").getVisibility() == View.GONE);
        assertInFront("lyricsPage");
        onMain(() -> activity.call("showSettingsPanel", new Class<?>[]{boolean.class}, true));
        for (boolean landscape : new boolean[]{true, false}) {
            rotate(landscape);
            await("the window has turned", () -> isLandscape() == landscape && page().isShown());
            assertInFront("settingsPanel");
        }
    }

    @Test public void theLyricsPageWaitsBehindSettingsThatAreOpenAgain() {
        animations(true);
        launch("en");
        onMain(() -> activity.call("showSettingsPanel", new Class<?>[]{boolean.class}, false));
        await("settings are closed", () -> activity.view("settingsPanel").getVisibility() == View.GONE);
        onMain(() -> activity.call("showLyricsPage", new Class<?>[]{boolean.class}, true));
        await("the lyrics page is open", () -> still(activity.view("lyricsPage")));
        onMain(() -> activity.call("showSettingsPanel", new Class<?>[]{boolean.class}, true));
        open("general");
        recreate();
        // The fixture has no playback, which is what asks for this when the app resumes.
        onMain(() -> activity.call("consumeOpenLyricsPageRequest"));
        await("the lyrics page is open again", () -> Boolean.TRUE.equals(activity.value("lyricsPageVisible")) && still(activity.view("lyricsPage")));
        assertInFront("settingsPanel");
        assertEquals("general", route());
        key(KeyEvent.KEYCODE_BACK);
        key(KeyEvent.KEYCODE_BACK);
        await("Back leads to the lyrics page", () -> activity.view("settingsPanel").getVisibility() == View.GONE);
        assertInFront("lyricsPage");
        // The shortcut over Spotify asks for the lyrics, whatever is open.
        onMain(() -> activity.call("showSettingsPanel", new Class<?>[]{boolean.class}, true));
        assertInFront("settingsPanel");
        onMain(() -> activity.call("onNewIntent", new Class<?>[]{android.content.Intent.class},
                new android.content.Intent().putExtra(BaseLyricsActivity.EXTRA_OPEN_LYRICS_PAGE, true)));
        await("the lyrics replace the settings", () -> activity.view("settingsPanel").getVisibility() == View.GONE);
        assertInFront("lyricsPage");
        assertReach(null, true, "lyricsPage");
    }

    /** What a finger in the middle of the screen would touch, once nothing moves. */
    private void assertInFront(String page) {
        SystemClock.sleep(450);
        await(page + " is in front", () -> {
            ViewGroup root = (ViewGroup) activity.view("rootView");
            View front = null;
            for (int index = 0; index < root.getChildCount(); index++) {
                View child = root.getChildAt(index);
                if (child.isShown() && child.getAlpha() > 0f && child.getWidth() == root.getWidth() && child.getTranslationY() == 0f) front = child;
            }
            return front == activity.view(page);
        });
    }

    @Test public void aRemoteWalksThroughAPageInOrder() { walk(true); }
    @Test public void aKeyboardWalksThroughAPageInOrder() { walk(false); }

    private void walk(boolean remote) {
        launch("en");
        useKeys();
        for (String route : new String[]{"home", "general", "providers", "appearance", "lyrics", "player", "vinyl", "system"}) {
            open(route);
            onMain(() -> assertTrue(activity.view("settingsNavBackButton").requestFocus()));
            List<View> visited = new ArrayList<>();
            for (int press = 0; press < 90; press++) {
                View last = visited.isEmpty() ? activity.view("settingsNavBackButton") : visited.get(visited.size() - 1);
                if (remote) remote(KeyEvent.KEYCODE_DPAD_DOWN);
                else key(KeyEvent.KEYCODE_TAB);
                View[] now = {null};
                // A text field gives the key to the software keyboard first, which may hand it back late.
                for (long end = SystemClock.uptimeMillis() + 1000; ; SystemClock.sleep(20)) {
                    onMain(() -> now[0] = activity.getCurrentFocus());
                    if (now[0] != last || SystemClock.uptimeMillis() > end) break;
                }
                if (now[0] == null || now[0] == last) break;
                // After the last control Tab starts over.
                if (!remote && now[0] == activity.view("settingsNavBackButton")) break;
                assertFalse(route + ": the focus goes round in circles at " + label(now[0]), visited.contains(now[0]));
                visited.add(now[0]);
            }
            onMain(() -> {
                List<View> controls = new ArrayList<>();
                for (View view : shown(page())) {
                    if (view.isFocusable() && view.isEnabled() && (view.isClickable() || view instanceof SeekBar || view instanceof EditText)) controls.add(view);
                }
                int last = 0;
                for (View view : visited) {
                    int top = onScreen(view).top + scrollOf(view);
                    assertTrue(route + ": goes back up to " + label(view), top >= last - dp(12));
                    last = top;
                }
                View end = visited.get(visited.size() - 1), bottom = controls.get(controls.size() - 1);
                assertTrue(route + ": ends at " + label(end) + " after " + visited.size() + " controls, the last one is " + label(bottom),
                        end == bottom || remote && onScreen(end).bottom > onScreen(bottom).top);
                if (remote) return;
                for (View control : controls) assertTrue(route + ": Tab never reaches " + label(control), visited.contains(control));
            });
        }
    }

    private int scrollOf(View view) {
        for (View each = view; each != null; each = each.getParent() instanceof View ? (View) each.getParent() : null) {
            if (each == scroll()) return scroll().getScrollY();
        }
        return 0;
    }

    @Test public void insideSpotifyOnlyItsOwnSettingsAreOffered() {
        launch("en", "en", 1f, true, false);
        open("home");
        onMain(() -> {
            for (String route : new String[]{"player", "appearance", "general", "ai", "system", "current_track"}) activity.settings(route);
            for (String own : new String[]{"albumArtOpenLpSwitch", "landscapeAutoHideControlsSwitch", "pipOrientationChoice", "vinylAlbumSizeSeekBar",
                    "typographyMainList", "culturalAnnotationVinylColumn", "updateStatusView", "spotifyClientIdInput", "overlayPermissionButton",
                    "pipModeTile", "vinylModeTile"}) {
                assertNull("only the app has " + own, activity.value(own));
            }
            assertTrue("no preview items of the app's player", ((List<?>) activity.value("previewItemChips")).isEmpty());
            assertNull(activity.view("settingsHomeMenus").findViewWithTag("menu:vinyl"));
            activity.settings("vinyl");
            assertEquals("its menu does not exist", "home", route());
            assertNotNull("the card inside Spotify is", activity.value("playerCardBackgroundSwitch"));
        });
    }
}
