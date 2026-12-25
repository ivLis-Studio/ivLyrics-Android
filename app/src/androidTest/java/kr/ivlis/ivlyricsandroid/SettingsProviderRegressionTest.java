package kr.ivlis.ivlyricsandroid;

import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

/** The lists of providers and the page behind each of them. */
@android.annotation.TargetApi(30)
public final class SettingsProviderRegressionTest extends UiDriver {
    /** The list with four providers in use and one that is off. */
    private void openLyricsProviders() {
        onMain(() -> {
            for (int index = 0; index < LyricsProviderSettings.PROVIDERS.size(); index++) {
                providers().setProviderEnabled(LyricsProviderSettings.PROVIDERS.get(index).id, index < 4);
            }
        });
        open("providers");
        assertEquals(4, lyricsProviders().used().getChildCount());
    }

    private SettingsProviderList lyricsProviders() { return (SettingsProviderList) activity.value("lyricsProviderList"); }

    private List<String> order(ViewGroup group) {
        List<String> ids = new ArrayList<>();
        for (int index = 0; index < group.getChildCount(); index++) ids.add((String) group.getChildAt(index).getTag());
        return ids;
    }

    private List<String> savedOrder() {
        List<String> ids = new ArrayList<>();
        LyricsProviderSettings.Snapshot saved = new LyricsProviderSettings(activity).snapshot();
        for (String id : saved.order) if (saved.config(id).enabled) ids.add(id);
        return ids;
    }

    @Test public void aFingerMovesAProviderAndTheOrderIsSaved() { dragProviders(true); }
    @Test public void aFingerMovesAProviderWithoutAnimations() { dragProviders(false); }

    private void dragProviders(boolean animated) {
        animations(animated);
        launch("en");
        openLyricsProviders();
        ViewGroup used = lyricsProviders().used();
        List<String> order = order(used);
        assertEquals(order, savedOrder());
        int last = order.size() - 1;
        for (int[] way : new int[][]{{0, last}, {last, 0}, {1, 2}}) {
            ViewGroup row = (ViewGroup) used.getChildAt(way[0]);
            float distance = used.getChildAt(way[1]).getTop() - row.getTop();
            // At the ends of the list the finger goes on, but the row does not.
            float reach = distance + dp(way[1] == 0 ? -40 : way[1] == last ? 40 : 0);
            float[] grip = target(row.getChildAt(0));
            touch(MotionEvent.ACTION_DOWN, grip[0], grip[1]);
            slide(grip[0], grip[1], grip[0], grip[1] + reach, 14);
            await("the others make room", () -> used.getChildAt(way[1]).getTranslationY() != 0f && Math.abs(row.getTranslationY() - distance) < dp(3));
            assertEquals("nothing is saved while the finger is down", order, savedOrder());
            touch(MotionEvent.ACTION_UP, grip[0], grip[1] + reach);
            order.add(way[1], order.remove(way[0]));
            await("the row stays where it was let go", () -> order(used).equals(order) && atRest(used));
            assertEquals(order, savedOrder());
        }
        // A drag the system takes over puts everything back.
        float[] again = target(((ViewGroup) used.getChildAt(0)).getChildAt(0));
        touch(MotionEvent.ACTION_DOWN, again[0], again[1]);
        slide(again[0], again[1], again[0], again[1] + dp(150), 8);
        touch(MotionEvent.ACTION_CANCEL, again[0], again[1] + dp(150));
        await("a cancelled drag goes back", () -> atRest(used));
        assertEquals(order, order(used));
        assertEquals(order, savedOrder());
        assertEquals("the handle opened nothing", "providers", route());
    }

    private static boolean atRest(ViewGroup group) {
        for (int index = 0; index < group.getChildCount(); index++) {
            View row = group.getChildAt(index);
            if (row.getTranslationY() != 0f || row.getTranslationZ() != 0f || row.getBackground() != null || row.isLayoutRequested()) return false;
            // Rows that change places overlap on their way.
            int gap = index == 0 ? 0 : row.getTop() - group.getChildAt(index - 1).getBottom();
            if (gap < 0 || gap > row.getHeight() / 4) return false;
        }
        return true;
    }

