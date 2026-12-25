package kr.ivlis.ivlyricsandroid;

import android.app.Instrumentation;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.KeyEvent;
import android.view.Gravity;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;

import java.io.File;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestWatcher;
import org.junit.runner.Description;
import static org.junit.Assert.*;

/** Real production first-use views, touch dispatch, persistence and native window captures. */
@android.annotation.TargetApi(30)
public final class FirstUseUiRegressionTest {
    // Exceeds both stock OverScroller's 250ms animation and queued focus/scroll cadence
    // (300ms in the regression). Unlike isDirty(), OnDraw works on software rendering too.
    private static final long DRAW_QUIET_MS = 400;
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private FirstUseHarnessActivity activity;
    private String language;
    private Runnable onBlockedInput;
    private String originalAnimatorScale;
    private boolean expectedLandscape;

    @Rule public final TestWatcher nativeEvidence = new TestWatcher() {
        @Override protected void failed(Throwable error, Description test) {
            // Capture the failing native window BEFORE cleanup, without waiting for a layout
            // which may itself be the failure. The CI collector already preserves these PNGs.
            try {
                if (activity != null) {
                    onMain(() -> android.util.Log.e("FirstUseUiRegression", "failure-" + test.getMethodName() + greetingDiagnostics()));
                    saveNativeScreenshot("failure-" + test.getMethodName());
                }
            } catch (Throwable captureError) {
                error.addSuppressed(captureError);
            }
        }
        @Override protected void finished(Description test) { cleanup(); }
    };

    private void cleanup() {
        try {
            if (activity != null) onMain(() -> { activity.dismissPrompt(); activity.finish(); });
            instrumentation.waitForIdleSync();
        } finally {
            try {
                if (originalAnimatorScale != null) {
                    shellOutput("settings put global animator_duration_scale " + originalAnimatorScale);
                    awaitSystemAnimatorScale(Float.parseFloat(originalAnimatorScale) > 0f);
                }
            } catch (Exception error) { throw new AssertionError("Restore system animator scale", error); }
            finally {
                instrumentation.getUiAutomation().setRotation(android.app.UiAutomation.ROTATION_UNFREEZE);
            }
        }
    }

    @Test public void welcomeRotatesWithoutMutatingLanguagesOrMovingControls() throws Exception {
        launch("en", 1f, true, false, "dark", true);
        java.util.Map<String, ?> preferences = activity.getSharedPreferences(AiLyricsSettings.PREFS_NAME, 0).getAll();
        String next = ((TextView) activity.view("onboardingNextButton")).getText().toString();
        Rect before = new Rect();
        onMain(() -> activity.view("onboardingUiLanguageSelectButton").getGlobalVisibleRect(before));
        capture("en-welcome-hello-dark");
        awaitGreeting(true);
        capture("en-welcome-korean-dark");
        onMain(() -> {
            Rect after = new Rect();
            activity.view("onboardingUiLanguageSelectButton").getGlobalVisibleRect(after);
            assertEquals("crossfade keeps the picker in place", before, after);
            assertEquals(next, ((TextView) activity.view("onboardingNextButton")).getText().toString());
            assertEquals(preferences, activity.getSharedPreferences(AiLyricsSettings.PREFS_NAME, 0).getAll());
            assertEquals("en", settings().snapshot().uiLang);
            assertEquals(22, AppI18n.UI_LANGUAGES.size());
        });
        awaitGreeting(false);
    }

    @Test public void welcomePickerSelectionStaysStoppedAcrossBackThemeAndRecreation() throws Exception {
        launch("en", 1f, true, false, "light", true);
        String outputLanguage = settings().snapshot().outputLang;
        java.util.Map<String, ?> preferences = activity.getSharedPreferences(AiLyricsSettings.PREFS_NAME, 0).getAll();
        tap(activity.view("onboardingUiLanguageSelectButton"));
        assertGreetingStopped(false);
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        awaitLayout(activity.getWindow().getDecorView());
        assertGreetingStopped(false);
        onMain(() -> assertEquals(preferences, activity.getSharedPreferences(AiLyricsSettings.PREFS_NAME, 0).getAll()));
        capture("en-welcome-picker-dismissed-light");
        tap(activity.view("onboardingUiLanguageSelectButton"));
        // Find the actual row of the sheet, then use the same input-ownership checked pointer
        // injection as the rest of this suite. No performClick/accessibility click shortcut.
        final View[] korean = new View[1];
        onMain(() -> {
            for (View window : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
                for (View row : find(window, View.class)) {
                    if ("ko".equals(row.getTag()) && row.isClickable()) korean[0] = row;
                }
            }
        });
        assertNotNull("Korean choice of the sheet", korean[0]);
        tap(korean[0]);
        language = "ko";
        onMain(() -> {
            assertEquals("ko", settings().snapshot().uiLang);
            assertEquals(outputLanguage, settings().snapshot().outputLang);
            assertEquals(ui("button.next"), ((TextView) activity.view("onboardingNextButton")).getText().toString());
        });
        assertGreetingStopped(true);
        tap(activity.view("onboardingNextButton"));
        tap(activity.view("onboardingBackButton"));
        tap(switches(activity.view("spotifySetupPanel")).get(0));
        assertGreetingStopped(true);
        recreateFirstUseActivity();
        assertGreetingStopped(true);
        SystemClock.sleep(WelcomeGreetingRotation.INTERVAL_MS + 400);
        assertGreetingStopped(true);
        capture("ko-welcome-selected-restored-dark");
    }

