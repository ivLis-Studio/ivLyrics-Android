package kr.ivlis.ivlyricsandroid;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.animation.ValueAnimator;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.junit.Rule;
import org.junit.rules.TestWatcher;
import org.junit.runner.Description;
import static org.junit.Assert.*;

/**
 * What the tests of the settings screens and sheets share: the offline fixture, real touches on views that
 * are ready for them, and waiting for a state instead of a time.
 */
@android.annotation.TargetApi(30)
abstract class UiDriver {
    private static final long PATIENCE_MS = 15000;
    final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    SettingsUiHarnessActivity activity;
    private String animatorScale;
    private boolean resized;

    @Rule public final TestWatcher evidence = new TestWatcher() {
        @Override protected void failed(Throwable error, Description test) {
            try { screenshot("failure-" + test.getMethodName()); }
            catch (Throwable capture) { error.addSuppressed(capture); }
        }
        @Override protected void finished(Description test) { finish(); }
    };

    private void finish() {
        try {
            if (touching) touch(MotionEvent.ACTION_CANCEL, 0f, 0f);
            if (activity != null) {
                onMain(() -> { activity.dismissPopup(); activity.finish(); });
                await("the fixture is gone", activity::isDestroyed);
            }
        } finally {
            activity = null;
            if (animatorScale != null) animations(animatorScale);
            animatorScale = null;
            if (resized) {
                shell("wm size reset");
                shell("wm density reset");
            }
            resized = false;
            instrumentation.setInTouchMode(true);
            instrumentation.getUiAutomation().setRotation(android.app.UiAutomation.ROTATION_UNFREEZE);
        }
    }

    // ------------------------------------------------------------------ fixture

    void launch(String language) { launch(language, language, 1f, false, false); }

    /** @param system the language of the phone, which the app may not share */
    void launch(String system, String language, float fontScale, boolean embedded, boolean landscape) {
        launch(system, language, fontScale, embedded, landscape, new Bundle());
    }

