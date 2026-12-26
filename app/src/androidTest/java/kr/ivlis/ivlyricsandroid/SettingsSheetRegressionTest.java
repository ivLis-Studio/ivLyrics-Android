package kr.ivlis.ivlyricsandroid;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.RadioButton;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/** The sheets that replaced the popups and dialogs: opening, choosing, typing, and every way to leave them. */
@android.annotation.TargetApi(30)
public final class SettingsSheetRegressionTest extends UiDriver {
    private static final String[] SHEETS = {"language", "consent", "loading", "failure", "research", "update", "search",
            "choices", "few", "confirm", "color", "connection", "video", "guide"};

    private SettingsSheet show(String name) {
        onMain(() -> activity.openSheet(name));
        return awaitSheet();
    }

    @Test public void everySheetClosesWithBackAndATouchOutside() {
        animations(true);
        launch("en");
        for (String name : SHEETS) {
            SettingsSheet sheet = show(name);
            assertInside(name, sheet);
            screenshot("sheet-" + name);
            back(sheet);
            awaitNoSheet();
            sheet = show(name);
            Rect panel = onScreen(panel(sheet));
            // Even the highest sheet leaves 40dp below the status bar.
            touch(MotionEvent.ACTION_DOWN, panel.exactCenterX(), panel.top - dp(20));
            touch(MotionEvent.ACTION_UP, panel.exactCenterX(), panel.top - dp(20));
            if ("language".equals(name)) {
                // It asks once per language, so a stray touch must not answer.
                SystemClock.sleep(400);
                assertEquals("a touch outside answers nothing", 1, sheets().size());
                tap(find(panel(sheet), view -> "sheet.close".equals(view.getTag())));
            }
            awaitNoSheet();
        }
        assertEquals("nothing was confirmed on the way", 0, activity.confirmedActions);
    }

    /** Back, and once more when it only closed the keyboard. The system drops a Back while the keyboard leaves. */
    private void back(SettingsSheet sheet) {
        key(KeyEvent.KEYCODE_BACK);
        if (sheets().isEmpty() || read(sheet, "closing").equals(true)) return;
        await("the keyboard has left", () -> keyboard(panel(sheet)) == 0);
        key(KeyEvent.KEYCODE_BACK);
    }

    private void assertInside(String name, SettingsSheet sheet) {
        onMain(() -> {
            Rect window = onScreen(panel(sheet).getRootView());
            Rect panel = onScreen(panel(sheet));
            assertTrue(name + " stands in its window: " + panel + " in " + window, window.contains(panel)
                    && (panel.top > window.top || window.height() < dp(360)));
            for (View view : shown((View) read(sheet, "footer"))) {
                if (!view.isClickable()) continue;
                Rect seen = new Rect();
                assertTrue(name + ": " + label(view) + " is whole", view.getLocalVisibleRect(seen)
                        && seen.height() == view.getHeight() && panel.contains(onScreen(view)));
            }
        });
    }

    @Test public void draggingDownClosesASheetAndAShortPullDoesNot() {
        animations(true);
        launch("en");
        SettingsSheet sheet = show("few");
        Rect panel = onScreen(panel(sheet));
        float x = panel.exactCenterX(), y = panel.top + dp(20);
        touch(MotionEvent.ACTION_DOWN, x, y);
        slide(x, y, x, y + dp(30), 6);
        SystemClock.sleep(200);
        touch(MotionEvent.ACTION_MOVE, x, y + dp(30));
        touch(MotionEvent.ACTION_UP, x, y + dp(30));
        await("a short pull goes back", () -> panel(sheet).getTranslationY() == 0f);
        assertEquals(1, sheets().size());
        swipe(x, y, x, y + panel.height() * 0.8f);
        awaitNoSheet();
        // A finger that rests on "Delete" and then pulls the sheet away has not chosen it.
        SettingsSheet question = show("confirm");
        int before = activity.confirmedActions;
        Rect confirm = onScreen(find(panel(question), view -> "sheet.confirm".equals(view.getTag())));
        touch(MotionEvent.ACTION_DOWN, confirm.exactCenterX(), confirm.exactCenterY());
        SystemClock.sleep(300);
        slide(confirm.exactCenterX(), confirm.exactCenterY(), confirm.exactCenterX(), confirm.exactCenterY() + dp(24), 6);
        touch(MotionEvent.ACTION_UP, confirm.exactCenterX(), confirm.exactCenterY() + dp(24));
        SystemClock.sleep(400);
        assertEquals("pulling the sheet by its button", before, activity.confirmedActions);
    }