    @Test public void welcomeNextBackWithoutLanguageSelectionStaysStopped() throws Exception {
        launch("en", 1f, true, false, "dark", true);
        java.util.Map<String, ?> preferences = activity.getSharedPreferences(AiLyricsSettings.PREFS_NAME, 0).getAll();
        onMain(() -> assertFalse(((WelcomeGreetingRotation) activity.value("onboardingGreetingRotation")).hasLanguageInteraction()));
        // Leave while the presentation says Korean but the persisted UI language is English.
        awaitGreeting(true);
        tap(activity.view("onboardingNextButton"));
        assertGreetingScheduled(false);
        onMain(() -> {
            assertEquals(1, activity.value("onboardingStep"));
            WelcomeGreetingRotation rotation = (WelcomeGreetingRotation) activity.value("onboardingGreetingRotation");
            assertTrue(rotation.hasLanguageInteraction());
            assertFalse("phase exit settles to the UI language", rotation.isKorean());
        });
        tap(activity.view("onboardingBackButton"));
        assertGreetingStopped(false);
        recreateFirstUseActivity();
        SystemClock.sleep(WelcomeGreetingRotation.INTERVAL_MS + 400);
        assertGreetingStopped(false);
        onMain(() -> {
            assertEquals(0, activity.value("onboardingStep"));
            assertEquals(preferences, activity.getSharedPreferences(AiLyricsSettings.PREFS_NAME, 0).getAll());
            assertEquals(ui("button.next"), ((TextView) activity.view("onboardingNextButton")).getText().toString());
        });
        capture("en-welcome-next-back-without-language-restored-dark");
    }