    /** @param extras what else the fixture opens, see SettingsUiHarnessActivity */
    void launch(String system, String language, float fontScale, boolean embedded, boolean landscape, Bundle extras) {
        rotate(landscape);
        animatorScale(instrumentation);
        SettingsUiHarnessActivity.prepareConfiguration(system, fontScale);
        activity = (SettingsUiHarnessActivity) instrumentation.startActivitySync(
                new Intent(instrumentation.getTargetContext(), SettingsUiHarnessActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("uiLanguage", language)
                        .putExtra("fontScale", fontScale).putExtra("uiEmbedded", embedded).putExtras(extras));
        // Once more: a page of the test before may still hold the old orientation.
        rotate(landscape);
        await("orientation", () -> isLandscape() == landscape);
        awaitFocus(activity.getWindow().getDecorView());
        // Animators learn the setting with the first window of the process.
        await("animators follow the system", () -> ValueAnimator.areAnimatorsEnabled() == systemAnimates());
    }

    /** The system replaces the Activity, as after a change of the font size or the theme of the phone. */
    void recreate() {
        SettingsUiHarnessActivity old = activity;
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(SettingsUiHarnessActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(old::recreate);
        activity = (SettingsUiHarnessActivity) instrumentation.waitForMonitorWithTimeout(monitor, PATIENCE_MS);
        instrumentation.removeMonitor(monitor);
        assertNotNull("the system recreated the app", activity);
        assertNotSame(old, activity);
        await("the old instance is gone", old::isDestroyed);
        awaitFocus(activity.getWindow().getDecorView());
    }

    /** A display of this size for the rest of the test; two pixels per dp keep it quick to draw. */
    void display(int widthDp, int heightDp) {
        resized = true;
        shell("wm size " + widthDp * 2 + "x" + heightDp * 2);
        shell("wm density 320");
    }

    void rotate(boolean landscape) {
        assertTrue(instrumentation.getUiAutomation().setRotation(landscape ? Surface.ROTATION_90 : Surface.ROTATION_0));
        instrumentation.waitForIdleSync();
    }

    boolean isLandscape() {
        Rect window = activity.getWindowManager().getCurrentWindowMetrics().getBounds();
        return window.width() > window.height()
                && activity.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    /** The system's animation setting. The emulator of the workflow has it off; what moves needs it on. */
    void animations(boolean on) { animations(on ? "1" : "0"); }

    private void animations(String scale) {
        if (animatorScale == null) animatorScale = animatorScale(instrumentation);
        shell("settings put global animator_duration_scale " + scale);
        boolean on = Float.parseFloat(scale) > 0f;
        await("animations " + on, () -> systemAnimates() == on && (activity == null || ValueAnimator.areAnimatorsEnabled() == on));
    }

    /**
     * The system's animation setting. Where it was never set, or has been deleted, the system goes on with the last
     * value it knows while everybody else reads the default, so this writes the default down.
     */
    static String animatorScale(Instrumentation instrumentation) {
        String scale = shell(instrumentation, "settings get global animator_duration_scale").trim();
        if (!"null".equals(scale)) return scale;
        shell(instrumentation, "settings put global animator_duration_scale 1");
        return "1";
    }

    private boolean systemAnimates() {
        return Settings.Global.getFloat(instrumentation.getTargetContext().getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
    }

    AiLyricsSettings settings() { return (AiLyricsSettings) activity.value("aiLyricsSettings"); }
    LyricsProviderSettings providers() { return (LyricsProviderSettings) activity.value("lyricsProviderSettings"); }
    SettingsKit kit() { return (SettingsKit) activity.value("settingsKit"); }
    String text(String key) { return AppI18n.t(settings().snapshot().uiLang, key); }
    int dp(float value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    ScrollView scroll() { return (ScrollView) activity.value("settingsScrollView"); }
    ViewGroup page() { return (ViewGroup) scroll().getChildAt(0); }
    String route() { return (String) activity.value("settingsRoute"); }

    /** Opens a settings page as the fixture does and waits until it stands still. */
    void open(String route) {
        onMain(() -> activity.settings(route));
        await(route + " is open", () -> route.equals(route()) && still(page()) && settled());
    }

    /** Shortly after a page has opened a touch can only scroll it. */
    private boolean settled() { return SystemClock.uptimeMillis() >= (Long) activity.value("settingsPageSettledAt"); }

    static Object read(Object owner, String name) {
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(owner);
            } catch (NoSuchFieldException next) {
                continue;
            } catch (IllegalAccessException error) { throw new AssertionError(name, error); }
        }
        throw new AssertionError(name);
    }

    // ------------------------------------------------------------------ sheets

    @SuppressWarnings("unchecked") List<SettingsSheet> sheets() {
        try {
            Field open = SettingsSheet.class.getDeclaredField("OPEN");
            open.setAccessible(true);
            return new ArrayList<>((List<SettingsSheet>) open.get(null));
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    SettingsSheet sheet() {
        List<SettingsSheet> open = sheets();
        assertFalse("a sheet is open", open.isEmpty());
        return open.get(open.size() - 1);
    }

    ViewGroup panel(SettingsSheet sheet) { return (ViewGroup) read(sheet, "panel"); }

    /** The newest sheet once it has arrived and takes touches. */
    SettingsSheet awaitSheet() {
        await("a sheet has arrived", () -> !sheets().isEmpty() && panel(sheet()).isLaidOut()
                && panel(sheet()).getTranslationY() == 0f && panel(sheet()).hasWindowFocus()
                && SystemClock.uptimeMillis() > (Long) read(sheet(), "settledAt"));
        return sheet();
    }

    /** The choices of a sheet that are on screen; the tag of each is its value. */
    List<View> choices(SettingsSheet sheet) {
        List<View> rows = new ArrayList<>();
        onMain(() -> {
            for (View view : shown(panel(sheet))) if (view.isClickable() && view.getParent() instanceof ListView) rows.add(view);
        });
        return rows;
    }

    void awaitNoSheet() { await("no sheet is open", () -> sheets().isEmpty() && activity.hasWindowFocus()); }

    // ------------------------------------------------------------------ views

    /** Every view on screen below and including this one, in drawing order. Pages built ahead are not shown. */
    static List<View> shown(View root) {
        List<View> views = new ArrayList<>();
        if (root == null || root.getVisibility() != View.VISIBLE) return views;
        views.add(root);
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int index = 0; index < group.getChildCount(); index++) views.addAll(shown(group.getChildAt(index)));
        }
        return views;
    }

    static View find(View root, Predicate<View> wanted) {
        for (View view : shown(root)) if (wanted.test(view)) return view;
        return null;
    }

    static <T extends View> T find(View root, Class<T> type, String label) {
        View view = find(root, each -> type.isInstance(each) && label(each).startsWith(label));
        assertNotNull(type.getSimpleName() + " " + label, view);
        return type.cast(view);
    }

    static String label(View view) {
        CharSequence label = view.getContentDescription();
        if (label == null && view instanceof TextView) label = ((TextView) view).getText();
        return label == null ? "" : label.toString();
    }

    static Rect onScreen(View view) {
        int[] place = new int[2];
        view.getLocationOnScreen(place);
        return new Rect(place[0], place[1], place[0] + view.getWidth(), place[1] + view.getHeight());
    }

    static boolean still(View view) {
        for (View each = view; each != null; each = each.getParent() instanceof View ? (View) each.getParent() : null) {
            if (each.isLayoutRequested() || each.getAlpha() != 1f || each.getTranslationX() != 0f || each.getTranslationY() != 0f) return false;
        }
        return view.isLaidOut();
    }

    // ------------------------------------------------------------------ touches and keys

    /** One touch in the middle of a view, once the view is at rest and the system would deliver it there. */
    void tap(View view) { tap(view, 48); }

    /** @param minimumDp less than 48dp only for the icons of the player page, which have their own size */
    void tap(View view, int minimumDp) {
        float[] point = target(view, minimumDp);
        touch(MotionEvent.ACTION_DOWN, point[0], point[1]);
        touch(MotionEvent.ACTION_UP, point[0], point[1]);
        instrumentation.waitForIdleSync();
    }

    /** Scrolls a view on screen and returns its middle. Its whole 48dp must be there to touch. */
    float[] target(View view) { return target(view, 48); }

    float[] target(View view, int minimumDp) {
        onMain(() -> view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()), true));
        Rect[] last = {new Rect()};
        int[] calm = {0};
        float[] point = new float[2];
        String[] state = {""};
        await("a touch can reach " + label(view), () -> {
            Rect hit = new Rect();
            Rect place = onScreen(view);
            boolean ready = view.isShown() && view.isEnabled() && still(view) && settled() && view.hasWindowFocus() && view.getLocalVisibleRect(hit);
            state[0] = "place=" + place + " visible=" + hit;
            calm[0] = ready && place.equals(last[0]) ? calm[0] + 1 : 0;
            last[0] = place;
            if (calm[0] < 2) return false;
            hit.offset(-view.getScrollX(), -view.getScrollY());
            assertTrue(minimumDp + "dp to touch, " + state[0] + ": " + view,
                    hit.width() >= dp(minimumDp) - 1 && hit.height() >= dp(minimumDp) - 1);
            point[0] = place.left + hit.exactCenterX();
            point[1] = place.top + hit.exactCenterY();
            return true;
        });
        String title = ((WindowManager.LayoutParams) view.getRootView().getLayoutParams()).getTitle().toString();
        int uid = activity.getApplicationInfo().uid;
        await("the window of " + label(view) + " takes the touch", () -> NativeInputWindowState.parse(shell("dumpsys input"),
                view.getDisplay().getDisplayId()).targets(point[0], point[1], uid, title), false);
        return point;
    }

    private long downTime;
    private boolean touching;

    void touch(int action, float x, float y) { touch(action, x, y, SystemClock.uptimeMillis()); }

    private void touch(int action, float x, float y, long now) {
        if (action == MotionEvent.ACTION_DOWN) downTime = now;
        touching = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE;
        MotionEvent event = MotionEvent.obtain(downTime, now, action, x, y, 0);
        instrumentation.sendPointerSync(event);
        event.recycle();
    }

    /** Two taps this far apart. A slow emulator gets to the second one late, but it was made in time. */
    void doubleTap(float[] point, long gap) {
        long start = SystemClock.uptimeMillis();
        for (long time : new long[]{start, start + 10 + gap}) {
            until(time + 10);
            touch(MotionEvent.ACTION_DOWN, point[0], point[1], time);
            touch(MotionEvent.ACTION_UP, point[0], point[1], time + 10);
        }
    }

    /** The same with a key. */
    void doublePress(int code) {
        long start = SystemClock.uptimeMillis();
        for (long time : new long[]{start, start + 80}) {
            until(time + 10);
            instrumentation.sendKeySync(new KeyEvent(time, time, KeyEvent.ACTION_DOWN, code, 0));
            instrumentation.sendKeySync(new KeyEvent(time, time + 10, KeyEvent.ACTION_UP, code, 0));
        }
        instrumentation.waitForIdleSync();
    }

    private static void until(long time) { SystemClock.sleep(Math.max(0L, time - SystemClock.uptimeMillis())); }

    /** A finger that moves without lifting; it is still down afterwards. */
    void slide(float fromX, float fromY, float toX, float toY, int steps) {
        for (int step = 1; step <= steps; step++) {
            float share = step / (float) steps;
            touch(MotionEvent.ACTION_MOVE, fromX + (toX - fromX) * share, fromY + (toY - fromY) * share);
            SystemClock.sleep(12);
        }
    }

    void swipe(float fromX, float fromY, float toX, float toY) {
        touch(MotionEvent.ACTION_DOWN, fromX, fromY);
        slide(fromX, fromY, toX, toY, 10);
        touch(MotionEvent.ACTION_UP, toX, toY);
        instrumentation.waitForIdleSync();
    }

    /** Leaves touch mode as the first press of a key does, so that every control can take the focus. */
    void useKeys() {
        instrumentation.setInTouchMode(false);
        await("keys are in use", () -> !activity.getWindow().getDecorView().isInTouchMode());
    }

    void key(int code) {
        // The system drops a key while a window opens or turns.
        await("a window listens", () -> {
            for (View window : WindowInspector.getGlobalWindowViews()) if (window.hasWindowFocus()) return true;
            return false;
        });
        instrumentation.sendKeyDownUpSync(code);
        instrumentation.waitForIdleSync();
    }

    /** A press on a remote. Unlike the arrows of a keyboard, its arrows leave a text field. */
    void remote(int code) {
        long now = SystemClock.uptimeMillis();
        for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            instrumentation.sendKeySync(new KeyEvent(now, now, action, code, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_DPAD));
        }
        instrumentation.waitForIdleSync();
    }