    @Test public void aScreenReaderMovesAProvider() {
        launch("en");
        openLyricsProviders();
        ViewGroup used = lyricsProviders().used();
        List<String> before = order(used);
        int last = before.size() - 1;
        onMain(() -> {
            assertEquals(Collections.singletonList("Move down"), moves(used.getChildAt(0)));
            assertEquals(Arrays.asList("Move up", "Move down"), moves(used.getChildAt(1)));
            assertEquals(Collections.singletonList("Move up"), moves(used.getChildAt(last)));
            ViewGroup unused = (ViewGroup) lyricsProviders().view.getChildAt(2);
            assertEquals("a provider that is off has no place", Collections.emptyList(), moves(unused.getChildAt(0)));
            View opener = ((ViewGroup) used.getChildAt(0)).getChildAt(1);
            assertTrue(opener.performAccessibilityAction(moveAction(opener, "Move down"), null));
        });
        List<String> moved = new ArrayList<>(before);
        moved.add(1, moved.remove(0));
        await("the row has moved", () -> order(used).equals(moved));
        assertEquals(moved, savedOrder());
    }

    private List<String> moves(View row) {
        List<String> names = new ArrayList<>();
        for (AccessibilityNodeInfo.AccessibilityAction action : ((ViewGroup) row).getChildAt(1).createAccessibilityNodeInfo().getActionList()) {
            if (action.getLabel() != null && action.getLabel().toString().startsWith("Move")) names.add(action.getLabel().toString());
        }
        return names;
    }

    private static int moveAction(View opener, String label) {
        for (AccessibilityNodeInfo.AccessibilityAction action : opener.createAccessibilityNodeInfo().getActionList()) {
            if (label.contentEquals(String.valueOf(action.getLabel()))) return action.getId();
        }
        throw new AssertionError(label);
    }

    @Test public void aProviderChangesWhileItsPageIsOpen() {
        animations(true);
        launch("en");
        openLyricsProviders();
        List<String> before = order(lyricsProviders().used());
        String id = before.get(1);
        useKeys();
        onMain(() -> assertTrue(lyricsProviders().opener(id).requestFocus()));
        key(KeyEvent.KEYCODE_DPAD_CENTER);
        await("its page is open", () -> "providers.item".equals(route()) && page().isShown() && page().isLaidOut());
        assertEquals("2 / " + before.size(), place());
        Switch use = (Switch) find(page(), view -> view instanceof Switch);
        tap(use);
        await("it is off", () -> !savedOrder().contains(id) && place() == null);
        onMain(() -> {
            for (View view : shown(page())) {
                if (view instanceof Switch && view != find(page(), each -> each instanceof Switch)) assertFalse("nothing to allow while it is off", view.isEnabled());
            }
        });
        tap(find(page(), view -> view instanceof Switch));
        await("it is on again", () -> savedOrder().contains(id) && place() != null);
        tap(find(page(), View.class, new LyricsProviderSettings(activity).snapshot().config(id).provider.label + ", " + text("lyrics_provider.move_down")));
        await("it moved down", () -> ("3 / " + before.size()).equals(place()));
        useKeys();
        key(KeyEvent.KEYCODE_BACK);
        await("Back returns to its row", () -> "providers".equals(route()) && lyricsProviders().opener(id).isFocused());
        await("the list shows the new place", () -> order(lyricsProviders().used()).indexOf(id) == 2);
        assertEquals(order(lyricsProviders().used()), savedOrder());
        key(KeyEvent.KEYCODE_BACK);
        await("Back returns to the menu", () -> "home".equals(route())
                && activity.view("settingsHomeMenus").findViewWithTag("menu:providers").isFocused());
    }

    /** The place of the open provider in its list, such as 2 / 4, or null while it is off. */
    private String place() {
        String name = text("section.provider") + " ";
        View found = find(page(), view -> label(view).matches(java.util.regex.Pattern.quote(name) + "\\d+ / \\d+"));
        return found == null ? null : label(found).substring(name.length());
    }

    // ------------------------------------------------------------------ more than one thing at a time

    /** A row and where a finger holds its handle. The events reach the handle in one go, so no animation ends in between. */
    private final class Grip {
        final ViewGroup row;
        final View handle;
        final float y;
        private final long start = SystemClock.uptimeMillis();

        Grip(String id) {
            row = lyricsProviders().used().findViewWithTag(id);
            handle = row.getChildAt(0);
            y = onScreen(handle).exactCenterY();
        }