    @Test public void welcomeLifecycleVisibilityAndAccessibilityCancelTimers() throws Exception {
        launch("ko", 1.6f, true, true, "dark", true);
        assertControls(activity.view("spotifySetupPanel"));
        assertGreetingScheduled(true);
        onMain(() -> activity.view("spotifySetupPanel").setVisibility(View.GONE));
        assertGreetingScheduled(false);
        onMain(() -> activity.view("spotifySetupPanel").setVisibility(View.VISIBLE));
        // At large text in landscape the title can scroll fully offscreen.
        reveal(activity.view("onboardingGreetingView"));
        assertGreetingScheduled(true);
        assertTrue(instrumentation.getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME));
        SystemClock.sleep(300);
        assertGreetingScheduled(false);
        onMain(() -> activity.startActivity(new Intent(activity, FirstUseHarnessActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
        awaitLayout(activity.getWindow().getDecorView());
        reveal(activity.view("onboardingGreetingView"));
        assertGreetingScheduled(true);

        onMain(() -> { settings().setBackgroundReduceMotion(true); activity.call("updateOnboardingGreetingActivity"); });
        assertGreetingScheduled(false);
        onMain(() -> { settings().setBackgroundReduceMotion(false); activity.call("updateOnboardingGreetingActivity"); });
        assertGreetingScheduled(true);

        String animatorScale = UiDriver.animatorScale(instrumentation);
        AccessibilityServiceInfo service = instrumentation.getUiAutomation().getServiceInfo();
        int feedback = service.feedbackType;
        int flags = service.flags;
        try {
            shellOutput("settings put global animator_duration_scale 0");
            SystemClock.sleep(300);
            assertGreetingScheduled(false);
            shellOutput("settings put global animator_duration_scale 1");
            SystemClock.sleep(300);
            assertGreetingScheduled(true);
            service.feedbackType = AccessibilityServiceInfo.FEEDBACK_SPOKEN;
            service.flags |= AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE;
            instrumentation.getUiAutomation().setServiceInfo(service);
            SystemClock.sleep(500);
            onMain(() -> activity.call("updateOnboardingGreetingActivity"));
            assertGreetingScheduled(false);
            capture("ko-welcome-static-landscape-font1.6-dark");
        } finally {
            service.feedbackType = feedback;
            service.flags = flags;
            instrumentation.getUiAutomation().setServiceInfo(service);
            shellOutput("settings put global animator_duration_scale " + animatorScale);
        }
        tap(activity.view("onboardingNextButton"));
        assertGreetingScheduled(false);
        tap(activity.view("onboardingBackButton"));
        assertGreetingStopped(true);
        onMain(() -> activity.finish());
        assertGreetingScheduled(false);
    }

    private void assertGreetingScheduled(boolean scheduled) {
        String source = new Throwable().getStackTrace()[1].toString();
        onMain(() -> {
            try {
                java.lang.reflect.Field pending = WelcomeGreetingRotation.class.getDeclaredField("pending");
                pending.setAccessible(true);
                WelcomeGreetingRotation rotation = (WelcomeGreetingRotation) activity.value("onboardingGreetingRotation");
                boolean actual = pending.get(rotation) != null;
                String diagnostics = "";
                if (actual != scheduled) {
                    diagnostics = greetingDiagnostics();
                    android.util.Log.e("FirstUseUiRegression", source + diagnostics);
                }
                assertEquals("welcome timer scheduled at " + source + diagnostics, scheduled, actual);
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
    }

    private String greetingDiagnostics() {
        try {
            WelcomeGreetingRotation rotation = (WelcomeGreetingRotation) activity.value("onboardingGreetingRotation");
            java.lang.reflect.Field active = WelcomeGreetingRotation.class.getDeclaredField("active");
            java.lang.reflect.Field pending = WelcomeGreetingRotation.class.getDeclaredField("pending");
            active.setAccessible(true);
            pending.setAccessible(true);
            View greeting = activity.view("onboardingGreetingView");
            Rect bounds = new Rect();
            boolean visible = greeting != null && greeting.getGlobalVisibleRect(bounds);
            StringBuilder windows = new StringBuilder();
            for (View window : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
                windows.append('[').append(((WindowManager.LayoutParams) window.getLayoutParams()).getTitle())
                        .append(":focused=").append(window.hasWindowFocus()).append(']');
            }
            return "; cachedAnimatorsEnabled=" + android.animation.ValueAnimator.areAnimatorsEnabled()
                    + ", rawAnimatorScale=" + Settings.Global.getString(activity.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE)
                    + ", visible=" + visible + ", bounds=" + bounds
                    + ", shown=" + (greeting != null && greeting.isShown())
                    + ", windowVisibility=" + (greeting == null ? "null" : greeting.getWindowVisibility())
                    + ", windowFocus=" + activity.hasWindowFocus()
                    + ", resumed=" + activity.value("onboardingResumed")
                    + ", phase=" + activity.value("onboardingStep")
                    + ", rotationActive=" + active.getBoolean(rotation)
                    + ", korean=" + rotation.isKorean() + ", stopped=" + rotation.hasLanguageInteraction()
                    + ", pending=" + (pending.get(rotation) != null)
                    + ", appReduceMotion=" + settings().snapshot().background.reduceMotion
                    + ", nativeWindows=" + windows;
        } catch (ReflectiveOperationException error) {
            return "; diagnosticError=" + error;
        }
    }

    private void assertGreetingStopped(boolean korean) {
        assertGreetingScheduled(false);
        onMain(() -> {
            WelcomeGreetingRotation rotation = (WelcomeGreetingRotation) activity.value("onboardingGreetingRotation");
            assertTrue(rotation.hasLanguageInteraction());
            assertEquals(korean, rotation.isKorean());
            assertEquals(korean ? "안녕하세요" : "Hello", activity.view("onboardingGreetingView").getContentDescription());
            assertEquals(korean ? 1f : 0f, activity.view("onboardingGreetingKorean").getAlpha(), 0f);
            assertEquals(korean ? 0f : 1f, activity.view("onboardingGreetingEnglish").getAlpha(), 0f);
        });
    }

    private void awaitGreeting(boolean korean) {
        long deadline = SystemClock.uptimeMillis() + 6500;
        while (SystemClock.uptimeMillis() < deadline) {
            final boolean[] matched = {false};
            onMain(() -> matched[0] = activity.view(korean ? "onboardingGreetingKorean" : "onboardingGreetingEnglish").getAlpha() == 1f);
            if (matched[0]) return;
            SystemClock.sleep(60);
        }
        fail("Greeting did not rotate to " + (korean ? "Korean" : "English"));
    }

    private void awaitCondition(String what, java.util.function.BooleanSupplier condition) {
        long deadline = SystemClock.uptimeMillis() + 6500;
        while (SystemClock.uptimeMillis() < deadline) {
            final boolean[] matched = {false};
            onMain(() -> matched[0] = condition.getAsBoolean());
            if (matched[0]) return;
            SystemClock.sleep(60);
        }
        fail("Still waiting: " + what);
    }

    private String shellOutput(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(command);
                InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] bytes = new byte[4096];
            for (int count; (count = input.read(bytes)) != -1;) output.write(bytes, 0, count);
            return output.toString("UTF-8");
        }
    }

    private void recreateFirstUseActivity() {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(FirstUseHarnessActivity.class.getName(), null, false);
        onMain(() -> activity.recreate());
        FirstUseHarnessActivity recreated = (FirstUseHarnessActivity) instrumentation.waitForMonitorWithTimeout(monitor, 15000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("Activity recreation", recreated);
        activity = recreated;
        awaitLayout(activity.getWindow().getDecorView());
    }

    @Test public void onboardingBackRetryAndRecreationKeepDrafts() throws Exception {
        launch("ko", 1f, true, false, "dark");
        capture("ko-onboarding-1-dark");
        View panel = activity.view("spotifySetupPanel");
        assertControls(panel);
        tap(switches(panel).get(0));
        onMain(() -> assertFalse(((SettingsKit) activity.value("onboardingKit")).p.dark));
        capture("ko-onboarding-1-light");
        tap(activity.view("onboardingNextButton"));
        onMain(() -> assertEquals(1, activity.value("onboardingStep")));
        capture("ko-onboarding-2-light");
        if (!NowPlayingService.isNotificationAccessEnabled(activity)) {
            tap(activity.view("onboardingNextButton"));
            onMain(() -> {
                assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, activity.permissionIntent.getAction());
                assertEquals(1, activity.value("onboardingStep"));
            });
        }
        // Platform grant itself is outside the offline fixture. Enter the same production phase.
        onMain(() -> step(2));
        capture("ko-onboarding-3-light");
        tap(activity.view("onboardingNextButton"));
        onMain(() -> {
            assertEquals(ui("toast.spotify_missing"), ((TextView) activity.view("spotifySetupStatusView")).getText().toString());
            assertFalse(settings().snapshot().hasSpotifyApiCredentials());
            ((EditText) activity.view("spotifySetupClientIdInput")).setText("fixture-client");
            ((EditText) activity.view("spotifySetupClientSecretInput")).setText("fixture-secret");
        });
        capture("ko-onboarding-3-missing-light");
        tap(activity.view("onboardingBackButton"));
        onMain(() -> step(2));
        assertDrafts();
        onMain(() -> {
            activity.put("spotifyCredentialsValidationInFlight", true);
            activity.call("setSpotifyValidationStatus", new Class<?>[]{String.class}, ui("spotify.status_checking"));
            assertFalse(activity.view("onboardingNextButton").isEnabled());
            assertFalse(activity.view("spotifySetupClientSecretInput").isEnabled());
            step(1); step(2);
            assertFalse(activity.view("onboardingNextButton").isEnabled());
            activity.put("spotifyCredentialsValidationInFlight", false);
            activity.call("setSpotifyValidationStatus", new Class<?>[]{String.class}, "Fixture validation error");
            assertTrue(activity.view("onboardingNextButton").isEnabled());
        });
        assertDrafts();
        onMain(() -> {
            settings().setUiLang("en");
            activity.call("applyUiLanguageChange");
        });
        language = "en";
        assertDrafts();
        // Android recreation restores the phase and drafts through the actual saved-instance path.
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(FirstUseHarnessActivity.class.getName(), null, false);
        onMain(() -> activity.recreate());
        FirstUseHarnessActivity recreated = (FirstUseHarnessActivity) instrumentation.waitForMonitorWithTimeout(monitor, 15000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("Activity recreation", recreated);
        activity = recreated;
        instrumentation.waitForIdleSync();
        assertDrafts();
        onMain(() -> {
            assertEquals(2, activity.value("onboardingStep"));
            assertFalse(settings().snapshot().hasSpotifyApiCredentials());
            assertFalse(settings().snapshot().isAiProviderEnabled(AiLyricsSettings.Provider.LOCAL_AI_ID));
        });
        capture("en-onboarding-3-restored-light");
    }

    /** Without Spotify one still searches for songs, and the settings belong to that too. */
    @Test public void settingsOpenWithoutSpotify() throws Exception {
        launch("ko", 1f, true, false, "dark");
        onMain(() -> step(2));
        onMain(() -> activity.call("continueWithoutSpotify"));
        awaitCondition("the search for songs opens", () -> activity.value("lyricsSearchDialog") != null);
        onMain(() -> ((SettingsSheet) activity.value("lyricsSearchDialog")).dismiss());
        onMain(() -> activity.call("showSettingsPanel", new Class<?>[]{boolean.class}, true));
        awaitCondition("settings open", () -> activity.view("settingsPanel") != null && activity.view("settingsPanel").isShown());
        onMain(() -> {
            settings().setUiLang("en");
            activity.call("applyUiLanguageChange");
        });
        awaitCondition("and stay open in another language", () -> activity.view("settingsPanel") != null && activity.view("settingsPanel").isShown());
        onMain(() -> assertFalse("first use does not come back", activity.view("spotifySetupPanel").isShown()));
    }

    @Test public void germanNarrowLargeTextAndGuide() throws Exception {
        launch("de", 2f, true, false, "light");
        capture("de-onboarding-1-font2-light");
        assertControls(activity.view("spotifySetupPanel"));
        tap(activity.view("onboardingNextButton"));
        capture("de-onboarding-2-font2-light");
        onMain(() -> step(2));
        onMain(() -> ((EditText) activity.view("spotifySetupClientIdInput")).setText("fixture-client"));
        tap(button(activity.view("spotifySetupPanel"), ui("onboarding.spotify_help")));
        SettingsSheet guide = (SettingsSheet) activity.value("spotifyGuideSheet");
        assertNotNull("the guide is a sheet over the form", guide);
        View root = guide.getWindow().getDecorView();
        assertControls(root);
        onMain(() -> {
            for (int step = 0; step < 6; step++) {
                String title = ui("spotify.step" + step + ".title");
                assertTrue("step " + (step + 1), find(root, TextView.class).stream().anyMatch(text -> title.contentEquals(text.getText())));
            }
        });
        List<Button> copies = buttons(root);
        copies.removeIf(button -> button.getContentDescription() == null || !button.getContentDescription().toString().startsWith(ui("button.copy")));
        assertEquals("every value of the guide can be copied", 4, copies.size());
        // The last one is under the edge of the window at this size: the sheet has to scroll to it.
        reveal(copies.get(3));
        capture("de-onboarding-3-guide-font2-light");
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        awaitFocusedWindow();
        onMain(() -> {
            assertNull("Back closes only the guide", activity.value("spotifyGuideSheet"));
            assertEquals(2, activity.value("onboardingStep"));
            assertEquals("fixture-client", ((EditText) activity.view("spotifySetupClientIdInput")).getText().toString());
            ((EditText) activity.view("spotifySetupClientIdInput")).setText("");
        });
        tap(activity.view("onboardingNextButton"));
        capture("de-onboarding-3-action-font2-light");
    }

    @Test public void koreanOnboardingLandscapeScroll() throws Exception {
        launch("ko", 1.6f, true, true, "dark");
        assertControls(activity.view("spotifySetupPanel"));
        capture("ko-onboarding-landscape-font1.6-dark-top");
        tap(activity.view("onboardingNextButton"));
        onMain(() -> assertEquals(1, activity.value("onboardingStep")));
        capture("ko-onboarding-landscape-font1.6-dark-permission");
        onMain(() -> step(2));
        assertControls(activity.view("spotifySetupPanel"));
        reveal(activity.view("onboardingNextButton"));
        capture("ko-onboarding-landscape-font1.6-dark-action");
        tap(activity.view("onboardingBackButton"));
        onMain(() -> assertEquals(1, activity.value("onboardingStep")));
    }

    @Test public void onboardingTapWaitsForClampedScroll() throws Exception {
        launch("ko", 1.6f, true, true, "dark");
        tapAfterQueuedClampedScroll(activity.view("onboardingNextButton"));
        onMain(() -> assertEquals(1, activity.value("onboardingStep")));
        onMain(() -> step(2));
        tapAfterQueuedClampedScroll(activity.view("onboardingBackButton"));
        onMain(() -> assertEquals(1, activity.value("onboardingStep")));
    }

    @Test public void onboardingWaitsForNonFocusableInputOverlay() throws Exception {
        launch("ko", 1.6f, true, true, "dark");
        View next = activity.view("onboardingNextButton");
        reveal(next);
        View blocker = new View(activity);
        AtomicInteger blockedTouches = new AtomicInteger();
        blocker.setOnTouchListener((view, event) -> { blockedTouches.incrementAndGet(); return true; });
        WindowManager manager = activity.getWindowManager();
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.token = activity.getWindow().getDecorView().getWindowToken();
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.setTitle("first-use-input-blocker");
        onMain(() -> manager.addView(blocker, params));
        AtomicInteger observedBlockers = new AtomicInteger();
        onBlockedInput = () -> {
            assertTrue("app focus does not prove native hit ownership", activity.hasWindowFocus());
            assertTrue(blocker.isAttachedToWindow());
            observedBlockers.incrementAndGet();
            // Remove only this test-owned transparent input window, after the real input
            // snapshot observed it. Do not hide system UI or inject a preliminary/retry tap.
            blocker.postDelayed(() -> manager.removeViewImmediate(blocker), 600);
        };
        try {
            tap(next, () -> {
                assertEquals("waiter observed the native nonfocusable input blocker", 1, observedBlockers.get());
                assertFalse("blocker left before the single DOWN", blocker.isAttachedToWindow());
            });
            assertEquals("no native pointer was sent into the covering window", 0, blockedTouches.get());
            onMain(() -> assertEquals(1, activity.value("onboardingStep")));
            capture("ko-onboarding-landscape-after-input-overlay");
        } finally {
            onBlockedInput = null;
            onMain(() -> { if (blocker.isAttachedToWindow()) manager.removeViewImmediate(blocker); });
        }
    }

    private void tapAfterQueuedClampedScroll(View target) {
        reveal(target);
        // Like queued focus/rectangle requests, these native scrolls do not move the
        // button at the edge, but OverScroller is active and can intercept the first DOWN.
        ScrollView scroll = (ScrollView) activity.view("spotifySetupScrollView");
        AtomicInteger requests = new AtomicInteger();
        AtomicLong lastRequest = new AtomicLong();
        Runnable clampedScroll = () -> {
            scroll.smoothScrollBy(0, 0);
            requests.incrementAndGet();
            lastRequest.set(SystemClock.uptimeMillis());
        };
        onMain(() -> {
            for (int index = 0; index < 8; index++) scroll.postDelayed(clampedScroll, index * 300L);
        });
        try {
            // Assert BEFORE input: a coincidentally successful click must not hide a waiter
            // returning between 300ms requests or inside the stock 250ms scroll animation.
            tap(target, () -> {
                assertEquals("all queued native scrolls completed before the single DOWN", 8, requests.get());
                assertTrue("stock 250ms native scroll completed before DOWN",
                        SystemClock.uptimeMillis() - lastRequest.get() > 250);
            });
        } finally {
            onMain(() -> scroll.removeCallbacks(clampedScroll));
        }
    }

    @Test public void koreanLanguageChoicesPersistIndependently() throws Exception {
        launch("ko", 1f, false, false, "dark");
        showPrompt("ja", "fixture:ja");
        View root = promptRoot();
        List<Switch> toggles = switches(root);
        assertEquals(2, toggles.size());
        assertEquals(1, buttons(root).size());
        assertControls(root);
        assertHint(false);
        capture("ko-language-none-dark");
        tap(toggles.get(0));
        assertHint(false); // Google is translation-only and needs no pronunciation notice here.
        capture("ko-language-translation-dark");
        tap(button(root, ui("first_language.apply")));
        assertRule("ja", true, false);

        showPrompt("fr", "fixture:fr");
        root = promptRoot(); toggles = switches(root);
        tap(toggles.get(1));
        assertHint(true);
        assertEquals(ui("first_language.pronunciation_ai_provider_hint"),
                ((TextView) root.findViewWithTag("first-language-provider-hint")).getText().toString());
        capture("ko-language-pronunciation-dark");
        tap(button(root, ui("first_language.apply")));
        assertRule("fr", false, true);

        showPrompt("de", "fixture:de");
        root = promptRoot(); toggles = switches(root);
        tap(toggles.get(0)); tap(toggles.get(1));
        tap(button(root, ui("first_language.apply")));
        assertRule("de", true, true);

        showPrompt("ru", "fixture:ru");
        tap(button(promptRoot(), ui("first_language.original")));
        onMain(() -> {
            AiLyricsSettings reloaded = new AiLyricsSettings(activity.getApplicationContext());
            assertFalse(reloaded.shouldPromptForFirstLanguage("ru"));
            assertFalse(reloaded.snapshot().languageRules.get("ru").enabled());
            assertFalse(reloaded.snapshot().hasEnabledAiProvider());
            assertFalse(reloaded.snapshot().isAiProviderEnabled(AiLyricsSettings.Provider.LOCAL_AI_ID));
            reloaded.shutdown();
            assertEquals(4, activity.supplementRequests);
        });
        onMain(() -> {
            activity.seedTrack("ja", "fixture:ja-reopen");
            assertEquals(true, activity.call("showFirstLanguagePrompt", new Class<?>[]{String.class}, "ja"));
        });
        root = promptRoot();
        assertTrue(switches(root).get(0).isChecked());
        assertFalse(switches(root).get(1).isChecked());
        tap(switches(root).get(1));
        capture("ko-language-reopened-current-dark");
        View close = root.findViewWithTag("sheet.close");
        tap(close);
        assertRule("ja", true, false); // Closing discards uncommitted edits.
        onMain(() -> assertEquals(5, activity.supplementRequests));
    }

    @Test public void languagePromptLandscapeLargeTextAndStaleSong() throws Exception {
        launch("de", 2f, false, true, "light");
        showPrompt("ja", "fixture:ja");
        View root = promptRoot();
        capture("de-language-landscape-font2-light-top");
        tap(switches(root).get(1));
        assertHint(true);
        assertControls(root);
        capture("de-language-landscape-font2-light-choices");
        Button apply = button(root, ui("first_language.apply"));
        reveal(apply);
        capture("de-language-landscape-font2-light-action");
        onMain(() -> activity.put("currentLyricsKey", "fixture:new-song"));
        tap(apply);
        onMain(() -> {
            assertFalse(settings().snapshot().languageRules.containsKey("ja"));
            assertEquals(0, activity.supplementRequests);
        });
    }

    @Test public void arabicRtlAndMissingTranslationProvider() throws Exception {
        launch("ar", 1.8f, false, false, "light");
        onMain(() -> settings().setGoogleTranslateEnabled(false));
        showPrompt("ja", "fixture:ja");
        View root = promptRoot();
        tap(switches(root).get(0));
        assertHint(true);
        assertEquals(ui("first_language.translation_provider_hint"),
                ((TextView) root.findViewWithTag("first-language-provider-hint")).getText().toString());
        assertControls(root);
        capture("ar-language-font1.8-light");
        reveal(button(root, ui("first_language.apply")));
        capture("ar-language-font1.8-light-action");
        tap(switches(root).get(0));
        assertHint(false);
        onMain(() -> ((SettingsSheet) activity.value("firstLanguagePromptDialog")).cancel());
        onMain(() -> assertEquals(1, activity.supplementRequests));
    }

    private void launch(String locale, float scale, boolean onboarding, boolean landscape, String theme) {
        launch(locale, scale, onboarding, landscape, theme, false);
    }

    private void launch(String locale, float scale, boolean onboarding, boolean landscape, String theme, boolean greetingMotion) {
        language = locale;
        expectedLandscape = landscape;
        if (greetingMotion) {
            // The CI emulator deliberately disables animations. Motion scenarios establish
            // their own OS precondition and restore it even when a native assertion fails.
            try {
                originalAnimatorScale = UiDriver.animatorScale(instrumentation);
                shellOutput("settings put global animator_duration_scale 1");
                awaitSystemAnimatorScale(true);
            } catch (Exception error) { throw new AssertionError("Enable system motion for greeting scenario", error); }
        }
        AccessibilityServiceInfo service = instrumentation.getUiAutomation().getServiceInfo();
        service.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        instrumentation.getUiAutomation().setServiceInfo(service);
        instrumentation.getUiAutomation().setRotation(landscape ? Surface.ROTATION_90 : Surface.ROTATION_0);
        FirstUseHarnessActivity.prepare(locale, scale);
        Intent intent = new Intent(instrumentation.getTargetContext(), FirstUseHarnessActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("language", locale).putExtra("theme", theme)
                .putExtra("onboarding", onboarding).putExtra("greeting_motion", greetingMotion);
        activity = (FirstUseHarnessActivity) instrumentation.startActivitySync(intent);
        assertTrue("native scenario rotation accepted", instrumentation.getUiAutomation()
                .setRotation(landscape ? Surface.ROTATION_90 : Surface.ROTATION_0));
        instrumentation.waitForIdleSync();
        SystemClock.sleep(400);
        awaitLayout(activity.getWindow().getDecorView());
        assertEquals(scale, activity.getResources().getConfiguration().fontScale, 0.01f);
        assertEquals("real Activity orientation", landscape ? Configuration.ORIENTATION_LANDSCAPE
                : Configuration.ORIENTATION_PORTRAIT, activity.getResources().getConfiguration().orientation);
        Rect window = activity.getWindowManager().getCurrentWindowMetrics().getBounds();
        assertEquals("real native window aspect: " + window, landscape, window.width() > window.height());
    }

    private void awaitSystemAnimatorScale(boolean enabled) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (SystemClock.uptimeMillis() < deadline) {
            final boolean[] matched = {false};
            onMain(() -> matched[0] = android.animation.ValueAnimator.areAnimatorsEnabled() == enabled
                    && (Settings.Global.getFloat(instrumentation.getTargetContext().getContentResolver(),
                            Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f) == enabled);
            if (matched[0]) return;
            SystemClock.sleep(50);
        }
        fail("System animator scale/cache did not become " + (enabled ? "enabled" : "disabled"));
    }

    private void showPrompt(String source, String key) {
        onMain(() -> {
            activity.seedTrack(source, key);
            assertEquals(true, activity.call("maybeShowFirstLanguagePrompt"));
        });
    }
    private View promptRoot() {
        SettingsSheet sheet = (SettingsSheet) activity.value("firstLanguagePromptDialog");
        assertNotNull(sheet);
        return sheet.getWindow().getDecorView();
    }
    private void assertHint(boolean visible) {
        onMain(() -> assertEquals(visible ? View.VISIBLE : View.GONE,
                promptRoot().findViewWithTag("first-language-provider-hint").getVisibility()));
    }
    private void assertRule(String source, boolean translation, boolean pronunciation) {
        onMain(() -> {
            AiLyricsSettings reloaded = new AiLyricsSettings(activity.getApplicationContext());
            AiLyricsSettings.LanguageRule rule = reloaded.snapshot().languageRules.get(source);
            assertNotNull(source, rule);
            assertEquals(translation, rule.translationEnabled);
            assertEquals(pronunciation, rule.pronunciationEnabled);
            assertFalse(reloaded.shouldPromptForFirstLanguage(source));
            reloaded.shutdown();
        });
    }
    private void assertDrafts() {
        onMain(() -> {
            assertEquals("fixture-client", ((EditText) activity.view("spotifySetupClientIdInput")).getText().toString());
            assertEquals("fixture-secret", ((EditText) activity.view("spotifySetupClientSecretInput")).getText().toString());
        });
    }
    private AiLyricsSettings settings() { return (AiLyricsSettings) activity.value("aiLyricsSettings"); }
    private void step(int phase) { activity.call("showOnboardingStep", new Class<?>[]{int.class}, phase); }
    private String ui(String key) { return AppI18n.t(language, key); }
    private void onMain(Runnable action) {
        java.util.concurrent.atomic.AtomicReference<Throwable> failure = new java.util.concurrent.atomic.AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try { action.run(); } catch (Throwable error) { failure.set(error); }
        });
        instrumentation.waitForIdleSync();
        if (failure.get() instanceof Error) throw (Error) failure.get();
        if (failure.get() instanceof RuntimeException) throw (RuntimeException) failure.get();
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private void reveal(View view) {
        awaitLayout(view);
        onMain(() -> {
            Rect desired = new Rect(0, 0, view.getWidth(), view.getHeight());
            desired.offset(view.getScrollX(), view.getScrollY());
            view.requestRectangleOnScreen(desired, true);
            // ScrollView's rectangle request can stop inside its padding. The production form
            // clips that padding to protect system bars, so reveal the actual native touch frame.
            android.view.ViewParent parent = view.getParent();
            while (parent instanceof View) {
                if (parent instanceof ScrollView) {
                    ScrollView scroll = (ScrollView) parent;
                    int[] target = new int[2], viewport = new int[2];
                    view.getLocationOnScreen(target);
                    scroll.getLocationOnScreen(viewport);
                    int top = viewport[1] + scroll.getPaddingTop();
                    int bottom = viewport[1] + scroll.getHeight() - scroll.getPaddingBottom();
                    int delta = target[1] + view.getHeight() > bottom
                            ? target[1] + view.getHeight() - bottom : target[1] < top ? target[1] - top : 0;
                    scroll.scrollBy(0, delta);
                }
                parent = ((View) parent).getParent();
            }
        });
        awaitLayout(view);
    }
    private void tap(View view) {
        tap(view, () -> {});
    }
    private void tap(View view, Runnable beforeDown) {
        reveal(view);
        TapPoint target = awaitReady(view, true);
        float x = target.x, y = target.y;
        android.util.Log.i("FirstUseUiRegression", "Single native tap at " + x + "," + y
                + ", hit=" + target.hit + ", target=" + view + ", step=" + activity.value("onboardingStep"));
        onMain(beforeDown);
        long time = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, x, y, 0);
        instrumentation.sendPointerSync(down);
        SystemClock.sleep(60);
        MotionEvent up = MotionEvent.obtain(time, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y, 0);
        instrumentation.sendPointerSync(up);
        down.recycle(); up.recycle(); instrumentation.waitForIdleSync();
        awaitFocusedWindow();
    }

    private void awaitFocusedWindow() {
        // Popup focus can transfer AFTER pointer dispatch/looper idle. Observe the actual
        // native focus owner over time before choosing the tree for the strict frame wait.
        long deadline = SystemClock.uptimeMillis() + 15000;
        View previous = null;
        long focusedSince = 0;
        while (SystemClock.uptimeMillis() < deadline) {
            final View[] focused = {null};
            onMain(() -> {
                for (View window : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
                    if (window.isAttachedToWindow() && window.hasWindowFocus()) focused[0] = window;
                }
            });
            if (focused[0] != previous) focusedSince = SystemClock.uptimeMillis();
            previous = focused[0];
            if (previous != null && SystemClock.uptimeMillis() - focusedSince >= DRAW_QUIET_MS) {
                awaitLayout(previous);
                return;
            }
            SystemClock.sleep(80);
        }
        fail("Native focus did not settle after pointer dispatch");
    }

    private void awaitLayout(View view) { awaitReady(view, false); }

    private TapPoint awaitReady(View view, boolean checkInput) {
        long deadline = SystemClock.uptimeMillis() + 15000;
        Rect previous = new Rect();
        AtomicLong lastDraw = new AtomicLong();
        AtomicInteger draws = new AtomicInteger();
        ViewTreeObserver[] observer = new ViewTreeObserver[1];
        ViewTreeObserver.OnDrawListener draw = () -> {
            lastDraw.set(SystemClock.uptimeMillis());
            draws.incrementAndGet();
        };
        onMain(() -> {
            observer[0] = view.getViewTreeObserver();
            observer[0].addOnDrawListener(draw);
            view.getRootView().invalidate(); // Require a real frame, including after root rebuilds.
        });
        int stable = 0;
        long inputReadySince = 0;
        String inputState = "not sampled", previousInputState = "";
        try {
            while (SystemClock.uptimeMillis() < deadline) {
                acknowledgeImmersiveEducation();
                awaitUiFrame(view);
                Rect bounds = new Rect();
                TapPoint target = new TapPoint();
                final boolean[] ready = {false};
                onMain(() -> {
                    int[] xy = new int[2]; view.getLocationOnScreen(xy);
                    bounds.set(xy[0], xy[1], xy[0] + view.getWidth(), xy[1] + view.getHeight());
                    ready[0] = view.isAttachedToWindow() && view.isShown() && view.isLaidOut()
                            && view.hasWindowFocus() && view.getWidth() > 0 && view.getHeight() > 0;
                    Rect actualWindow = activity.getWindowManager().getCurrentWindowMetrics().getBounds();
                    ready[0] &= (actualWindow.width() > actualWindow.height()) == expectedLandscape
                            && activity.getResources().getConfiguration().orientation == (expectedLandscape
                                    ? Configuration.ORIENTATION_LANDSCAPE : Configuration.ORIENTATION_PORTRAIT);
                    for (View ancestor = view; ancestor != null;
                            ancestor = ancestor.getParent() instanceof View ? (View) ancestor.getParent() : null) {
                        ready[0] &= !ancestor.isLayoutRequested();
                    }
                    if (checkInput && ready[0]) {
                        assertTrue("enabled native target: " + view, view.isEnabled());
                        assertTrue("48dp target: " + view, view.getWidth() >= dp(48) && view.getHeight() >= dp(48));
                        ready[0] = view.getLocalVisibleRect(target.hit);
                        target.hit.offset(-view.getScrollX(), -view.getScrollY());
                        ready[0] &= target.hit.intersect(0, 0, view.getWidth(), view.getHeight());
                        ready[0] &= target.hit.width() >= dp(48) && target.hit.height() >= dp(48);
                        target.x = xy[0] + target.hit.exactCenterX(); target.y = xy[1] + target.hit.exactCenterY();
                        Rect window = new Rect(); view.getWindowVisibleDisplayFrame(window);
                        ready[0] &= window.contains(Math.round(target.x), Math.round(target.y));
                        Rect metrics = activity.getWindowManager().getCurrentWindowMetrics().getBounds();
                        target.width = metrics.width(); target.height = metrics.height();
                        target.title = ((WindowManager.LayoutParams) view.getRootView().getLayoutParams()).getTitle().toString();
                    }
                });
                stable = ready[0] && previous.equals(bounds) ? stable + 1 : 0;
                boolean inputReady = !checkInput;
                if (checkInput && ready[0]) {
                    NativeInputWindowState input = NativeInputWindowState.parse(readInputDump(), view.getDisplay().getDisplayId());
                    int uid = activity.getApplicationInfo().uid;
                    float halfTarget = dp(48) / 2f - 0.5f;
                    inputReady = input.width == target.width && input.height == target.height
                            && input.targets(target.x, target.y, uid, target.title);
                    for (float dx : new float[]{-halfTarget, halfTarget}) {
                        for (float dy : new float[]{-halfTarget, halfTarget}) {
                            inputReady &= input.targets(target.x + dx, target.y + dy, uid, target.title);
                        }
                    }
                    inputState = input.width + "x" + input.height + " @" + target.x + "," + target.y
                            + " -> " + input.targetAt(target.x, target.y);
                    if (!inputState.equals(previousInputState)) {
                        android.util.Log.i("FirstUseUiRegression", "Native input " + (inputReady ? "ready: " : "blocked: ") + inputState);
                        inputReadySince = 0;
                    }
                    previousInputState = inputState;
                    if (!inputReady && onBlockedInput != null) {
                        Runnable observed = onBlockedInput;
                        onBlockedInput = null;
                        onMain(observed);
                    }
                }
                if (!inputReady || !ready[0] || !previous.equals(bounds)) inputReadySince = 0;
                else if (inputReadySince == 0) inputReadySince = SystemClock.uptimeMillis();
                long now = SystemClock.uptimeMillis();
                if (stable >= 3 && lastDraw.get() > 0 && now - lastDraw.get() >= DRAW_QUIET_MS
                        && inputReady && (!checkInput || now - inputReadySince >= DRAW_QUIET_MS)) {
                    android.util.Log.i("FirstUseUiRegression", "Native settled: frames=" + draws.get()
                            + ", draw quiet=" + (now - lastDraw.get()) + "ms, input=" + inputState);
                    return target;
                }
                previous.set(bounds);
                SystemClock.sleep(80);
            }
            fail("Native layout/drawing/input did not settle: " + view + " at " + previous
                    + ", stable=" + stable + ", last draw age=" + (SystemClock.uptimeMillis() - lastDraw.get())
                    + ", input=" + inputState);
            throw new AssertionError("unreachable");
        } finally {
            onMain(() -> {
                if (observer[0].isAlive()) observer[0].removeOnDrawListener(draw);
            });
        }
    }

    private void awaitUiFrame(View view) {
        CountDownLatch traversed = new CountDownLatch(1);
        onMain(() -> view.postOnAnimation(() -> view.post(traversed::countDown)));
        try {
            assertTrue("native UI frame/traversal completed", traversed.await(3, TimeUnit.SECONDS));
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt(); throw new AssertionError(error);
        }
        instrumentation.waitForIdleSync();
    }

    private String readInputDump() {
        try (InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.getUiAutomation().executeShellCommand("dumpsys input"));
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString("UTF-8");
        } catch (java.io.IOException error) { throw new AssertionError("Native input snapshot", error); }
    }

    private static final class TapPoint {
        final Rect hit = new Rect();
        float x, y;
        int width, height;
        String title;
    }

    private void acknowledgeImmersiveEducation() {
        // Android can show this after the first layout or after rotation. Match only its known
        // education view; never click unrelated system dialogs or app actions to obtain focus.
        for (android.view.accessibility.AccessibilityWindowInfo window : instrumentation.getUiAutomation().getWindows()) {
            AccessibilityNodeInfo root = window.getRoot();
            if (root != null) {
                for (String namespace : new String[]{"android", "com.android.systemui"}) {
                    if (!root.findAccessibilityNodeInfosByViewId(namespace + ":id/immersive_cling_description").isEmpty()) {
                        for (AccessibilityNodeInfo ok : root.findAccessibilityNodeInfosByViewId(namespace + ":id/ok")) {
                            ok.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                            ok.recycle();
                        }
                    }
                }
                root.recycle();
            }
            window.recycle();
        }
    }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }

    private void assertControls(View root) {
        onMain(() -> inspect(root));
    }
    private void inspect(View view) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof Button || view instanceof EditText || view instanceof ImageButton) {
            assertTrue("minimum height: " + view, view.getHeight() >= dp(48));
            assertTrue("minimum width: " + view, view.getWidth() >= dp(48));
        }
        if (view instanceof TextView && !(view instanceof EditText)) {
            TextView text = (TextView) view;
            if (text.getLayout() != null) {
                for (int line = 0; line < text.getLayout().getLineCount(); line++) {
                    assertEquals("untruncated: " + text.getText(), 0, text.getLayout().getEllipsisCount(line));
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                View child = group.getChildAt(index);
                if (child.getVisibility() != View.VISIBLE) continue;
                assertTrue("no horizontal overflow: " + child, child.getLeft() >= 0 && child.getRight() <= group.getWidth());
                inspect(child);
            }
        }
    }