    @Test public void aLongListIsSearchedAndChosenFrom() {
        launch("en");
        open("general");
        tap(activity.view("outputLanguageSelectButton"));
        SettingsSheet sheet = awaitSheet();
        EditText search = (EditText) find(panel(sheet), view -> "sheet.search".equals(view.getTag()));
        assertNotNull(search);
        int all = ((ListView) read(sheet, "content")).getAdapter().getCount();
        tap(search);
        await("the keyboard belongs to the search", search::hasFocus);
        instrumentation.sendStringSync("japan");
        await("only the language that was looked for is left", () -> choices(sheet).size() == 1 && label(choices(sheet).get(0)).contains("Japanese"));
        for (int letter = 0; letter < 5; letter++) key(KeyEvent.KEYCODE_DEL);
        await("everything is back", () -> ((ListView) read(sheet, "content")).getAdapter().getCount() == all);
        instrumentation.sendStringSync("japan");
        await("once more", () -> choices(sheet).size() == 1);
        tap(choices(sheet).get(0));
        awaitNoSheet();
        onMain(() -> {
            assertEquals("ja", settings().snapshot().outputLang);
            assertEquals("日本語", ((SettingsKit.ValueRow) activity.view("outputLanguageSelectButton")).value().toString());
        });
        // Nothing found is said, and the field does not move away from the finger.
        tap(activity.view("outputLanguageSelectButton"));
        SettingsSheet empty = awaitSheet();
        EditText field = (EditText) find(panel(empty), view -> "sheet.search".equals(view.getTag()));
        tap(field);
        await("the keyboard is open", () -> keyboard(field) > dp(120) && still(panel(empty)));
        int place = onScreen(field).top;
        instrumentation.sendStringSync("qqq");
        await("nothing found", () -> choices(empty).isEmpty()
                && find(panel(empty), view -> text("settings.no_results").equals(label(view))) != null);
        assertEquals("the field stays where it is", place, onScreen(field).top);
        back(empty);
        awaitNoSheet();
        // The list starts at the current choice and says so.
        tap(activity.view("outputLanguageSelectButton"));
        SettingsSheet again = awaitSheet();
        onMain(() -> {
            View current = null;
            for (View row : choices(again)) if ("ja".equals(row.getTag())) current = row;
            assertNotNull("the current choice is in view", current);
            assertTrue(current.createAccessibilityNodeInfo().isChecked());
        });
    }

    @Test public void aLanguageCountsOnlyForTheSongItWasChosenFor() {
        launch("en");
        onMain(() -> activity.call("switchLyricsPopupTab", new Class<?>[]{String.class}, "language"));
        open("current_track");
        for (boolean nextSong : new boolean[]{true, false}) {
            tap(activity.view("sourceLanguageSelectButton"));
            SettingsSheet sheet = awaitSheet();
            int requests = activity.supplementActions;
            if (nextSong) {
                onMain(() -> activity.put("currentTrack", new TrackSnapshot("Next song", "Eve", "UI fixture", "fixture.offline", "fixture:next", "",
                        120000L, 0L, SystemClock.elapsedRealtime(), 1f, false, null, "")));
            }
            View korean = find(panel(sheet), view -> "ko".equals(view.getTag()));
            assertNotNull("Korean is among the first choices", korean);
            tap(korean);
            awaitNoSheet();
            assertEquals(nextSong ? "the next song keeps its own" : "the song has it", nextSong ? "auto" : "ko", activity.value("selectedRuleSourceLang"));
            assertEquals("lyrics asked for again", nextSong ? requests : requests + 1, activity.supplementActions);
        }
    }

