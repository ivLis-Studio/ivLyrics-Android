package kr.ivlis.ivlyricsandroid;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Motion lyrics: the desktop kinetic-typography presentation, shown over the player background.
 *
 * <p>The presentation itself is the desktop one. assets/motion/MotionLyricsPage.html is built in
 * the ivLyrics repository (.github/scripts/build_motion_mobile.mjs) from the desktop scripts and
 * runs them unchanged in a web view. This view sends the page the song and the playback position,
 * passes on its two requests (an AI direction, the direction cache) and reports how its camera
 * turns the background. Edit the presentation there, not here.
 *
 * <p>Every WebView of the process shares one renderer (Spotify's, in the module). When it dies the
 * page is released, so Android does not kill the app, and a new page takes its place: at once while
 * the mode is shown (once per showing, so a page that keeps crashing cannot loop), otherwise when
 * the mode next opens.
 */
@SuppressLint("ViewConstructor")
final class MotionLyricsModeView extends FrameLayout {
    static final String PAGE_ASSET = "motion/MotionLyricsPage.html";
    // The page is supplied whole; the origin only gives its font requests an https page to come from.
    private static final String PAGE_ORIGIN = "https://motion.ivlyrics.app/";
    private static final String BRIDGE_NAME = "ivLyricsMotionNative";
    private static final long CONTROLS_HIDE_DELAY_MS = 3000L;
    private static final long FADE_MS = 260L;
    private static final int CLOSE_BUTTON_DP = 40;
    /** What a finger can reach beyond the drawn circle of a button, on every side. */
    private static final int BUTTON_TOUCH_DP = 4;
    /** The options and close buttons sit in the top end corner; the page keeps its small print clear of them. */
    private static final int CLOSE_BUTTON_RESERVE_DP = 100;
    private static final int BUTTON_GAP_DP = 8;
    private static final int OPTIONS_WIDTH_DP = 312;
    private static final int PANEL_COLOR = 0xF01B1B1F;
    // The viewer's comfort (the desktop app's motion intensity, screen rotation and photosensitivity-safe settings).
    private static final String PREFERENCES = "ivlyrics_motion_lyrics";
    static final String[] INTENSITIES = {"calm", "normal", "wild"};
    static final String[] ROTATIONS = {"full", "gentle", "off"};

    interface Listener {
        void onClose();

        /** Ask the AI provider; answer on the main thread with its raw text, or with an error. */
        void onDirectionRequested(String prompt, DirectionCallback callback);

        /** A direction the page accepted earlier, or an empty string. */
        String onCacheRead(String key);

        void onCacheWrite(String key, String value);

        /** How the page's camera turns the background: degrees, scale, and an offset in dp. */
        void onBackgroundFrame(float rotate, float scale, float x, float y);

        void onLog(String message);
    }

    interface DirectionCallback {
        void onAnswer(String answer, String error);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Listener listener;
    /** The page; null after its renderer died until a new page is added. */
    private WebView webView;
    /** Counts the pages: messages and answers meant for a page whose renderer died are dropped. */
    private int pageGeneration;
    /** A new page already replaced one whose renderer died during this showing. */
    private boolean pageReplacedWhileShown;
    private boolean released;
    private final TextView closeButton;
    private final TextView optionsButton;
    private final LinearLayout optionsPanel;
    private final Switch directionSwitch;
    private final TextView directionDetail;
    private final TextView redirectView;
    private final TextView intensityLabel;
    private final TextView rotationLabel;
    private final TextView[] intensityChips = new TextView[INTENSITIES.length];
    private final TextView[] rotationChips = new TextView[ROTATIONS.length];
    private final Switch safeSwitch;
    private final SharedPreferences preferences;
    private final TextView noticeView;
    private final Runnable hideControls = this::fadeControlsOut;

    private boolean pageReady;
    private String wantedSong = "";
    private String sentSong;
    private String sentOptions;
    private String songUri = "";
    private boolean songLoaded;
    /** The track the page last judged, and its verdict. */
    private String judgedUri = "";
    private boolean judgedPlayable = true;
    private long positionMs;
    private boolean playing;
    private float rate = 1f;
    private String directingText = "";
    private String failedText = "";
    private boolean preferAiDirection;
    private boolean sentAiDirection;
    private String aiDirector = "";
    private String builtInDirection = "";
    private String providerRequired = "";
    private int insetLeft;
    private int insetTop;
    private int insetRight;
    private int insetBottom;
    /** A quarter turn of the stage inside an upright window: 90 (clockwise), -90, or 0 for none. */
    private int quarterTurn;
    private boolean shown;
    private String motionIntensity;
    private String motionRotation;
    private boolean motionSafe;

    MotionLyricsModeView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setVisibility(GONE);
        setAlpha(0f);

        addPage(context);

        // Touches belong to the mode's own controls, not to the page.
        View touchLayer = new View(context);
        touchLayer.setOnClickListener(view -> onStageTapped());
        addView(touchLayer, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        noticeView = new TextView(context);
        noticeView.setTextColor(Color.argb(230, 255, 255, 255));
        noticeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        noticeView.setGravity(Gravity.CENTER);
        noticeView.setPadding(dp(16), dp(10), dp(16), dp(10));
        noticeView.setBackground(pill(Color.argb(118, 0, 0, 0)));
        noticeView.setVisibility(GONE);
        LayoutParams noticeParams = new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        noticeParams.setMargins(dp(24), 0, dp(24), 0);
        addView(noticeView, noticeParams);

        closeButton = cornerButton("\u2715", 16f);
        closeButton.setOnClickListener(view -> listener.onClose());

        preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        motionIntensity = known(preferences.getString("intensity", "normal"), INTENSITIES, "normal");
        motionRotation = known(preferences.getString("rotation", "full"), ROTATIONS, "full");
        motionSafe = preferences.getBoolean("safe", false);
        preferAiDirection = !"local".equals(preferences.getString("direction", "ai"));

        optionsButton = cornerButton("\u22EF", 18f);
        optionsButton.setOnClickListener(view -> toggleOptions());

        // The options panel turns with the stage (the Spotify module's sheet turns it a quarter), unlike a popup.
        optionsPanel = new LinearLayout(context);
        optionsPanel.setOrientation(LinearLayout.VERTICAL);
        // On a low stage these options scroll. The safe mode stands below them and always stays in sight.
        ScrollView optionsScroll = new ScrollView(context);
        LinearLayout optionsContent = new LinearLayout(context);
        optionsContent.setOrientation(LinearLayout.VERTICAL);
        optionsContent.setPadding(dp(18), dp(6), dp(18), 0);
        optionsScroll.addView(optionsContent);
        optionsPanel.addView(optionsScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        GradientDrawable panelBackground = new GradientDrawable();
        panelBackground.setColor(PANEL_COLOR);
        panelBackground.setCornerRadius(dp(22));
        optionsPanel.setBackground(panelBackground);
        optionsPanel.setVisibility(GONE);
        directionSwitch = optionSwitch(context);
        // Not a click listener: a dragged thumb turns the switch without a click.
        directionSwitch.setOnCheckedChangeListener((view, on) -> {
            // Without a provider the switch shows off, whatever is preferred.
            if (aiDirector.isEmpty() || on == preferAiDirection) return;
            preferAiDirection = on;
            preferences.edit().putString("direction", preferAiDirection ? "ai" : "local").apply();
            updateDirectionOption();
            flush();
        });
        optionsContent.addView(directionSwitch, rowParams(0));
        directionDetail = sectionLabel(context);
        optionsContent.addView(directionDetail, rowParams(0));
        redirectView = segment(context);
        setSurface(redirectView, Color.argb(38, 255, 255, 255), 14, 0, 4);
        redirectView.setOnClickListener(view -> redirect());
        SettingsKit.buttonRole(redirectView);
        optionsContent.addView(redirectView, rowParams(2));
        intensityLabel = sectionLabel(context);
        optionsContent.addView(intensityLabel, rowParams(6));
        optionsContent.addView(segments(context, intensityChips, index -> setComfort(INTENSITIES[index], motionRotation, motionSafe)), rowParams(2));
        rotationLabel = sectionLabel(context);
        optionsContent.addView(rotationLabel, rowParams(6));
        optionsContent.addView(segments(context, rotationChips, index -> setComfort(motionIntensity, ROTATIONS[index], motionSafe)), rowParams(2));
        safeSwitch = optionSwitch(context);
        safeSwitch.setOnCheckedChangeListener((view, on) -> {
            if (on != motionSafe) setComfort(motionIntensity, motionRotation, on);
        });
        // It reaches the edges of the panel, so that a touch beside it does not fall through to the stage.
        safeSwitch.setPadding(dp(18), 0, dp(18), dp(6));
        safeSwitch.setMinHeight(dp(48 + 6));
        optionsPanel.addView(safeSwitch, rowParams(0));
        addView(optionsPanel, new LayoutParams(dp(OPTIONS_WIDTH_DP), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END));
        SettingsKit.buttonRole(closeButton);
        SettingsKit.buttonRole(optionsButton, () -> optionsPanel.getVisibility() == VISIBLE);
        updateOptionStates();
        placeCloseButton();

        loadPage(context);
    }

    /** The page's web view, beneath the mode's own controls. */
    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void addPage(Context context) {
        WebView view = new WebView(context);
        view.setBackgroundColor(Color.TRANSPARENT);
        view.setHorizontalScrollBarEnabled(false);
        view.setVerticalScrollBarEnabled(false);
        view.setOverScrollMode(OVER_SCROLL_NEVER);
        view.setFocusable(false);
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setSupportZoom(false);
        // The page sets its own sizes from the screen; the system font scale must not move them.
        settings.setTextZoom(100);
        view.addJavascriptInterface(new Bridge(pageGeneration), BRIDGE_NAME);
        // The page never navigates; the client is there for its renderer's death.
        view.setWebViewClient(new PageClient());
        webView = view;
        addView(view, 0, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void loadPage(Context context) {
        String page = readPage(context);
        if (page.isEmpty()) {
            listener.onLog("motion lyrics page is missing from the assets");
        } else {
            webView.loadDataWithBaseURL(PAGE_ORIGIN, page, "text/html", "UTF-8", null);
        }
    }

    /** The renderer died: the page goes, and a new one comes now if the mode is shown and none came yet. */
    private void onPageGone(boolean crashed) {
        WebView dead = webView;
        webView = null;
        pageGeneration++;
        pageReady = false;
        sentSong = null;
        sentOptions = null;
        removeView(dead);
        dead.destroy();
        listener.onLog("motion lyrics page: renderer " + (crashed ? "crashed" : "stopped"));
        if (shown && !pageReplacedWhileShown && !released) {
            pageReplacedWhileShown = true;
            addPage(getContext());
            loadPage(getContext());
        }
    }

    void setUiText(String close, String unavailable, String directing, String failed) {
        closeButton.setContentDescription(close);
        noticeView.setText(unavailable);
        directingText = directing == null ? "" : directing;
        failedText = failed == null ? "" : failed;
        flush();
    }

    /** The options panel's text: its button, "direct again", and the comfort settings (three choices each). */
    void setOptionsText(String options, String redirect, String intensity, String[] intensities,
                        String rotation, String[] rotations, String safe) {
        optionsButton.setContentDescription(options);
        redirectView.setText(redirect);
        intensityLabel.setText(intensity);
        rotationLabel.setText(rotation);
        for (int index = 0; index < intensityChips.length && index < intensities.length; index++) {
            intensityChips[index].setText(intensities[index]);
        }
        for (int index = 0; index < rotationChips.length && index < rotations.length; index++) {
            rotationChips[index].setText(rotations[index]);
        }
        safeSwitch.setText(safe);
        updateOptionStates();
    }

    /** The options read in the direction of the app's language, as the settings do; the stage keeps the system's. */
    void setOptionsLayoutDirection(int direction) {
        optionsPanel.setLayoutDirection(direction);
    }

    void setDirectionText(String ai, String builtIn, String required) {
        directionSwitch.setText(ai);
        builtInDirection = builtIn;
        providerRequired = required;
        updateDirectionOption();
    }

    void setAiDirector(String director) {
        if (!aiDirector.equals(director)) {
            aiDirector = director;
            updateDirectionOption();
            flush();
        }
    }

    private boolean aiDirectionEnabled() {
        return preferAiDirection && !aiDirector.isEmpty();
    }

    private void updateDirectionOption() {
        boolean enabled = aiDirectionEnabled();
        directionSwitch.setChecked(enabled);
        directionSwitch.setEnabled(!aiDirector.isEmpty());
        String detail = aiDirector.isEmpty() ? providerRequired : aiDirector;
        directionDetail.setText(enabled ? detail : builtInDirection + "\n" + detail);
    }

    /**
     * The song for the page ({@link MotionLyricsSong#json}), or an empty string for none.
     * lyricsLoaded is false while the track's lyrics are still being fetched.
     */
    void setSong(String uri, String json, boolean lyricsLoaded) {
        songUri = uri == null ? "" : uri;
        songLoaded = lyricsLoaded;
        wantedSong = json == null ? "" : json;
        updateNotice();
        flush();
    }

    /** The lyric position in milliseconds (sync offsets applied); the page runs its own clock between reports. */
    void setPlayback(long positionMs, boolean playing, float rate) {
        this.positionMs = Math.max(0L, positionMs);
        this.playing = playing;
        this.rate = rate > 0f ? rate : 1f;
        flush();
    }

    /**
     * Lays the stage out as a wide screen inside a window that stays upright, for a host that
     * cannot turn its window: at 90 the top of the stage lies along the window's right edge, at
     * -90 along its left edge, and 0 fills the window as it is. The stage must be a child of a
     * FrameLayout the size of the window.
     */
    void setQuarterTurn(int degrees, int windowWidth, int windowHeight) {
        quarterTurn = degrees;
        ViewGroup.LayoutParams current = getLayoutParams();
        if (current instanceof LayoutParams) {
            LayoutParams params = (LayoutParams) current;
            int width = degrees == 0 ? ViewGroup.LayoutParams.MATCH_PARENT : windowHeight;
            int height = degrees == 0 ? ViewGroup.LayoutParams.MATCH_PARENT : windowWidth;
            if (params.width != width || params.height != height || params.gravity != Gravity.CENTER) {
                params.width = width;
                params.height = height;
                params.gravity = Gravity.CENTER;
                setLayoutParams(params);
            }
        }
        setRotation(degrees);
        placeCloseButton();
        flush();
    }

    void show(boolean animate) {
        animate().cancel();
        shown = true;
        pageReplacedWhileShown = false;
        if (webView == null && !released) {
            // The renderer died while the mode was closed.
            addPage(getContext());
            loadPage(getContext());
        }
        if (webView != null) webView.onResume();
        setVisibility(VISIBLE);
        if (animate) {
            animate().alpha(1f).setDuration(FADE_MS).start();
        } else {
            setAlpha(1f);
        }
        showControls();
        closeButton.requestFocus();
    }

    void hide(boolean animate, Runnable afterwards) {
        handler.removeCallbacks(hideControls);
        animate().cancel();
        shown = false;
        optionsPanel.setVisibility(GONE);
        // The page stops its frame loop; it follows the clock again when the mode returns.
        flush();
        Runnable finish = () -> {
            setVisibility(GONE);
            if (webView != null) webView.onPause();
            listener.onBackgroundFrame(0f, 1f, 0f, 0f);
            if (afterwards != null) {
                afterwards.run();
            }
        };
        if (animate) {
            animate().alpha(0f).setDuration(FADE_MS).withEndAction(finish).start();
        } else {
            setAlpha(0f);
            finish.run();
        }
    }

    void release() {
        released = true;
        handler.removeCallbacksAndMessages(null);
        if (webView == null) {
            return;
        }
        webView.removeJavascriptInterface(BRIDGE_NAME);
        removeView(webView);
        webView.destroy();
        webView = null;
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        int left;
        int top;
        int right;
        int bottom;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.graphics.Insets safe = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            left = safe.left;
            top = safe.top;
            right = safe.right;
            bottom = safe.bottom;
        } else {
            left = insets.getSystemWindowInsetLeft();
            top = insets.getSystemWindowInsetTop();
            right = insets.getSystemWindowInsetRight();
            bottom = insets.getSystemWindowInsetBottom();
        }
        if (left != insetLeft || top != insetTop || right != insetRight || bottom != insetBottom) {
            insetLeft = left;
            insetTop = top;
            insetRight = right;
            insetBottom = bottom;
            placeCloseButton();
            flush();
        }
        return super.onApplyWindowInsets(insets);
    }

    /** The window's insets as the stage sees them: a turned stage has the window's top at one side. */
    private int stageInsetLeft() {
        return quarterTurn > 0 ? insetTop : quarterTurn < 0 ? insetBottom : insetLeft;
    }

    private int stageInsetTop() {
        return quarterTurn > 0 ? insetRight : quarterTurn < 0 ? insetLeft : insetTop;
    }

    private int stageInsetRight() {
        return quarterTurn > 0 ? insetBottom : quarterTurn < 0 ? insetTop : insetRight;
    }

    private int stageInsetBottom() {
        return quarterTurn > 0 ? insetLeft : quarterTurn < 0 ? insetRight : insetBottom;
    }

    private void placeCloseButton() {
        LayoutParams params = (LayoutParams) closeButton.getLayoutParams();
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        params.setMargins(
                (rtl ? stageInsetLeft() : 0) + dp(16 - BUTTON_TOUCH_DP), stageInsetTop() + dp(14 - BUTTON_TOUCH_DP),
                (rtl ? 0 : stageInsetRight()) + dp(16 - BUTTON_TOUCH_DP), 0);
        closeButton.setLayoutParams(params);
        // The options button beside it, and its panel under both.
        int beside = dp(16 + CLOSE_BUTTON_DP + BUTTON_GAP_DP - BUTTON_TOUCH_DP);
        LayoutParams options = (LayoutParams) optionsButton.getLayoutParams();
        options.setMargins(
                rtl ? stageInsetLeft() + beside : 0, stageInsetTop() + dp(14 - BUTTON_TOUCH_DP),
                rtl ? 0 : stageInsetRight() + beside, 0);
        optionsButton.setLayoutParams(options);
        LayoutParams panel = (LayoutParams) optionsPanel.getLayoutParams();
        panel.setMargins(
                (rtl ? stageInsetLeft() : 0) + dp(16), stageInsetTop() + dp(14 + CLOSE_BUTTON_DP + BUTTON_GAP_DP),
                (rtl ? 0 : stageInsetRight()) + dp(16), dp(16));
        optionsPanel.setLayoutParams(panel);
    }

    /** Only once the song's lyrics have loaded and the page has turned them down. */
    private void updateNotice() {
        boolean show = songLoaded && !songUri.isEmpty() && songUri.equals(judgedUri) && !judgedPlayable;
        noticeView.setVisibility(show ? VISIBLE : GONE);
    }

    private void showControls() {
        handler.removeCallbacks(hideControls);
        for (View button : new View[]{closeButton, optionsButton}) {
            button.animate().cancel();
            button.setVisibility(VISIBLE);
            button.animate().alpha(1f).setDuration(180L).start();
        }
        handler.postDelayed(hideControls, CONTROLS_HIDE_DELAY_MS);
    }

    private void fadeControlsOut() {
        // A remote keeps its focus on the buttons, so they stay; so does an open options panel.
        if (optionsPanel.getVisibility() == VISIBLE || ((closeButton.isFocused() || optionsButton.isFocused()) && !isInTouchMode())) {
            return;
        }
        for (View button : new View[]{closeButton, optionsButton}) {
            button.animate().alpha(0f).setDuration(400L)
                    .withEndAction(() -> button.setVisibility(INVISIBLE)).start();
        }
    }

    private void setOptionsOpen(boolean open) {
        optionsPanel.setVisibility(open ? VISIBLE : GONE);
        if (open) {
            optionsPanel.bringToFront();
            redirectView.requestFocus();
        }
        showControls();
    }

    private void toggleOptions() {
        setOptionsOpen(optionsPanel.getVisibility() != VISIBLE);
    }

    /** A tap on the stage closes the options panel, or brings the buttons back. */
    private void onStageTapped() {
        if (optionsPanel.getVisibility() == VISIBLE) {
            setOptionsOpen(false);
        } else {
            showControls();
        }
    }

    /** "Direct again": a new edit of the current song (a new AI take, or another built-in one). */
    private void redirect() {
        if (pageReady) {
            run("ivLyricsMotionHost.redirect()");
        }
        setOptionsOpen(false);
    }

    private void setComfort(String intensity, String rotation, boolean safe) {
        motionIntensity = known(intensity, INTENSITIES, "normal");
        motionRotation = known(rotation, ROTATIONS, "full");
        motionSafe = safe;
        preferences.edit()
                .putString("intensity", motionIntensity)
                .putString("rotation", motionRotation)
                .putBoolean("safe", motionSafe)
                .apply();
        updateOptionStates();
        showControls();
        flush();
    }

    private void updateOptionStates() {
        for (int index = 0; index < intensityChips.length; index++) {
            mark(intensityChips[index], INTENSITIES[index].equals(motionIntensity));
        }
        for (int index = 0; index < rotationChips.length; index++) {
            mark(rotationChips[index], ROTATIONS[index].equals(motionRotation));
        }
        safeSwitch.setChecked(motionSafe);
    }

    private void mark(TextView segment, boolean selected) {
        segment.setSelected(selected);
        setSurface(segment, selected ? Color.argb(235, 255, 255, 255) : Color.TRANSPARENT, 11, 3, 6);
        segment.setTextColor(selected ? Color.rgb(16, 16, 20) : Color.argb(235, 255, 255, 255));
    }

    private TextView segment(Context context) {
        TextView segment = new TextView(context);
        segment.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        segment.setTextColor(Color.argb(235, 255, 255, 255));
        segment.setGravity(Gravity.CENTER);
        segment.setIncludeFontPadding(false);
        // As narrow as the surface of a chosen one, or the last letter of a long word takes a second line.
        segment.setPadding(dp(3), dp(10), dp(3), dp(10));
        segment.setMinHeight(dp(48));
        segment.setFocusable(true);
        segment.setClickable(true);
        return segment;
    }

    private Switch optionSwitch(Context context) {
        Switch view = new Switch(context);
        view.setShowText(false);
        view.setSwitchPadding(dp(16));
        view.setMinHeight(dp(48));
        SettingsControls.apply(view, SettingsPalette.DARK);
        view.setTextColor(Color.WHITE);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        return view;
    }

    private TextView sectionLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        label.setTextColor(Color.argb(170, 255, 255, 255));
        // The name of a model stands on the same side as the Arabic line above it.
        label.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        return label;
    }

    private interface SegmentChoice {
        void choose(int index);
    }

    /** One of a few choices, side by side on one surface at equal widths. */
    private LinearLayout segments(Context context, TextView[] segments, SegmentChoice choice) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        setSurface(row, Color.argb(38, 255, 255, 255), 14, 0, 3);
        for (int index = 0; index < segments.length; index++) {
            TextView segment = segment(context);
            int chosen = index;
            segment.setOnClickListener(view -> choice.choose(chosen));
            SettingsKit.radioRole(segment);
            row.addView(segment, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            segments[index] = segment;
        }
        return row;
    }

    /**
     * The surface of a control, drawn smaller than the control can be touched: a phone in landscape has room
     * for little more than the panel.
     */
    private void setSurface(View view, int color, int radiusDp, int insetXDp, int insetYDp) {
        int left = view.getPaddingLeft();
        int top = view.getPaddingTop();
        int right = view.getPaddingRight();
        int bottom = view.getPaddingBottom();
        view.setBackground(new InsetDrawable(rounded(color, radiusDp), dp(insetXDp), dp(insetYDp), dp(insetXDp), dp(insetYDp)));
        // The drawable brings its insets along as padding.
        view.setPadding(left, top, right, bottom);
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radiusDp));
        return shape;
    }

    private LinearLayout.LayoutParams rowParams(int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(topDp);
        return params;
    }

    private static String known(String value, String[] choices, String fallback) {
        for (String choice : choices) {
            if (choice.equals(value)) {
                return choice;
            }
        }
        return fallback;
    }

    /** Sends what changed. Options go first: the page reads them when it takes a song. */
    private void flush() {
        if (!pageReady) {
            return;
        }
        boolean aiDirection = aiDirectionEnabled();
        boolean directionChanged = sentOptions != null && sentAiDirection != aiDirection;
        String options = optionsJson();
        if (!options.equals(sentOptions)) {
            sentOptions = options;
            sentAiDirection = aiDirection;
            run("ivLyricsMotionHost.configure(" + options + ")");
        }
        if (!wantedSong.equals(sentSong)) {
            sentSong = wantedSong;
            run("ivLyricsMotionHost.setTrack(" + (wantedSong.isEmpty() ? "null" : wantedSong) + ")");
        } else if (directionChanged && !wantedSong.isEmpty()) {
            run("ivLyricsMotionHost.redirect()");
        }
        run(String.format(Locale.US, "ivLyricsMotionHost.setPlayback({position:%d,playing:%s,rate:%s})",
                positionMs, playing && shown, rate));
    }

    /** Insets reach the page in CSS pixels, which are dp. */
    private String optionsJson() {
        float density = getResources().getDisplayMetrics().density;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float reserve = CLOSE_BUTTON_RESERVE_DP;
        StringBuilder out = new StringBuilder(256);
        out.append("{\"labels\":{\"directing\":");
        MotionLyricsSong.string(out, directingText);
        out.append(",\"failed\":");
        MotionLyricsSong.string(out, failedText);
        out.append("},\"ai\":").append(aiDirectionEnabled()).append(",\"background\":true");
        out.append(",\"motion\":{\"intensity\":\"").append(motionIntensity)
                .append("\",\"rotation\":\"").append(motionRotation)
                .append("\",\"safe\":").append(motionSafe).append('}');
        out.append(",\"insets\":{");
        out.append(String.format(Locale.US, "\"top\":%.1f,\"right\":%.1f,\"bottom\":%.1f,\"left\":%.1f",
                stageInsetTop() / density,
                stageInsetRight() / density + (rtl ? 0f : reserve),
                stageInsetBottom() / density,
                stageInsetLeft() / density + (rtl ? reserve : 0f)));
        return out.append("}}").toString();
    }

    private void receive(String text) {
        JSONObject message;
        try {
            message = new JSONObject(text);
        } catch (JSONException error) {
            return;
        }
        switch (message.optString("type")) {
            case "ready":
                pageReady = true;
                sentSong = null;
                sentOptions = null;
                flush();
                break;
            case "eligible":
                judgedUri = message.optString("uri");
                judgedPlayable = message.optBoolean("value");
                updateNotice();
                break;
            case "background":
                // A frame still on its way when the mode closed must not turn the player's background.
                if (shown) {
                    listener.onBackgroundFrame(
                            (float) message.optDouble("rotate", 0d),
                            (float) message.optDouble("scale", 1d),
                            (float) message.optDouble("x", 0d),
                            (float) message.optDouble("y", 0d));
                }
                break;
            case "direct": {
                int id = message.optInt("id");
                // A WebView message can arrive after the viewer switched to built-in direction.
                if (!aiDirectionEnabled()) {
                    resolve(id, null, providerRequired);
                    break;
                }
                int generation = pageGeneration;
                listener.onDirectionRequested(message.optString("prompt"), (answer, error) -> {
                    // A page whose renderer died while the AI answered has nobody waiting for it.
                    if (generation == pageGeneration) {
                        resolve(id, answer, error);
                    }
                });
                break;
            }
            case "cacheGet":
                // The page checks for a cached AI take before looking for a provider.
                resolve(message.optInt("id"), aiDirectionEnabled() ? listener.onCacheRead(message.optString("key")) : "", null);
                break;
            case "cacheSet":
                listener.onCacheWrite(message.optString("key"), message.optString("value"));
                break;
            case "error":
                listener.onLog("motion lyrics page: " + message.optString("message"));
                break;
            default:
                break;
        }
    }

    private void resolve(int id, String value, String error) {
        StringBuilder script = new StringBuilder("ivLyricsMotionHost.resolve(").append(id);
        if (error == null) {
            script.append(",{\"ok\":true,\"value\":");
            MotionLyricsSong.string(script, value);
        } else {
            script.append(",{\"ok\":false,\"error\":");
            MotionLyricsSong.string(script, error);
        }
        run(script.append("})").toString());
    }

    private void run(String script) {
        if (webView != null) {
            webView.evaluateJavascript(script, null);
        }
    }

    private static String readPage(Context context) {
        try (InputStream input = context.getAssets().open(PAGE_ASSET);
             ByteArrayOutputStream output = new ByteArrayOutputStream(1 << 19)) {
            byte[] buffer = new byte[1 << 14];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                output.write(buffer, 0, count);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            return "";
        }
    }

    private TextView cornerButton(String symbol, float sizeDip) {
        TextView button = new TextView(getContext());
        button.setText(symbol);
        button.setTextColor(Color.argb(235, 255, 255, 255));
        button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDip);
        button.setGravity(Gravity.CENTER);
        button.setIncludeFontPadding(false);
        int beyond = dp(BUTTON_TOUCH_DP);
        button.setBackground(new InsetDrawable(pill(Color.argb(108, 0, 0, 0)), beyond, beyond, beyond, beyond));
        button.setFocusable(true);
        int size = dp(CLOSE_BUTTON_DP + 2 * BUTTON_TOUCH_DP);
        addView(button, new LayoutParams(size, size, Gravity.TOP | Gravity.END));
        return button;
    }

    private static GradientDrawable pill(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(1000f);
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** The page calls this from the web view's own thread. */
    private final class Bridge {
        private final int generation;

        Bridge(int generation) {
            this.generation = generation;
        }

        @JavascriptInterface
        public void postMessage(String message) {
            handler.post(() -> {
                if (generation == pageGeneration) {
                    receive(message);
                }
            });
        }
    }

    private final class PageClient extends WebViewClient {
        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            // Handled, so the app (Spotify, in the module) keeps running.
            if (view == webView) {
                onPageGone(detail != null && detail.didCrash());
            }
            return true;
        }
    }
}
