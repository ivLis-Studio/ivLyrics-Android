package kr.ivlis.ivlyricsandroid;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/** Download, quality, memory and test controls inside the Local AI provider card (both APKs). */
@SuppressLint("ViewConstructor")
final class LocalAiSettingsView extends LinearLayout {
    private static final String TAG = "ivLyricsLocalAi";
    private final AiLyricsSettings settings;
    private final SettingsKit kit;
    private final SettingsPalette palette;
    private final LocalAiRuntime runtime;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable render = this::render;
    private final Runnable listener = () -> {
        main.removeCallbacks(render);
        main.post(render);
    };
    private final TextView status;
    private final ProgressBar progress;
    private final LinearLayout actions;
    private final TextView testResult;
    private final TextView qualityTitle;
    private final SettingsKit.Choice quality;
    private final TextView tierHint;
    private final TextView idleTitle;
    private final SettingsKit.Choice idle;
    private final TextView privacy;
    private boolean confirmRemove;
    private boolean testRunning;
    private boolean testSucceeded;
    private String testText;
    private String loggedError;
    private int testToken;
    private CompletableFuture<LocalAiRuntime.TestResult> testFuture;
    private String testLanguage;
    private String testUiLanguage;
    private String testTier;

    LocalAiSettingsView(Context context, AiLyricsSettings settings, SettingsKit kit) {
        super(context);
        this.settings = settings;
        this.kit = kit;
        this.palette = kit.p;
        this.runtime = LocalAiProvider.runtime(context);
        setOrientation(VERTICAL);

        status = text(14.5f, palette.text2, kit.regular);
        status.setLineSpacing(dp(3), 1f);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(status, matchWrap(0));

        progress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressDrawable(progressBar());
        LayoutParams progressParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(6));
        progressParams.topMargin = dp(12);
        addView(progress, progressParams);

        actions = new LinearLayout(context);
        actions.setOrientation(VERTICAL);
        addView(actions, matchWrap(14));

        testResult = text(13.5f, palette.text2, kit.regular);
        testResult.setLineSpacing(dp(3), 1f);
        testResult.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(testResult, matchWrap(12));

        // Headings are set in render(), so a page reused after a UI language change follows it.
        qualityTitle = text(16f, palette.text, kit.regular);
        addView(qualityTitle, matchWrap(24));
        List<SettingsKit.Option> tiers = new ArrayList<>();
        for (LocalAiModels.Tier tier : LocalAiModels.TIERS) tiers.add(new SettingsKit.Option(tier.id, ui(tier.labelKey)));
        quality = kit.segmented(tiers, settings.localAiTier(), this::selectTier);
        addView(quality.view, matchWrap(12));
        tierHint = text(13.5f, palette.text3, kit.regular);
        tierHint.setLineSpacing(dp(3), 1f);
        addView(tierHint, matchWrap(10));

        idleTitle = text(16f, palette.text, kit.regular);
        addView(idleTitle, matchWrap(24));
        List<SettingsKit.Option> minutes = new ArrayList<>();
        for (int value : LocalAiModels.IDLE_UNLOAD_MINUTES) minutes.add(new SettingsKit.Option(String.valueOf(value), idleLabel(value)));
        idle = kit.segmented(minutes, String.valueOf(settings.localAiIdleMinutes()), value -> {
            settings.setLocalAiIdleMinutes(Integer.parseInt(value));
            applySettings();
            render();
        });
        addView(idle.view, matchWrap(12));