    @Test public void aScreenReaderKnowsWhatASheetHolds() {
        launch("en");
        SettingsSheet sheet = show("choices");
        ListView list = (ListView) read(sheet, "content");
        for (int pass = 0; pass < 3; pass++) {
            onMain(() -> {
                int checked = 0;
                for (View row : choices(sheet)) {
                    AccessibilityNodeInfo node = row.createAccessibilityNodeInfo();
                    assertEquals(label(row), RadioButton.class.getName(), String.valueOf(node.getClassName()));
                    assertTrue(node.isCheckable());
                    assertFalse(label(row).isEmpty());
                    boolean current = AiLyricsSettings.OUTPUT_LANG_SAME_UI.equalsIgnoreCase(String.valueOf(row.getTag()));
                    assertEquals("the current choice: " + label(row), current, node.isChecked());
                    if (node.isChecked()) checked++;
                }
                assertTrue(checked <= 1);
            });
            // Rows that are used again must not lose what they are.
            int target = pass == 0 ? list.getCount() - 1 : 0;
            onMain(() -> list.setSelection(target));
        }
        onMain(() -> {
            assertEquals("its title is announced", text("setting.pronunciation_language"), String.valueOf(panel(sheet).getAccessibilityPaneTitle()));
            assertFalse("the sheet itself is not a control", panel(sheet).createAccessibilityNodeInfo().isClickable());
            View search = find(panel(sheet), view -> "sheet.search".equals(view.getTag()));
            assertEquals("Search", label(search));
            View title = find(panel(sheet), view -> view.isAccessibilityHeading());
            assertEquals(text("setting.pronunciation_language"), label(title));
        });
    }

    @Test public void theKeyboardLeavesTheFieldAndTheActionsInView() {
        launch("en");
        SettingsSheet sheet = show("connection");
        List<View> fields = new ArrayList<>();
        onMain(() -> { for (View view : shown((View) read(sheet, "body"))) if (view instanceof EditText) fields.add(view); });
        assertEquals("name, address, key and model", 4, fields.size());
        for (View field : fields) {
            tap(field);
            await("the keyboard is open", () -> field.hasFocus() && keyboard(field) > dp(120));
            await("the field stays above the keyboard", () -> {
                Rect visible = new Rect();
                Rect place = onScreen(field);
                int bottom = onScreen(field.getRootView()).bottom - keyboard(field);
                return field.getLocalVisibleRect(visible) && visible.height() >= Math.min(field.getHeight(), dp(48)) && place.top < bottom;
            });
            onMain(() -> {
                int bottom = onScreen(field.getRootView()).bottom - keyboard(field);
                for (View view : shown((View) read(sheet, "footer"))) {
                    if (view instanceof Button) assertTrue(label(view) + " above the keyboard", onScreen(view).bottom <= bottom);
                }
            });
        }
        screenshot("sheet-connection-keyboard");
        key(KeyEvent.KEYCODE_BACK);
        await("Back closes the keyboard first", () -> keyboard(fields.get(0)) == 0 && sheets().size() == 1);
        key(KeyEvent.KEYCODE_BACK);
        awaitNoSheet();
    }

    @Test public void aShortWindowKeepsEveryActionInReach() { shortWindow(); }

    /** A small phone on its side, with the largest text. */
    @Test public void theShortestWindowKeepsEveryActionInReach() {
        display(320, 640);
        shortWindow();
    }