    private static <T extends View> List<T> find(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(root) && root.getVisibility() == View.VISIBLE) result.add(type.cast(root));
        if (root instanceof ViewGroup && root.getVisibility() == View.VISIBLE) {
            ViewGroup group = (ViewGroup) root;
            for (int index = 0; index < group.getChildCount(); index++) result.addAll(find(group.getChildAt(index), type));
        }
        return result;
    }
    private static List<Switch> switches(View root) { return find(root, Switch.class); }
    private static List<Button> buttons(View root) {
        List<Button> buttons = find(root, Button.class);
        buttons.removeIf(value -> value instanceof Switch);
        return buttons;
    }
    private static Button button(View root, String text) {
        for (Button candidate : buttons(root)) if (text.contentEquals(candidate.getText())) return candidate;
        throw new AssertionError("Missing button: " + text);
    }

    private void capture(String name) throws Exception {
        SettingsSheet sheet = (SettingsSheet) activity.value("firstLanguagePromptDialog");
        if (sheet == null) sheet = (SettingsSheet) activity.value("spotifyGuideSheet");
        awaitLayout(sheet == null ? activity.getWindow().getDecorView() : sheet.getWindow().getDecorView());
        instrumentation.waitForIdleSync();
        SystemClock.sleep(300);
        saveNativeScreenshot(name);
    }

    private void saveNativeScreenshot(String name) throws Exception {
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull("native window screenshot", bitmap);
        File directory = new File(activity.getExternalFilesDir(null), "first-use-screenshots");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        File temporary = new File(directory, name + ".png.tmp");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        }
        assertTrue("publish complete screenshot", temporary.renameTo(new File(directory, name + ".png")));
        bitmap.recycle();
    }
}