    /** How far the software keyboard reaches up in this window, 0 without one. A hardware keyboard keeps it small. */
    static int keyboard(View view) {
        WindowInsets insets = view.getRootWindowInsets();
        return insets == null || !insets.isVisible(WindowInsets.Type.ime()) ? 0 : insets.getInsets(WindowInsets.Type.ime()).bottom;
    }

    /** Two Backs from a text field, the first for its keyboard. The system drops a Back while the keyboard leaves. */
    void backFromKeyboard(View field) {
        await("the keyboard is open", () -> keyboard(field) > 0);
        key(KeyEvent.KEYCODE_BACK);
        await("the keyboard has left", () -> keyboard(field) == 0);
        key(KeyEvent.KEYCODE_BACK);
    }

    void awaitFocus(View root) { await("the window has the focus", () -> root.hasWindowFocus() && root.isLaidOut()); }

    // ------------------------------------------------------------------ waiting and evidence

    void onMain(Runnable action) {
        if (Looper.getMainLooper().isCurrentThread()) {
            action.run();
            return;
        }
        AtomicReference<Throwable> failure = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try { action.run(); } catch (Throwable error) { failure.set(error); }
        });
        if (failure.get() instanceof Error) throw (Error) failure.get();
        if (failure.get() instanceof RuntimeException) throw (RuntimeException) failure.get();
        instrumentation.waitForIdleSync();
    }

    void await(String what, BooleanSupplier state) { await(what, state, true); }

    private void await(String what, BooleanSupplier state, boolean onMain) {
        long deadline = SystemClock.uptimeMillis() + PATIENCE_MS;
        boolean[] reached = {false};
        while (true) {
            acknowledgeImmersiveEducation();
            if (onMain) onMain(() -> reached[0] = state.getAsBoolean());
            else reached[0] = state.getAsBoolean();
            if (reached[0]) return;
            if (SystemClock.uptimeMillis() > deadline) throw new AssertionError("Still waiting: " + what);
            SystemClock.sleep(30);
        }
    }

    /** Android explains its immersive mode once, over the app. Only that explanation is dismissed. */
    private void acknowledgeImmersiveEducation() {
        AccessibilityServiceInfo service = instrumentation.getUiAutomation().getServiceInfo();
        if ((service.flags & AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS) == 0) {
            service.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            instrumentation.getUiAutomation().setServiceInfo(service);
        }
        for (AccessibilityWindowInfo window : instrumentation.getUiAutomation().getWindows()) {
            AccessibilityNodeInfo root = window.getType() == AccessibilityWindowInfo.TYPE_APPLICATION ? null : window.getRoot();
            if (root == null) continue;
            for (String owner : new String[]{"android", "com.android.systemui"}) {
                if (root.findAccessibilityNodeInfosByViewId(owner + ":id/immersive_cling_description").isEmpty()) continue;
                for (AccessibilityNodeInfo ok : root.findAccessibilityNodeInfosByViewId(owner + ":id/ok")) {
                    ok.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                }
            }
        }
    }

    String shell(String command) { return shell(instrumentation, command); }

    private static String shell(Instrumentation instrumentation, String command) {
        try (InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.getUiAutomation().executeShellCommand(command));
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            for (int count; (count = input.read(buffer)) != -1;) output.write(buffer, 0, count);
            return output.toString("UTF-8");
        } catch (java.io.IOException error) { throw new AssertionError(command, error); }
    }

    /** Next to the pictures of SettingsUiRegressionTest, where the workflow collects them. */
    void screenshot(String name) {
        Bitmap window = instrumentation.getUiAutomation().takeScreenshot();
        if (window == null) return;
        File directory = instrumentation.getTargetContext().getExternalFilesDir("ui-regressions");
        assertTrue(directory != null && (directory.isDirectory() || directory.mkdirs()));
        File temporary = new File(directory, name + ".png.tmp");
        try (FileOutputStream stream = new FileOutputStream(temporary)) {
            assertTrue(window.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } catch (java.io.IOException error) { throw new AssertionError(name, error); }
        assertTrue(temporary.renameTo(new File(directory, name + ".png")));
        window.recycle();
    }
}