        boolean send(int action, float distance) {
            MotionEvent event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, onScreen(handle).exactCenterX(), y + distance, 0);
            boolean taken = handle.dispatchTouchEvent(event);
            event.recycle();
            return taken;
        }
    }

    private List<String> openList() {
        animations(true);
        launch("en");
        openLyricsProviders();
        return order(lyricsProviders().used());
    }

    @Test public void aSecondRowCannotBeDraggedWhileOneIsOnItsWay() {
        List<String> ids = openList();
        float step = lyricsProviders().used().getChildAt(1).getTop() - lyricsProviders().used().getChildAt(0).getTop();
        onMain(() -> {
            Grip first = new Grip(ids.get(0)), last = new Grip(ids.get(2));
            assertTrue(first.send(MotionEvent.ACTION_DOWN, 0f));
            first.send(MotionEvent.ACTION_MOVE, step);
            assertFalse("another finger on the next handle", last.send(MotionEvent.ACTION_DOWN, 0f));
            first.send(MotionEvent.ACTION_UP, step);
            assertFalse("the first row is still coming to rest", last.send(MotionEvent.ACTION_DOWN, 0f));
        });
        List<String> moved = Arrays.asList(ids.get(1), ids.get(0), ids.get(2), ids.get(3));
        await("only the first row has moved", () -> order(lyricsProviders().used()).equals(moved) && atRest(lyricsProviders().used()));
        assertEquals(order(lyricsProviders().used()), savedOrder());
        onMain(() -> {
            Grip next = new Grip(ids.get(2));
            assertTrue("and now the other one can", next.send(MotionEvent.ACTION_DOWN, 0f));
            next.send(MotionEvent.ACTION_CANCEL, 0f);
        });
        await("it goes back", () -> atRest(lyricsProviders().used()));
        assertEquals(order(lyricsProviders().used()), savedOrder());
    }

    @Test public void aProviderSwitchedOffDuringADragLeavesAfterTheDrop() {
        List<String> ids = openList();
        ViewGroup used = lyricsProviders().used();
        float step = used.getChildAt(1).getTop() - used.getChildAt(0).getTop();
        Grip[] grip = {null};
        onMain(() -> {
            ((Switch) ((ViewGroup) used.getChildAt(1)).getChildAt(2)).performClick();
            // Its row would leave 180ms later.
            grip[0] = new Grip(ids.get(0));
            assertTrue(grip[0].send(MotionEvent.ACTION_DOWN, 0f));
            grip[0].send(MotionEvent.ACTION_MOVE, step);
        });
        SystemClock.sleep(500);
        onMain(() -> {
            assertEquals("the list waits for the finger", ids, order(used));
            assertEquals(ids, savedOrder());
            assertEquals("the row is still under it", step, grip[0].row.getTranslationY(), dp(2));
            grip[0].send(MotionEvent.ACTION_UP, step);
        });
        List<String> left = new ArrayList<>(ids);
        left.remove(1);
        await("then the provider is off", () -> order(used).equals(left) && savedOrder().equals(left));
        assertEquals(View.VISIBLE, lyricsProviders().view.getChildAt(2).getVisibility());
        onMain(() -> ((Switch) ((ViewGroup) lyricsProviders().view.getChildAt(2).findViewWithTag(ids.get(1))).getChildAt(2)).performClick());
        await("and on again", () -> savedOrder().contains(ids.get(1)));
    }

    @Test public void aListThatChangesPutsTheDraggedRowBack() {
        List<String> ids = openList();
        ViewGroup used = lyricsProviders().used();
        float step = used.getChildAt(1).getTop() - used.getChildAt(0).getTop();
        List<String> changed = Arrays.asList(ids.get(0), ids.get(2), ids.get(1), ids.get(3));
        onMain(() -> {
            Grip grip = new Grip(ids.get(0));
            assertTrue(grip.send(MotionEvent.ACTION_DOWN, 0f));
            grip.send(MotionEvent.ACTION_MOVE, step);
            assertEquals(step, grip.row.getTranslationY(), dp(2));
            View other = lyricsProviders().opener(ids.get(2));
            assertTrue(other.performAccessibilityAction(moveAction(other, "Move up"), null));
            assertEquals("back in its place", 0f, grip.row.getTranslationY(), 0f);
            assertNull(grip.row.getBackground());
            grip.send(MotionEvent.ACTION_MOVE, step * 2);
            grip.send(MotionEvent.ACTION_UP, step * 2);
            assertEquals("the finger holds nothing any more", 0f, grip.row.getTranslationY(), 0f);
        });
        await("only the other change counts", () -> order(used).equals(changed) && atRest(used));
        assertEquals(order(used), savedOrder());
        onMain(() -> {
            Grip grip = new Grip(ids.get(0));
            assertTrue("rows can still be dragged", grip.send(MotionEvent.ACTION_DOWN, 0f));
            grip.send(MotionEvent.ACTION_MOVE, step);
            grip.send(MotionEvent.ACTION_UP, step);
        });
        await("it moves", () -> order(used).indexOf(ids.get(0)) == 1 && atRest(used));
    }

    // ------------------------------------------------------------------ the page of a provider that writes texts

    private void openAiProvider(String id) {
        onMain(() -> activity.call("openAiProviderPage", new Class<?>[]{AiLyricsSettings.Provider.class}, AiLyricsSettings.aiProviderById(id)));
        await(id + " is open", () -> "ai.item".equals(route()) && still(page()) && page().isShown());
    }

    private void ready(String id) {
        onMain(() -> {
            settings().setProviderProfile(id, "key-of-" + id, "", "model-of-" + id, 1024, 0.2f);
            settings().setAiProviderEnabled(id, true);
        });
    }

    private String researcher() { return settings().snapshot().forResearch().provider.id; }

    @Test public void openingAProviderDoesNotMakeItWriteTheResearch() {
        launch("en");
        ready("gemini");
        ready("claude");
        onMain(() -> settings().setProvider("gemini"));
        openAiProvider("claude");
        assertEquals("gemini", researcher());
        EditText key = (EditText) activity.view("apiKeysInput");
        assertEquals("the page shows its own provider", "key-of-claude", key.getText().toString());
        tap(key);
        instrumentation.sendStringSync("9");
        await("typing belongs to the open provider", () -> settings().snapshot().forProvider("claude").apiKeys.contains("9"));
        onMain(() -> {
            assertEquals("key-of-gemini", settings().snapshot().forProvider("gemini").apiKeys);
            assertEquals("gemini", researcher());
        });
        backFromKeyboard(key);
        await("back on the list", () -> "ai".equals(route()) && still(page()));
        SettingsKit.ValueRow row = (SettingsKit.ValueRow) activity.view("aiResearchRow");
        assertEquals(AiLyricsSettings.aiProviderById("gemini").label, row.value().toString());
        tap(row);
        SettingsSheet sheet = awaitSheet();
        List<View> choices = choices(sheet);
        assertEquals("the two that are ready", 2, choices.size());
        for (View choice : choices) assertEquals("gemini".equals(choice.getTag()), choice.createAccessibilityNodeInfo().isChecked());
        for (View choice : choices) if ("claude".equals(choice.getTag())) tap(choice);
        awaitNoSheet();
        await("the other one writes now", () -> "claude".equals(researcher())
                && AiLyricsSettings.aiProviderById("claude").label.contentEquals(row.value()));
    }

    /** While no language has translation or pronunciation on, providers alone do nothing. */
    @Test public void theAiPageLeadsToTheLanguagesOfTheSong() {
        launch("en");
        // Another tab of the song was used last.
        onMain(() -> activity.call("switchLyricsPopupTab", new Class<?>[]{String.class}, "video"));
        open("ai");
        assertFalse("nothing is on by default", settings().snapshot().enabled());
        View link = activity.view("aiLanguageLink");
        assertEquals(text("tab.current_track") + " · " + text("lyrics.tab.language"), label(link));
        onMain(() -> assertTrue("it stands under the status line", link.isShown()
                && onScreen(link).top >= onScreen(activity.view("aiSettingsStatusView")).bottom));
        tap(link);
        await("the languages of the song are open", () -> "current_track".equals(route()) && still(page())
                && activity.view("lyricsLanguageSettingsContent").isShown() && !activity.view("videoSyncSettingsContent").isShown());
        key(KeyEvent.KEYCODE_BACK);
        await("Back returns to where the row was", () -> "ai".equals(route()) && still(page()));
        tap(link);
        await("the song's page again", () -> "current_track".equals(route()) && still(page()));
        tap(activity.view("languageTranslationSwitch"));
        await("one language is translated", () -> settings().snapshot().enabled());
        key(KeyEvent.KEYCODE_BACK);
        await("the AI page again", () -> "ai".equals(route()) && still(page()));
        assertFalse("the way there is not needed any more", activity.view("aiLanguageLink").isShown());
        open("home");
        open("current_track");
        key(KeyEvent.KEYCODE_BACK);
        await("from the menus it goes back to them", () -> "home".equals(route()));
        onMain(() -> activity.put("currentTrack", null));
        onMain(() -> settings().setLanguageRule("ja", false, false, ""));
        open("home");
        open("ai");
        assertFalse("no song, no page to lead to", activity.view("aiLanguageLink").isShown());
    }

    @Test public void theResearchRowOffersAChoiceOnlyWhenThereIsOne() {
        launch("en");
        // Keys outlast the fixture's other settings.
        onMain(() -> { for (AiLyricsSettings.Provider provider : AiLyricsSettings.PROVIDERS) settings().setProviderProfile(provider.id, "", "", "", 1024, 0.2f); });
        open("ai");
        SettingsKit.ValueRow row = (SettingsKit.ValueRow) activity.view("aiResearchRow");
        assertEquals(text("settings.owner_none"), row.value().toString());
        assertFalse("nothing is ready", row.isEnabled());
        openAiProvider("claude");
        onMain(() -> {
            ((EditText) activity.view("apiKeysInput")).setText("key");
            ((EditText) activity.view("modelInput")).setText("model");
            Switch use = (Switch) find(page(), view -> view instanceof Switch);
            if (!use.isChecked()) use.performClick();
        });
        key(KeyEvent.KEYCODE_BACK);
        await("back on the list", () -> "ai".equals(route()) && still(page()));
        SettingsKit.ValueRow now = (SettingsKit.ValueRow) activity.view("aiResearchRow");
        await("the only one that is ready", () -> AiLyricsSettings.aiProviderById("claude").label.contentEquals(now.value()));
        assertFalse("still nothing to choose", now.isEnabled());
        assertEquals("the first ready one is asked", "claude", researcher());
    }

    // ------------------------------------------------------------------ pages that are built ahead

    private void buildEveryPage() {
        onMain(() -> activity.put("settingsTouchedAtMs", 0L));
        onMain(() -> activity.call("prebuildNextSettingsPage"));
        // Every keyboard or finger puts it off; the page with the open field stays where it is.
        await("the other pages are built", () -> {
            Map<?, ?> pages = (Map<?, ?>) activity.value("settingsMenuPages");
            return pages.keySet().containsAll(Arrays.asList("general", "providers", "ai", "appearance", "lyrics", "player", "vinyl", "system"));
        });
    }

    @Test public void whatIsTypedStaysWhileOtherPagesAreBuilt() {
        launch("en");
        open("system");
        EditText id = (EditText) activity.view("spotifyClientIdInput");
        tap(id);
        instrumentation.sendStringSync("half a client");
        buildEveryPage();
        onMain(() -> {
            assertSame("the page was not built again", id, activity.view("spotifyClientIdInput"));
            assertEquals("half a client", id.getText().toString());
            assertTrue("the cursor is still there", id.hasFocus());
        });
    }

    @Test public void aRunningRequestForModelsGoesOnWhileOtherPagesAreBuilt() throws Exception {
        // It takes the connection and never answers, so the request is still running at the end.
        try (ServerSocket silent = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            launch("en");
            onMain(() -> {
                settings().setProviderProfile("chatgpt", "key", "https://127.0.0.1:" + silent.getLocalPort() + "/v1", "", 1024, 0.2f);
                settings().setAiProviderEnabled("chatgpt", true);
            });
            openAiProvider("chatgpt");
            Button choose = (Button) activity.view("aiModelPickerButton");
            tap(choose);
            Object request = activity.value("aiModelRequestId");
            assertEquals(text("status.model_loading"), choose.getText().toString());
            buildEveryPage();
            onMain(() -> {
                assertEquals("the answer would still be used", request, activity.value("aiModelRequestId"));
                assertSame(choose, activity.view("aiModelPickerButton"));
                assertEquals(text("status.model_loading"), choose.getText().toString());
                assertEquals("key", ((EditText) activity.view("apiKeysInput")).getText().toString());
            });
        }
    }
}