    private void shortWindow() {
        launch("de", "de", 2f, false, true);
        for (String name : new String[]{"consent", "update", "confirm", "language", "connection", "color", "guide", "search"}) {
            SettingsSheet sheet = show(name);
            assertInside(name, sheet);
            View content = (View) read(sheet, "content");
            int room = activity.getWindow().getDecorView().getHeight() < dp(360) ? 48 : 80;
            onMain(() -> assertTrue(name + " leaves room to read: " + content.getHeight(), content.getHeight() >= dp(room)
                    || !content.canScrollVertically(1)));
            for (View view : shown((View) read(sheet, "footer"))) if (view.isClickable() && view.isEnabled()) target(view);
            screenshot("sheet-" + name + "-short");
            onMain(sheet::dismiss);
            awaitNoSheet();
        }
        SettingsSheet choices = show("few");
        ListView list = (ListView) read(choices, "content");
        onMain(() -> list.setSelection(list.getCount() - 1));
        await("the last choice can be reached", () -> {
            List<View> rows = choices(choices);
            return !rows.isEmpty() && "ipa".equals(rows.get(rows.size() - 1).getTag())
                    && onScreen(rows.get(rows.size() - 1)).bottom <= onScreen(panel(choices)).bottom;
        });
    }

    @Test public void aSheetStaysThroughRotationAndTheBackground() {
        animations(true);
        launch("en");
        SettingsSheet sheet = show("choices");
        rotate(true);
        await("it turned with the window", () -> isLandscape() && panel(sheet).isLaidOut() && onScreen(panel(sheet)).width() <= dp(560) + 1);
        assertInside("choices", sheet);
        rotate(false);
        await("and back", () -> !isLandscape() && panel(sheet).isLaidOut());
        assertInside("choices", sheet);
        assertEquals(1, sheets().size());
        back(sheet);
        awaitNoSheet();
    }

    @Test public void aSheetGoesWithItsActivity() {
        animations(true);
        launch("en");
        for (boolean leaving : new boolean[]{false, true}) {
            SettingsSheet sheet = show("choices");
            View panel = panel(sheet);
            SettingsUiHarnessActivity old = activity;
            if (leaving) onMain(sheet::dismiss);
            recreate();
            await("nothing of the old sheet is left", () -> old.isDestroyed() && sheets().isEmpty() && !panel.isAttachedToWindow());
            onMain(() -> { for (View window : WindowInspector.getGlobalWindowViews()) assertNotSame(panel.getRootView(), window); });
            awaitFocus(activity.getWindow().getDecorView());
        }
    }

    @Test public void aConfirmationRunsOnceAndSpeaksTheAppsLanguage() {
        animations(true);
        launch("en", "ko", 1f, false, false);
        SettingsSheet sheet = show("confirm");
        List<String> actions = new ArrayList<>();
        onMain(() -> { for (View view : shown((View) read(sheet, "footer"))) if (view instanceof Button) actions.add(label(view)); });
        assertEquals("the phone is in English, the app is not", java.util.Arrays.asList("취소", text("button.clear_all")), actions);
        assertEquals("the texts of the phone stay as they are", "Cancel", activity.getString(android.R.string.cancel));
        float[] confirm = target(find(panel(sheet), view -> "sheet.confirm".equals(view.getTag())));
        doubleTap(confirm, 0);
        awaitNoSheet();
        assertEquals("a double tap confirms once", 1, activity.confirmedActions);
        useKeys();
        View confirmed = find(panel(show("confirm")), view -> "sheet.confirm".equals(view.getTag()));
        onMain(() -> assertTrue(confirmed.requestFocus()));
        doublePress(KeyEvent.KEYCODE_ENTER);
        awaitNoSheet();
        assertEquals("and so does a double press of a key", 2, activity.confirmedActions);
        View busy = find(panel(show("confirm")), view -> "sheet.confirm".equals(view.getTag()));
        onMain(() -> {
            // The app gets to both taps at once, before the first one has counted.
            long now = SystemClock.uptimeMillis();
            for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                MotionEvent event = MotionEvent.obtain(now, now, action, busy.getWidth() / 2f, busy.getHeight() / 2f, 0);
                busy.dispatchTouchEvent(event);
                event.recycle();
            }
        });
        awaitNoSheet();
        assertEquals("also when both taps were waiting", 3, activity.confirmedActions);
        SettingsSheet choices = show("choices");
        assertEquals("검색", label(find(panel(choices), view -> "sheet.search".equals(view.getTag()))));
    }
}