        privacy = text(13.5f, palette.text3, kit.regular);
        privacy.setLineSpacing(dp(3), 1f);
        addView(privacy, matchWrap(20));
        render();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        runtime.addListener(listener);
        applySettings();
        render();
    }

    @Override
    protected void onDetachedFromWindow() {
        clearTest();
        runtime.removeListener(listener);
        main.removeCallbacks(render);
        super.onDetachedFromWindow();
    }

    private void applySettings() {
        runtime.configure(LocalAiModels.tier(settings.localAiTier()), settings.localAiIdleMinutes());
    }

    private void selectTier(String tierId) {
        if (!tierId.equals(settings.localAiTier())) {
            settings.setLocalAiTier(tierId);
            confirmRemove = false;
            clearTest();
            // A different tier releases the loaded model, as on the desktop.
            applySettings();
        }
        render();
    }

    private void render() {
        AiLyricsSettings.Snapshot settingsSnapshot = settings.snapshot();
        if (testTier != null && (!testTier.equals(settings.localAiTier())
                || !testLanguage.equals(settingsSnapshot.resolveTargetLanguage(""))
                || !testUiLanguage.equals(settingsSnapshot.uiLang))) clearTest();
        LocalAiRuntime.Status snapshot = runtime.status();
        boolean supported = snapshot.unsupportedReason == null;
        qualityTitle.setText(ui("local_ai.quality"));
        tierHint.setText(ui("local_ai.tier_hint"));
        idleTitle.setText(ui("local_ai.idle_unload"));
        privacy.setText(ui("local_ai.privacy"));
        logError(snapshot.error);
        status.setText(statusText(snapshot));
        status.setTextColor(snapshot.phase == LocalAiRuntime.Phase.ERROR ? palette.danger
                : snapshot.phase == LocalAiRuntime.Phase.READY ? palette.ok : palette.text2);
        boolean downloading = snapshot.phase == LocalAiRuntime.Phase.DOWNLOADING;
        progress.setVisibility(downloading ? VISIBLE : GONE);
        progress.setProgress((int) Math.round(Math.min(1d, snapshot.loadedBytes / (double) snapshot.totalBytes) * 1000));
        renderActions(snapshot, supported);
        testResult.setVisibility(testText == null ? GONE : VISIBLE);
        testResult.setText(testText);
        testResult.setTextColor(testSucceeded ? palette.ok : palette.danger);
        for (int index = 0; index < LocalAiModels.TIERS.size(); index++) {
            LocalAiModels.Tier tier = LocalAiModels.TIERS.get(index);
            String size = LocalAiModels.formatGigabytes(tier.sizeBytes);
            boolean downloaded = snapshot.isDownloaded(tier);
            TextView item = (TextView) quality.items.get(index);
            item.setText(ui(tier.labelKey) + "\n" + size + (downloaded ? " ✓" : ""));
            item.setContentDescription(ui("local_ai.quality") + ", " + ui(tier.labelKey) + ", " + size
                    + (downloaded ? ", " + ui("local_ai.tier_downloaded") : ""));
        }
        quality.select(snapshot.tier.id);
        quality.setEnabled(supported && !snapshot.isBusy());
        for (int index = 0; index < LocalAiModels.IDLE_UNLOAD_MINUTES.length; index++) {
            ((TextView) idle.items.get(index)).setText(idleLabel(LocalAiModels.IDLE_UNLOAD_MINUTES[index]));
        }
        idle.select(String.valueOf(settings.localAiIdleMinutes()));
    }

    private String idleLabel(int minutes) {
        return minutes == 0 ? ui("local_ai.idle_never")
                : minutes % 60 == 0 ? LocalAiModels.format(ui("local_ai.idle_after_hours"), "hours", String.valueOf(minutes / 60))
                : LocalAiModels.format(ui("local_ai.idle_after"), "minutes", String.valueOf(minutes));
    }

    private Drawable progressBar() {
        ClipDrawable fill = new ClipDrawable(kit.rect(palette.accent, 3f), Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{kit.rect(palette.surface4, 3f), fill});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        return layers;
    }

    private void renderActions(LocalAiRuntime.Status snapshot, boolean supported) {
        actions.removeAllViews();
        if (!supported) {
            return;
        }
        boolean busy = snapshot.isBusy();
        boolean hasModel = snapshot.isDownloaded(snapshot.tier);
        if (snapshot.phase == LocalAiRuntime.Phase.DOWNLOADING) {
            actions.addView(button(ui("local_ai.cancel"), false, true, runtime::cancelDownload), matchWrap(0));
            return;
        }
        if (!hasModel) {
            actions.addView(button(LocalAiModels.format(ui("local_ai.download"), "size",
                    LocalAiModels.formatGigabytes(snapshot.tier.sizeBytes)), true, true, () -> {
                clearTest();
                applySettings();
                runtime.startDownload();
            }), matchWrap(0));
            return;
        }
        actions.addView(button(testRunning ? "…" : ui("local_ai.test"), true, !busy && !testRunning, this::runTest),
                matchWrap(0));
        // Long labels such as the delete confirmation wrap, and the pair stacks when it cannot fit side by side.
        SettingsKit.ButtonRow row = kit.buttonRow();
        actions.addView(row, matchWrap(8));
        if (snapshot.phase == LocalAiRuntime.Phase.READY) {
            row.addView(button(ui("local_ai.unload"), false, true, () -> {
                clearTest();
                runtime.unload();
            }));
        }
        row.addView(button(ui(confirmRemove ? "local_ai.confirm_remove" : "local_ai.remove"), false, !busy, () -> {
            if (!confirmRemove) {
                confirmRemove = true;
                render();
                return;
            }
            confirmRemove = false;
            clearTest();
            runtime.delete(snapshot.tier);
        }));
    }

    private void runTest() {
        if (testRunning) return;
        clearTest();
        int token = testToken;
        testRunning = true;
        testText = null;
        applySettings();
        AiLyricsSettings.Snapshot snapshot = settings.snapshot();
        String target = snapshot.resolveTargetLanguage("");
        String uiLang = snapshot.uiLang;
        testLanguage = target;
        testUiLanguage = uiLang;
        testTier = settings.localAiTier();
        LocalAiModels.Tier testedTier = LocalAiModels.tier(testTier);
        testFuture = runtime.testTranslation(target, LocalAiProvider.messages(uiLang));
        testFuture.whenComplete((result, failure) ->
                main.post(() -> {
                    if (token != testToken) return;
                    AiLyricsSettings.Snapshot current = settings.snapshot();
                    if (!testTier.equals(settings.localAiTier()) || !target.equals(current.resolveTargetLanguage(""))
                            || !uiLang.equals(current.uiLang)) {
                        clearTest();
                        render();
                        return;
                    }
                    testFuture = null;
                    testRunning = false;
                    testSucceeded = failure == null;
                    if (failure != null) {
                        Log.w(TAG, "Local AI test translation failed", cause(failure));
                    }
                    testText = failure == null
                            ? "✓ " + result.sample + " → " + result.line
                                    + "\n" + LocalAiModels.format(ui("local_ai.test_total_time"), "seconds",
                                            String.format(Locale.ROOT, "%.1f", result.seconds))
                                    + "\n" + performanceText(result, testedTier)
                            : "✗ " + LocalAiProvider.userMessage(cause(failure), uiLang);
                    render();
                }));
        render();
    }

    private void clearTest() {
        testToken++;
        CompletableFuture<LocalAiRuntime.TestResult> previous = testFuture;
        testFuture = null;
        testRunning = false;
        testText = null;
        testTier = null;
        if (previous != null) previous.cancel(true);
    }

    private String performanceText(LocalAiRuntime.TestResult result, LocalAiModels.Tier testedTier) {
        LocalAiTranslator.Performance performance = result.performance;
        Double speed = performance == null ? null : performance.tokensPerSecond();
        String text = speed == null ? ui("local_ai.test_speed_unavailable")
                : LocalAiModels.format(ui("local_ai.test_speed"),
                        "speed", String.format(Locale.ROOT, "%.1f", speed),
                        "tokens", String.valueOf(performance.tokens),
                        "seconds", String.format(Locale.ROOT, "%.2f", performance.seconds))
                        + "\n" + ui("local_ai.test_speed_scope");
        int index = LocalAiModels.TIERS.indexOf(testedTier);
        if (index > 0) text += "\n" + LocalAiModels.format(ui("local_ai.test_smaller_hint"),
                "tier", ui(LocalAiModels.TIERS.get(index - 1).labelKey));
        return text;
    }

    private String statusText(LocalAiRuntime.Status snapshot) {
        switch (snapshot.phase) {
            case DOWNLOADING:
                return LocalAiModels.format(ui("local_ai.status_downloading"),
                        "percent", String.valueOf(LocalAiModels.percent(snapshot.loadedBytes, snapshot.totalBytes)),
                        "loaded", String.valueOf(LocalAiModels.megabytes(snapshot.loadedBytes)),
                        "total", String.valueOf(LocalAiModels.megabytes(snapshot.totalBytes)));
            case DOWNLOADED:
                return ui("local_ai.status_downloaded");
            case LOADING:
                return ui("local_ai.status_loading");
            case READY:
                return LocalAiModels.format(ui("local_ai.status_ready"), "device", snapshot.device);
            case ERROR:
                return LocalAiModels.format(ui("local_ai.status_error"), "error",
                        snapshot.unsupportedReason != null ? ui(snapshot.unsupportedReason)
                                : LocalAiProvider.failureText(snapshot.errorKey == null
                                        ? LocalAiModels.ERROR_TRANSLATE : snapshot.errorKey,
                                        snapshot.errorStatus, settings.snapshot().uiLang));
            default:
                return ui("local_ai.status_not_downloaded");
        }
    }

    /** The card shows what failed in words; the technical detail goes to the log once per failure. */
    private void logError(String detail) {
        if (detail != null && !detail.equals(loggedError)) {
            Log.w(TAG, "Local AI: " + detail);
        }
        loggedError = detail;
    }

    private TextView button(String label, boolean primary, boolean enabled, Runnable action) {
        TextView button = kit.button(label, primary ? SettingsKit.BUTTON_PRIMARY : SettingsKit.BUTTON_NORMAL, null);
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.5f);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private TextView text(float sizeSp, int color, Typeface typeface) {
        TextView view = new TextView(getContext());
        view.setTextColor(color);
        view.setTextSize(sizeSp);
        view.setTypeface(typeface);
        view.setIncludeFontPadding(false);
        kit.keepPhrases(view);
        return view;
    }

    private LayoutParams matchWrap(int topMarginDp) {
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(topMarginDp);
        return params;
    }

    private int dp(float value) {
        return kit.dp(value);
    }

    private String ui(String key) {
        return AppI18n.t(settings.snapshot().uiLang, key);
    }

    private static Throwable cause(Throwable failure) {
        Throwable current = failure;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
