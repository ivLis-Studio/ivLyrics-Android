package kr.ivlis.ivlyricsandroid;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.RippleDrawable;
import android.icu.text.DisplayContext;
import android.icu.text.LocaleDisplayNames;
import android.icu.util.ULocale;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ReplacementSpan;
import android.util.Rational;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.DecelerateInterpolator;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BaseLyricsActivity extends Activity implements
        NowPlayingService.Listener,
        LyricsRepository.Callback,
        LyricsRepository.ManualLrclibCallback,
        AiLyricsRepository.Callback,
        FuriganaRepository.Callback,
        YouTubeBackgroundRepository.Callback {
    public static final String EXTRA_OPEN_LYRICS_PAGE = "kr.ivlis.ivlyricsandroid.OPEN_LYRICS_PAGE";
    private static final String EXTRA_DEBUG_LYRICS_LOADING_PROVIDER =
            "kr.ivlis.ivlyricsandroid.DEBUG_LYRICS_LOADING_PROVIDER";
    private static final int MAX_LOG_LINES = 180;
    private static final long PREVIEW_INTERLUDE_MIN_DURATION_MS = 500L;
    private static final long PREVIEW_TRAILING_INTERLUDE_DELAY_MS = 3_500L;
    private static final long EMPTY_LYRICS_PREVIEW_VISIBLE_MS = 3_000L;
    private static final String SETTINGS_TAB_GENERAL = "general";
    private static final String SETTINGS_TAB_LYRICS = "lyrics";
    private static final String SETTINGS_TAB_PROVIDERS = "providers";
    private static final String SETTINGS_TAB_APPEARANCE = "appearance";
    private static final String SETTINGS_TAB_PLAYER = "player";
    private static final String SETTINGS_TAB_AI = "ai";
    private static final String SETTINGS_TAB_SYSTEM = "system";
    private static final String SETTINGS_TAB_CURRENT_TRACK = "current_track";
    private static final String SETTINGS_TAB_VINYL = "vinyl";
    private static final String SETTINGS_ROUTE_HOME = "home";
    /** Pages of one provider, opened from the two provider lists. */
    private static final String SETTINGS_ROUTE_LYRICS_PROVIDER = "providers.item";
    private static final String SETTINGS_ROUTE_AI_PROVIDER = "ai.item";
    /** The menus in the order they are listed; also the order of search results. */
    private static final String[] SETTINGS_MENUS = {SETTINGS_TAB_CURRENT_TRACK, SETTINGS_TAB_GENERAL,
            SETTINGS_TAB_PROVIDERS, SETTINGS_TAB_AI, SETTINGS_TAB_APPEARANCE, SETTINGS_TAB_LYRICS,
            SETTINGS_TAB_PLAYER, SETTINGS_TAB_VINYL, SETTINGS_TAB_SYSTEM};
    /** How long the settings must stand still before a page is built ahead. */
    private static final long SETTINGS_QUIET_MS = 320L;
    private static final String SETTINGS_UI_PREFS = "settings_ui";
    private static final String KEY_SETTINGS_THEME = "theme";
    /** Setup left for lyrics search: Spotify is optional in the standalone app. */
    private static final String KEY_SPOTIFY_SETUP_SKIPPED = "spotify_setup_skipped";
    private static final String KEY_SETTINGS_PREVIEW_PREFIX = "preview_open_";
    /** Typography follows its main-screen / lyrics-page switch in the preview. */
    private static final int SETTINGS_PREVIEW_TYPOGRAPHY = 100;
    private static final String LYRICS_POPUP_TAB_LANGUAGE = "language";
    private static final String LYRICS_POPUP_TAB_SYNC = "sync";
    private static final String LYRICS_POPUP_TAB_VIDEO = "video";
    private static final String LYRICS_POPUP_TAB_BACKGROUND = "background";
    private static final String LYRICS_POPUP_TAB_LRCLIB = "lrclib";
    private static final String CREATOR_PROFILE_ENDPOINT = "https://lyrics.api.ivl.is/user/creator-profile";
    private static final String PRIVACY_POLICY_URL = "https://github.com/ivLis-Studio/ivLyrics-Android/blob/main/PRIVACY.md";
    private static final String SYNC_DATA_SPOTIFY_ORIGIN = "https://xpui.app.spotify.com";
    private static final String SYNC_DATA_SPOTIFY_REFERER = "https://xpui.app.spotify.com/";
    private static final String UI_HINTS_PREFS = "ui_hints";
    private static final String RESEARCH_PREFS = "research_preferences";
    private static final String UPDATE_PREFS = "app_updates";
    private static final String KEY_LYRICS_META_MENU_TIP_SHOWN = "lyrics_meta_menu_tip_shown";
    private static final String KEY_RESEARCH_TOKEN_CONSENT_V1 = "token_consent_v1";
    private static final String KEY_LAST_AUTO_UPDATE_CHECK_MS = "last_auto_update_check_ms";
    private static final long AUTO_UPDATE_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L;
    private static final String SPOTIFY_DASHBOARD_URL = "https://developer.spotify.com/dashboard";
    private static final int ONBOARDING_STEP_COUNT = 3;
    /** Dense enough to read over the lyrics that scroll under it. */
    private static final int LOADING_PILL_COLOR = 0xD92A2C34;
    private static final int LYRICS_PAGE_TOP_PADDING_EXPANDED_DP = 46;
    private static final int LYRICS_PAGE_TOP_PADDING_COMPACT_DP = 22;
    private static final int LYRICS_PAGE_TOP_PADDING_SHRINK_DISTANCE_DP = 120;
    private static final int LYRICS_PIP_ASPECT_WIDTH = 16;
    private static final int LYRICS_PIP_ASPECT_HEIGHT = 9;
    private static final int LYRICS_PIP_STAGE_WIDTH_DP = 640;
    private static final int LYRICS_PIP_STAGE_HEIGHT_DP = 360;
    private static final int LYRICS_PIP_STAGE_SQUARE_DP = 480;
    private static final float PIP_PINCH_TRIGGER_SCALE = 0.72f;
    private static final int PIP_PINCH_TRIGGER_DISTANCE_DP = 56;
    private static final long REMOTE_SEEK_STEP_MS = 5_000L;
    private static final long REMOTE_SEEK_LARGE_STEP_MS = 30_000L;
    private static final long PENDING_SEEK_HOLD_MS = 2_500L;
    private static final long PENDING_SEEK_ACK_TOLERANCE_MS = 2_500L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable emptyLyricsPreviewClearRunnable = this::clearExpiredEmptyLyricsPreview;
    private final List<String> logLines = new ArrayList<>();
    private final Map<String, View> speakerColorSwatches = new LinkedHashMap<>();
    private final Rect mainPageRevealClip = new Rect();
    // Set while the resting lyrics page hides this player page entirely (see coverMainPage).
    private View coveredMainPage;
    private final ExecutorService seekExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService updateExecutor = Executors.newSingleThreadExecutor();
    // Waits up to ten minutes for the user to finish logging in, which must not hold up an update.
    private final ExecutorService pollinationsAuthExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService aiModelExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService creatorPrivacyExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService researchMediaExecutor = Executors.newFixedThreadPool(2);
    private final PollinationsAuthClient pollinationsAuthClient = new PollinationsAuthClient();
    private AudioManager audioManager;
    private AudioDeviceCallback audioDeviceCallback;
    private LyricsRepository lyricsRepository;
    private AiLyricsRepository aiLyricsRepository;
    private FuriganaRepository furiganaRepository;
    private YouTubeBackgroundRepository youtubeBackgroundRepository;
    private CreatorSupportRepository creatorSupportRepository;
    private UpdateChecker updateChecker;
    private AiLyricsSettings aiLyricsSettings;
    private LyricsProviderSettings lyricsProviderSettings;
    private CreatorPrivacyRepository creatorPrivacyRepository;
    private CloudSettingsRepository cloudSettingsRepository;

    private LyricsView lyricsView;
    private LyricsView landscapeLyricsView;
    private LyricsView pictureInPictureLyricsView;
    private PlayerProgressView playerProgressView;
    private PlayerBackgroundView backgroundView;
    private PlayerBackgroundView pictureInPictureBackgroundView;
    private YouTubeBackgroundView youtubeBackgroundView;
    private FrameLayout rootView;
    private FrameLayout mainPage;
    private FrameLayout lyricsPage;
    private LinearLayout landscapeContentRow;
    private LinearLayout landscapePlayerPane;
    private FrameLayout landscapeLyricsPane;
    private FrameLayout inAppBrowserPage;
    private FrameLayout inAppBrowserSheet;
    private int inAppBrowserTopInsetPx;
    private FrameLayout inAppBrowserLoadingView;
    private FrameLayout inAppBrowserHandleTouchTarget;
    private View inAppBrowserHandleView;
    private FrameLayout settingsPanel;
    private FrameLayout pictureInPicturePage;
    private VinylPlayerModeView vinylPlayerModeView;
    /** Kept across content rebuilds: the page it holds takes a moment to load. */
    private MotionLyricsModeView motionLyricsModeView;
    private ScaledPictureInPictureFrameLayout pictureInPictureStage;
    private FrameLayout spotifySetupPanel;
    private ScrollView spotifySetupScrollView;
    private ImageView artworkView;
    private ImageView lyricsArtworkView;
    private ImageView pictureInPictureArtworkView;
    private TextView titleView;
    private TextView artistView;
    private TextView lyricsTitleView;
    private TextView lyricsArtistView;
    private TextView lyricsContributorView;
    private ProviderAttributionView lyricsProviderAttributionView;
    private ProviderAttributionView landscapeLyricsProviderAttributionView;
    private TextView pictureInPictureTitleView;
    private TextView pictureInPictureArtistView;
    private AccessibleWebView inAppBrowserWebView;
    private MainLyricPreviewView lyricPreviewView;
    private TextView sourceView;
    private TextView statusView;
    private TextView debugProgressView;
    private TextView elapsedView;
    private TextView remainingView;
    private TextView overlayPermissionButton;
    private TextView spotifyDetectionPermissionButton;
    private TextView logView;
    private TextView aiSettingsStatusView;
    private View aiLanguageLink;
    private SettingsKit.ValueRow aiResearchRow;
    private TextView pollinationsAuthStatusView;
    private TextView pollinationsAuthCodeView;
    private TextView pollinationsAuthConnectButton;
    private TextView pollinationsAuthDisconnectButton;
    private TextView pollinationsAuthOpenButton;
    private TextView pollinationsAuthTestButton;
    private TextView selectedLanguageRuleView;
    private TextView globalSyncOffsetValueView;
    private TextView globalSyncOffsetDescriptionView;
    private TextView lyricsSyncOffsetValueView;
    private TextView lyricsSyncOffsetDescriptionView;
    private TextView bluetoothSyncOffsetValueView;
    private TextView bluetoothSyncOffsetDescriptionView;
    private TextView videoSyncOffsetValueView;
    private TextView videoSyncOffsetDescriptionView;
    private TextView videoTimingShareButton;
    private boolean videoTimingShareInFlight;
    private TextView lyricsLanguageButton;
    private TextView permissionButton;
    private PopupWindow lyricsMetaTipPopup;
    private PopupWindow lyricsMetaMenuPopup;
    private ScrollView lyricsMetaMenuScrollView;
    private ResearchSheet researchSheet;
    private SettingsSheet researchTokenConsentDialog;
    private SettingsSheet firstLanguagePromptDialog;
    /** What research has found so far for {@link #currentTmiRequestKey}, also while its sheet is closed. */
    private AiLyricsRepository.TmiInfo currentTmiInfo;
    private boolean tmiRequestInFlight;
    private TransportButtonView playPauseButton;
    private View landscapeControlsContainer;
    private ImageButton landscapeMenuButton;
    private LinearLayout debugPanel;
    private LinearLayout lyricsLanguageSettingsPanel;
    /** The track panel the current-track settings menu holds; a rebuilt lyrics page brings a new one. */
    private LinearLayout settingsTrackPanel;
    /** What the page can turn into, at the head of the track panel: PiP, LP mode and motion lyrics. */
    private LinearLayout playerModeRow;
    private View pipModeTile;
    private View vinylModeTile;
    private View motionModeTile;
    private LinearLayout lyricsPopupTabButtonsContainer;
    private LinearLayout lyricsLanguageSettingsContent;
    private LinearLayout lyricsSyncSettingsContent;
    private LinearLayout videoSyncSettingsContent;
    private LinearLayout lyricsBackgroundSettingsContent;
    private LinearLayout lyricsManualSearchContent;
    private LinearLayout lyricsManualSearchResultsContainer;
    private SettingsKit.ValueRow trackLyricsProviderRow;
    private LinearLayout lyricsSupplementLoadingIndicator;
    private LinearLayout landscapeLyricsSupplementLoadingIndicator;
    private LinearLayout lyricsPageContent;
    private LinearLayout lyricPreviewContainer;
    private LinearLayout landscapeHeroContainer;
    private LinearLayout landscapeMetaContainer;
    private LinearLayout providerDetailsContainer;
    private View providerBaseUrlGroup, providerModelGroup, providerAdvancedGroup;
    private LocalAiSettingsView localAiSettingsView;
    private EditText settingsSearchInput;
    private LinearLayout settingsSearchResults;
    private View lyricsBackgroundShade;
    private SettingsProviderList aiProviderList;
    private SettingsProviderList lyricsProviderList;
    private SettingsProviderList openAIConnectionList;
    private EditText lrclibPlaybackEndpointInput;
    private Runnable pendingLrclibEndpointSave;
    private View pollinationsAuthGroup;
    private SettingsKit.ValueRow uiLanguageSelectButton;
    private SettingsKit.ValueRow outputLanguageSelectButton;
    private SettingsKit.ValueRow sourceLanguageSelectButton;
    private ScrollView settingsScrollView;
    // The settings screen (home list → menus, search, theme, live preview).
    private SettingsKit settingsKit;
    /** The colours the track panel was built with: the settings page's, or the popup's over the lyrics. */
    private SettingsKit trackPanelKit;
    /** The dark colours of the popup while the settings are light or have not been opened. */
    private SettingsKit songMenuKit;
    private String settingsRoute = SETTINGS_ROUTE_HOME;
    private TextView currentTrackSettingsSummary;
    /** Settings are fading out; a rebuild that lands meanwhile must not bring them back. */
    private boolean settingsPanelClosing;
    private long settingsPageSettledAt;
    private final Map<String, Integer> settingsScrollMemory = new HashMap<>();
    private final Map<String, LinearLayout> settingsMenuPages = new LinkedHashMap<>();
    private final Map<String, List<String>> settingsMenuSections = new LinkedHashMap<>();
    private final List<SettingsSection> settingsSections = new ArrayList<>();
    private final List<SettingsSearchEntry> settingsSearchEntries = new ArrayList<>();
    private final List<SettingsConditionalRow> settingsConditionalRows = new ArrayList<>();
    private String settingsBuildingMenu = "";
    private String settingsBuildingSection = "";
    private LinearLayout settingsShell;
    private FrameLayout settingsPageHost;
    private int settingsPageMargin;
    private int settingsPageBottomInset;
    private long settingsTouchedAtMs;
    private final Runnable settingsPrebuild = this::prebuildNextSettingsPage;
    private LinearLayout settingsHomePage;
    private LinearLayout settingsHomeMenus;
    private ImageView settingsHomeArtwork;
    private TextView settingsHomeTrack;
    private final Map<String, TextView> settingsHomeSummaries = new HashMap<>();
    private ImageButton settingsNavBackButton;
    private ImageButton settingsThemeButton;
    private ImageButton settingsSearchClearButton;
    private TextView settingsNavTitle;
    private View settingsNavDivider;
    private FrameLayout settingsPreviewHost;
    private ImageButton settingsPreviewToggle;
    private Button settingsPreviewClosed;
    private SettingsPreviewView settingsPreviewView;
    private final List<SettingsPreviewView> settingsSectionPreviews = new ArrayList<>();
    private boolean settingsPreviewInline;
    private SettingsKit.ValueRow pronunciationNotationRow;
    private SettingsKit.Choice lyricsAlignmentChoice;
    private SettingsKit.Choice karaokeDisplayGranularityChoice;
    private SettingsKit.ValueRow karaokeMotionStyleRow;
    private SettingsKit.Choice pipOrientationChoice;
    private SettingsKit.Choice pipLyricsAlignmentChoice;
    private SettingsKit.Choice backgroundModeChoice;
    private SettingsKit.Choice videoFallbackChoice;
    private SettingsKit.Choice videoAspectChoice;
    private SettingsKit.ValueRow titleTapRow;
    private SettingsKit.Choice vinylTonearmStyleChoice;
    private SettingsKit.Choice vinylTonearmFinishChoice;
    private SettingsKit.ValueRow culturalAnnotationFontRow;
    private SettingsKit.ValueRow culturalAnnotationVinylFontRow;
    private SettingsKit.Choice culturalAnnotationColumnChoice;
    private SettingsKit.Choice typographyGroupChoice;
    private SettingsKit.Range temperatureRange;
    private final List<CheckBox> previewItemChips = new ArrayList<>();
    private final Map<String, SettingsKit.Range> typographySizeRanges = new HashMap<>();
    private final Map<String, SettingsKit.Choice> typographyWeightChoices = new HashMap<>();
    private final Map<String, TextView> typographyValueViews = new HashMap<>();
    /** Each item's row holds its header and the controls that open under it. */
    private final Map<String, LinearLayout> typographyRows = new HashMap<>();
    private LinearLayout typographyMainList;
    private LinearLayout typographyLyricsList;
    private View culturalAnnotationStandardColumn;
    private View culturalAnnotationVinylColumn;
    private View backgroundSolidModeVisual;
    private TextView lyricsLookupChain;
    private TextView aiTranslationOwnerView;
    private TextView aiPronunciationOwnerView;
    private String settingsLyricsProviderId = "";
    private String settingsAiProviderId = "";
    private LinearLayout settingsLyricsProviderBody;
    private LinearLayout settingsAiProviderBody;
    private Switch videoEdgeToEdgeSwitch;
    private Switch landscapeShowOriginalSwitch;
    private Switch landscapeShowArtworkSwitch;
    private Switch showLyricsNotFoundSwitch;
    private ScrollView logScrollView;
    private Switch languageTranslationSwitch;
    private Switch languagePronunciationSwitch;
    private Switch metadataTranslationSwitch;
    private Switch japaneseFuriganaSwitch;
    private Switch culturalAnnotationsSwitch;
    private Switch autoInstrumentalBreakSwitch;
    private Switch interludeLabelsSwitch;
    private Switch syncedLyricsKaraokeSwitch;
    private Switch karaokeBounceSwitch;
    private Switch pronunciationFillSwitch;
    private Switch syncedPronunciationSwitch;
    private Switch preferSyncDataProviderSwitch;
    private Switch preferLyricsTypeFirstSwitch;
    private Switch useSyncCreatorSpeakerColorsSwitch;
    private Switch landscapeAutoHideControlsSwitch;
    private Switch landscapeCenterNoLyricsSwitch;
    private Switch keepScreenOnSwitch;
    private Switch playerCardBackgroundSwitch;
    private Switch pipShowArtworkSwitch;
    private Switch backgroundNoiseSwitch;
    private Switch backgroundReduceMotionSwitch;
    private Switch backgroundArtworkFixedSwitch;
    private Switch albumArtOpenLpSwitch;
    private Switch vinylAnimationsSwitch;
    private Switch vinylTrackChangesSwitch;
    private Switch vinylSimplifiedTitleSwitch;
    private SeekBar vinylRotationSpeedSeekBar;
    private Switch vinylCenterRotationSwitch;
    private Switch vinylLyricsSwitch;
    private Switch lyricsTrackBackgroundOverrideSwitch;
    private Switch lyricsBackgroundNoiseSwitch;
    private Switch lyricsBackgroundReduceMotionSwitch;
    private Switch creatorProfilePrivacySwitch;
    private SeekBar backgroundBrightnessSeekBar;
    private SeekBar backgroundBlurSeekBar;
    private SeekBar backgroundVideoScaleSeekBar;
    private SeekBar pipLyricsSizeSeekBar;
    private SeekBar vinylAlbumSizeSeekBar;
    private SeekBar vinylRecordSizeSeekBar;
    private SeekBar vinylTonearmSizeSeekBar;
    private SeekBar lyricsBackgroundBrightnessSeekBar;
    private SeekBar lyricsBackgroundBlurSeekBar;
    private SeekBar lyricsBackgroundVideoScaleSeekBar;
    private SeekBar culturalAnnotationFontSizeSeekBar;
    private SeekBar culturalAnnotationFontWeightSeekBar;
    private SeekBar culturalAnnotationOpacitySeekBar;
    private SeekBar culturalAnnotationVinylFontSizeSeekBar;
    private SeekBar culturalAnnotationVinylFontWeightSeekBar;
    private SeekBar culturalAnnotationVinylOpacitySeekBar;
    private LinearLayout lyricsBackgroundDetails;
    private SettingsKit.Choice lyricsBackgroundModeChoice;
    private EditText apiKeysInput;
    private EditText modelInput;
    private TextView aiModelPickerButton;
    private int aiModelRequestId;
    private LinearLayout openAIConnectionsContainer;
    private EditText baseUrlInput;
    private EditText maxTokensInput;
    private EditText temperatureInput;
    private TextView backgroundSolidColorValueView;
    private TextView lyricsBackgroundSolidColorValueView;
    private View backgroundSolidColorSwatch;
    private View lyricsBackgroundSolidColorSwatch;
    private View backgroundSolidColorGroup;
    private View backgroundVideoScaleGroup;
    private View lyricsBackgroundSolidColorGroup;
    private View lyricsBackgroundVideoScaleGroup;
    private EditText spotifyClientIdInput;
    private EditText spotifyClientSecretInput;
    private EditText spotifySetupClientIdInput;
    private EditText spotifySetupClientSecretInput;
    private EditText lyricsManualSearchTitleInput;
    private EditText lyricsManualSearchArtistInput;
    private TextView spotifySetupStatusView;
    private TextView lyricsManualSearchStatusView;
    private TextView culturalAnnotationRegenerateButton;
    private TextView lyricsRegenerateButton;
    private TextView updateStatusView;
    private TextView creatorPrivacyStatusView;
    private TextView creatorPrivacyAccountButton;
    private TextView creatorPrivacyRefreshButton;
    private TextView cloudSettingsStatusView;
    private TextView cloudSettingsRefreshButton;
    private TextView cloudSettingsUploadButton;
    private TextView cloudSettingsApplyButton;
    private TextView cloudSettingsDeleteButton;
    private TextView onboardingStepLabel;
    private ImageButton onboardingBackButton;
    private TextView onboardingBrand;
    private TextView onboardingNextButton;
    private SettingsKit.ValueRow onboardingUiLanguageSelectButton;
    private TextView onboardingPermissionStatusView;
    private TextView onboardingPermissionHint;
    private LinearLayout onboardingBody;
    private SettingsKit onboardingKit;
    private View[] onboardingProgress;
    private FrameLayout onboardingGreetingView;
    private TextView onboardingGreetingEnglish;
    private TextView onboardingGreetingKorean;
    private WelcomeGreetingRotation onboardingGreetingRotation;
    private boolean onboardingResumed;
    private AccessibilityManager onboardingAccessibilityManager;
    private final AccessibilityManager.AccessibilityStateChangeListener onboardingAccessibilityListener =
            enabled -> updateOnboardingGreetingActivity();
    private final AccessibilityManager.TouchExplorationStateChangeListener onboardingTouchExplorationListener =
            enabled -> {
                updateOnboardingGreetingActivity();
                applyLandscapeControlsAutoHideSetting();
            };
    private final ContentObserver onboardingMotionObserver = new ContentObserver(handler) {
        @Override public void onChange(boolean selfChange) { onMotionPreferencesChanged(); }
    };

    private void onMotionPreferencesChanged() {
        updateOnboardingGreetingActivity();
        if (lyricsView != null) lyricsView.invalidate();
        if (landscapeLyricsView != null) landscapeLyricsView.invalidate();
        if (pictureInPictureLyricsView != null) pictureInPictureLyricsView.invalidate();
        if (lyricPreviewView != null) lyricPreviewView.invalidate();
        if (vinylPlayerModeView != null) vinylPlayerModeView.lyricView().invalidate();
        requestPlaybackFrame();
    }
    private Runnable onboardingAnimatorScaleCleanup;

    @android.annotation.TargetApi(33)
    private static final class OnboardingAnimatorScaleObserver {
        static Runnable register(Handler mainHandler, Runnable onChanged) {
            ValueAnimator.DurationScaleChangeListener listener = scale -> mainHandler.post(onChanged);
            ValueAnimator.registerDurationScaleChangeListener(listener);
            return () -> {
                ValueAnimator.unregisterDurationScaleChangeListener(listener);
                mainHandler.removeCallbacks(onChanged);
            };
        }
    }

    private final SpotifyDjLyricsTimeline spotifyDjLyricsTimeline = new SpotifyDjLyricsTimeline();
    private TrackSnapshot currentTrack;
    private static final int IMPORT_LYRICS_REQUEST = 4871;
    private String localLyricsImportKey;
    private long localLyricsImportDuration;
    private Runnable localLyricsChangeCleanup;
    private final java.util.Set<String> pendingLocalLyricsRefreshes = new java.util.HashSet<>();
    private LyricsResult currentLyricsResult = LyricsResult.empty("");
    private LyricsResult currentBaseLyricsResult = LyricsResult.empty("");
    private LyricsResult currentFuriganaResult;
    private List<CulturalAnnotation> currentCulturalAnnotations = Collections.emptyList();
    private String currentCulturalAnnotationRequestKey = "";
    private YouTubeBackgroundRepository.VideoInfo currentYouTubeBackgroundInfo;
    private boolean currentYouTubeBackgroundLoading;
    private String currentFuriganaKey = "";
    private String currentLyricsKey = "";
    private LinearLayout lyricsSearchEntryCard;
    private boolean lyricsSearchEntryVisible;
    private SettingsSheet lyricsSearchDialog;
    private boolean embeddedInitialLyricsConsumed;
    /** The card of the player is looking up the lyrics of this song, and this page waits for its answer. */
    private boolean awaitingCardLyrics;
    // lrc.red word timing generated for the displayed lyrics. The line-timed base it replaced
    // stays the identity of supplement requests started before the timing arrived.
    private boolean lyricsWordSyncLoading;
    private boolean lyricsWordSyncFailed;
    // Pronunciation-first: AI unit timing for the displayed pronunciation.
    private PronunciationFirstButton pronunciationFirstButton;
    private Map<String, List<String>> pronunciationTimedParts = Collections.emptyMap();
    private String pronunciationTimedSignature = "";
    private String pronunciationTimingRequestKey = "";
    private String pronunciationTimingRequestSignature = "";
    private LyricsResult pronunciationSignatureSource;
    private LyricsResult pronunciationFillSource;
    private Map<String, List<String>> pronunciationFillTimed;
    private PronunciationFirst.Fill pronunciationFill = PronunciationFirst.Fill.NONE;
    private String pronunciationSignature = "";
    private boolean pronunciationSyncLoading;
    private boolean pronunciationSyncFailed;
    private final Runnable hidePronunciationSyncFailure = () -> {
        pronunciationSyncFailed = false;
        refreshWordSyncIndicator();
    };
    private final Runnable requestPronunciationTimingRunnable = this::requestPronunciationTiming;
    private LyricsResult timingUpgradeSourceBase;
    private final Runnable hideWordSyncFailure = () -> {
        lyricsWordSyncFailed = false;
        refreshWordSyncIndicator();
    };
    private final Map<String, CreatorSupportRepository.Presentation> creatorSupportPresentations = new HashMap<>();
    private String creatorSupportInFlightKey = "";
    private String creatorSupportResolvedKey = "";
    private long creatorSupportGeneration;
    private long aiSupplementGeneration;
    private long aiMetadataGeneration;
    private String currentTmiRequestKey = "";
    private String emptyLyricsPreviewKey = "";
    private List<LyricsLine> cachedPreviewRowsLines = Collections.emptyList();
    private AiLyricsSettings.Snapshot cachedPreviewRowsSettings;
    private String cachedPreviewRowsSourceLang = "";
    private int cachedPreviewRowsItems = -1;
    private boolean cachedPreviewRowsGenerating;
    private List<MainLyricPreviewView.PreviewLine> cachedPreviewRows = Collections.emptyList();
    private String currentArtworkKey = "";
    private long youtubeBackgroundRequestGeneration;
    private String currentYouTubeBackgroundRequestKey = "";
    private String currentResolvedIsrc = "";
    private String currentResolvedSpotifyTrackId = "";
    private Bitmap currentArtworkBitmap;
    private boolean currentArtworkFromSpotify;
    private String translatedTrackTitle = "";
    private String translatedTrackArtist = "";
    private boolean lyricsPageVisible;
    private boolean inAppBrowserVisible;
    private String inAppBrowserInitialUrl = "";
    private long lastBackPressElapsedMs;
    private float pageDragStartX;
    private float pageDragStartY;
    private float pageDragStartTranslationY;
    private boolean pageDragging;
    // The standalone page's own open, close or settle slide is running. Each slide is numbered,
    // so only the latest one's end action can mark the page as no longer sliding.
    private boolean lyricsPageSliding;
    private int lyricsPageSlide;
    // The current page touch began while that slide ran, so it did not stop it.
    private boolean pageSlideTouch;
    // That touch became a drag before the slide ended and carries the page from where it was.
    private boolean pageSlideCarried;
    // The same for the in-app browser sheet: its own open, close or settle slide is running,
    // the current touch on its handle or content began during it, and whether it carries it.
    private boolean inAppBrowserSliding;
    private int inAppBrowserSlide;
    private boolean inAppBrowserSlideTouch;
    private boolean inAppBrowserSlideCarried;
    // The running close ended a Discord login, which cannot resume, so no touch takes it over.
    private boolean inAppBrowserCloseEndedLogin;
    private float mainMetaTouchStartX;
    private float mainMetaTouchStartY;
    private int lyricsPageCornerRadiusDp = -1;
    private int lyricsPageContentTopPaddingPx = -1;
    private ValueAnimator lyricsPageContentPaddingAnimator;
    private ValueAnimator inAppBrowserSkeletonAnimator;
    private final List<View> inAppBrowserSkeletonPulseViews = new ArrayList<>();
    private VelocityTracker pageVelocityTracker;
    private float artworkSwipeStartX;
    private float artworkSwipeStartY;
    private boolean artworkSwipeDragging;
    private VelocityTracker artworkVelocityTracker;
    private long lastProgressUiUpdateMs;
    private long playbackFrameTimeNanos;
    private long emptyLyricsPreviewShownAtMs;
    private long pendingSeekPositionMs = -1L;
    private long pendingSeekUptimeMs;
    private long lastSeekCommandUptimeMs;
    private long lastSeekCommandPositionMs = -1L;
    private String detectedLyricsSourceLang = "en";
    private String selectedRuleSourceLang = "auto";
    private String currentBluetoothAudioDeviceKey = "";
    private String currentBluetoothAudioDeviceName = "";
    private String activeLyricsPopupTab = LYRICS_POPUP_TAB_LANGUAGE;
    private int currentGlobalSyncOffsetMs;
    private int currentTrackSyncOffsetMs;
    private int currentBluetoothLyricsOffsetMs;
    private int currentVideoSyncOffsetMs;
    private long currentSpotifyDjLyricsOffsetMs;
    /**
     * Singing along reads slightly ahead of the voice: while pronunciation-first is shown, the
     * lyric clock runs this much earlier. It is not a sync offset and never appears with them.
     */
    static final long PRONUNCIATION_FIRST_LEAD_MS = 200L;
    /** Lead of the lyrics on the views, refreshed with them in {@link #setLyricsResultOnViews}. */
    private long pronunciationLeadMs;
    private boolean lyricsLanguageSettingsVisible;
    private ViewGroup lyricsLanguageSettingsOriginalParent;
    private ViewGroup.LayoutParams lyricsLanguageSettingsOriginalLayoutParams;
    private int lyricsLanguageSettingsOriginalIndex = -1;
    private int lyricsMetaMenuPopupWidthPx;
    private int lyricsMetaMenuPopupTopPx;
    private boolean suppressLanguageRuleEvents;
    private boolean suppressSettingsEvents;
    private boolean aiLyricsGenerating;
    private boolean lyricsLookupInFlight;
    private String lyricsLoadingProviderName = "";
    private boolean lyricsSupplementPronunciationLoading;
    private boolean lyricsSupplementTranslationLoading;
    private AiLyricsRepository.TranslationRows lyricsTranslationRows = AiLyricsRepository.TranslationRows.ALL;
    private String pronunciationLoadingProviderName = "";
    private String translationLoadingProviderName = "";
    private boolean lyricsSupplementFuriganaLoading;
    private boolean lyricsCulturalAnnotationsLoading;
    private boolean metadataTranslationLoading;
    private boolean spotifyCredentialsValidationInFlight;
    private volatile boolean pollinationsAuthInFlight;
    private boolean updateCheckInFlight;
    private boolean updateDownloadInFlight;
    private boolean creatorPrivacyRequestInFlight;
    private boolean creatorPrivacyLoginInProgress;
    private boolean creatorPrivacyLoaded;
    private boolean creatorProfilePrivate;
    private boolean cloudSettingsRequestInFlight;
    private boolean cloudSettingsLoaded;
    private CloudSettingsRepository.CloudRecord cloudSettingsRecord = CloudSettingsRepository.CloudRecord.empty();
    private String cloudSettingsStatusOverride = "";
    private boolean automaticUpdateCheckStarted;
    private boolean spotifySetupRequired;
    private boolean manualLrclibSearchInFlight;
    private boolean pictureInPictureUiActive;
    private boolean pictureInPictureActionsInitialized;
    private boolean pictureInPictureActionsPlaying;
    private boolean lyricsPageVisibleBeforePictureInPicture;
    private boolean youtubeBackgroundAttachedToPictureInPicture;
    private boolean pictureInPicturePinchTracking;
    private boolean pictureInPicturePinchTriggered;
    private boolean vinylModeVisible;
    private boolean motionModeVisible;
    /** What the activity asked for before motion lyrics held a phone in landscape. */
    private int orientationBeforeMotionMode = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    /** The lyrics page was open when motion lyrics took over, so closing the mode returns to it. */
    private boolean lyricsPageOpenBeforeMotionMode;
    /**
     * A quarter turn (90 or -90 degrees) of the motion stage and the background inside a window
     * that stays upright, or 0. The Spotify module's sheet cannot turn its window.
     */
    private int motionStageTurn;
    /** The camera frame the motion page last reported for the background. */
    private float motionCameraRotate;
    private float motionCameraScale = 1f;
    private float motionCameraX;
    private float motionCameraY;
    private android.view.OrientationEventListener motionStageDirection;
    private android.graphics.drawable.Drawable rootBackgroundBeforeMotionStageTurn;
    private final View.OnLayoutChangeListener motionStageRootLayout =
            (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                if (motionStageTurn != 0 && (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)) {
                    layoutMotionStageTurn();
                }
            };
    /** The lyrics and track last sent to the motion lyrics page. */
    private LyricsResult motionSongLyrics;
    private String motionSongKey = "";
    /**
     * The artwork the motion page's accent was last sampled from (up to 324 pixel reads), held weakly
     * so a closed mode keeps no old artwork alive.
     */
    private java.lang.ref.WeakReference<Bitmap> motionAccentArtwork = new java.lang.ref.WeakReference<>(null);
    private int motionAccent;
    /** The page runs its own clock between these reports. */
    private static final long MOTION_LYRICS_SYNC_MS = 250L;
    private final Runnable motionLyricsTick = new Runnable() {
        @Override
        public void run() {
            syncMotionLyricsMode();
            if (motionModeVisible) {
                handler.postDelayed(this, MOTION_LYRICS_SYNC_MS);
            }
        }
    };
    private float pictureInPicturePinchStartDistance;
    private int onboardingStep = -1;
    // Unsaved credentials belong to the flow, not to the views rebuilt on back/theme/rotation.
    private String onboardingClientIdDraft;
    private String onboardingClientSecretDraft;
    private String onboardingValidationStatus;
    private SettingsSheet spotifyGuideSheet;
    /** The page that led to the one of the playing song; Back returns there. */
    private String settingsTrackOpener = SETTINGS_ROUTE_HOME;
    private String pollinationsAuthVerificationUrl = "";
    private String pollinationsAuthUserCode = "";
    private boolean landscapeControlsVisible = true;
    private boolean consumeLandscapeRevealGesture;
    private boolean pendingOpenLyricsPageFromIntent;
    private boolean restoringLyricsPage;
    private boolean lyricsMetaLongPressTriggered;
    private Runnable lyricsMetaLongPressRunnable;
    private Runnable pendingLyricsProviderReload;
    private boolean artworkLongPressTriggered;
    private Runnable artworkLongPressRunnable;
    private UpdateChecker.UpdateInfo pendingUpdateInfo;
    private final Runnable landscapeControlsAutoHideRunnable = () -> setLandscapeControlsVisible(false, true);

    private boolean playbackClockActive;
    private boolean playbackFramePosted;
    private final Runnable idlePlaybackTick = this::requestPlaybackFrame;
    private final Choreographer.FrameCallback ticker = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            playbackFramePosted = false;
            if (!playbackClockActive) return;
            updatePlaybackUi(frameTimeNanos);
            if (!playbackClockActive) return;
            if (playbackNeedsFrames()) requestPlaybackFrame();
            else handler.postDelayed(idlePlaybackTick, 500L);
        }
    };

    private boolean playbackNeedsFrames() {
        return (currentTrack != null && currentTrack.playing) || pendingSeekPositionMs >= 0L
                || (lyricPreviewView != null && lyricPreviewView.isShown() && lyricPreviewView.needsHostFrames())
                || (vinylPlayerModeView != null && vinylModeVisible
                    && vinylPlayerModeView.lyricView().isShown() && vinylPlayerModeView.lyricView().needsHostFrames());
    }

    private void requestPlaybackFrame() {
        if (!playbackClockActive) return;
        handler.removeCallbacks(idlePlaybackTick);
        if (playbackFramePosted) return;
        playbackFramePosted = true;
        Choreographer.getInstance().postFrameCallback(ticker);
    }

    private void startPlaybackClock() {
        stopPlaybackClock();
        playbackClockActive = true;
        lastProgressUiUpdateMs = 0L;
        requestPlaybackFrame();
    }

    private void stopPlaybackClock() {
        playbackClockActive = false;
        playbackFramePosted = false;
        handler.removeCallbacks(idlePlaybackTick);
        Choreographer.getInstance().removeFrameCallback(ticker);
    }

    private LyricsActivityHost lyricsActivityHost;
    private boolean hostLyricsDragging;
    private boolean hostDragHandlePressed;

    /** Apps may supply a host window transition without coupling the shared UI to that host. */
    protected LyricsActivityHost createLyricsActivityHost(View root) {
        return null;
    }

    /** Optional host-owned control beside the lyrics attribution. */
    protected View createLyricsFooterAccessory() {
        return null;
    }

    /** Pass only the public track identity across the host boundary. */
    protected void onLyricsHostTrackChanged(String trackUri) {}

    @Override
    public void finish() {
        onboardingResumed = false;
        if (onboardingGreetingRotation != null) onboardingGreetingRotation.setActive(false);
        if (lyricsActivityHost != null && !isFinishing()) {
            lyricsActivityHost.close(this::finishHostedLyricsImmediately);
        } else {
            super.finish();
        }
    }

    @SuppressWarnings("deprecation")
    private void finishHostedLyricsImmediately() {
        super.finish();
        overridePendingTransition(0, 0);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle savedInstanceState) {
        IvLyricsBridge.initialize(this);
        setTheme(R.style.AppTheme);
        super.onCreate(savedInstanceState);
        LyricsWordSegmenter.initialize(getApplicationContext());
        aiLyricsSettings = new AiLyricsSettings(this);
        if (savedInstanceState != null) {
            localLyricsImportKey = savedInstanceState.getString("local_lyrics.import_key");
            localLyricsImportDuration = savedInstanceState.getLong("local_lyrics.import_duration");
            onboardingStep = savedInstanceState.getInt("first_use.step", -1);
            onboardingClientIdDraft = savedInstanceState.getString("first_use.client_id");
            onboardingClientSecretDraft = savedInstanceState.getString("first_use.client_secret");
        }
        onboardingGreetingRotation = new WelcomeGreetingRotation(
                savedInstanceState == null ? "ko".equals(aiLyricsSettings.snapshot().uiLang)
                        : savedInstanceState.getBoolean("first_use.greeting_ko", "ko".equals(aiLyricsSettings.snapshot().uiLang)),
                savedInstanceState != null && savedInstanceState.getBoolean("first_use.language_interacted"),
                new WelcomeGreetingRotation.Scheduler() {
                    @Override public void postDelayed(Runnable callback, long delayMs) { handler.postDelayed(callback, delayMs); }
                    @Override public void removeCallbacks(Runnable callback) { handler.removeCallbacks(callback); }
                }, this::renderOnboardingGreeting);
        onboardingAccessibilityManager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        if (onboardingAccessibilityManager != null) {
            onboardingAccessibilityManager.addAccessibilityStateChangeListener(onboardingAccessibilityListener);
            onboardingAccessibilityManager.addTouchExplorationStateChangeListener(onboardingTouchExplorationListener);
        }
        getContentResolver().registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false, onboardingMotionObserver);
        if (Build.VERSION.SDK_INT >= 33) {
            // Settings can notify before ValueAnimator updates its cached scale. Observe
            // that update too, so re-enabling motion resumes a still-untouched welcome.
            onboardingAnimatorScaleCleanup = OnboardingAnimatorScaleObserver.register(handler, this::onMotionPreferencesChanged);
        }
        // Spoken-feedback services can change while another accessibility service is already
        // enabled, without an accessibility-enabled or touch-exploration state transition.
        getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                false, onboardingMotionObserver);
        currentGlobalSyncOffsetMs = aiLyricsSettings.globalSyncOffsetMs();
        lyricsProviderSettings = new LyricsProviderSettings(this);
        creatorPrivacyRepository = new CreatorPrivacyRepository(this);
        cloudSettingsRepository = new CloudSettingsRepository(
                this,
                creatorPrivacyRepository,
                aiLyricsSettings,
                lyricsProviderSettings
        );
        creatorSupportRepository = new CreatorSupportRepository(this);
        aiLyricsRepository = new AiLyricsRepository(this);
        furiganaRepository = new FuriganaRepository(this);
        lyricsRepository = new LyricsRepository(this);
        observeLocalLyricsChanges();
        youtubeBackgroundRepository = new YouTubeBackgroundRepository(this);
        // Google Play installs update through Google Play, never from GitHub APKs.
        if (!IvLyricsBridge.isEmbedded(this) && !DistributionChannel.isGooglePlay(this)) {
            updateChecker = new UpdateChecker(this);
        }
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        registerAudioDeviceCallback();
        Window window = getWindow();
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.rgb(17, 18, 22));
        setContentView(buildContentView());
        lyricsActivityHost = createLyricsActivityHost(rootView);
        applySystemBarsForOrientation();
        AiLyricsSettings.Snapshot settingsSnapshot = aiLyricsSettings.snapshot();
        applyKeepScreenOnSetting(settingsSnapshot);
        applyBackgroundSettings(settingsSnapshot);
        applyTypographySettings(settingsSnapshot);
        applySpeakerColorSettings(settingsSnapshot);
        applyLyricsTextAlignmentSetting(settingsSnapshot);
        refreshBluetoothAudioDeviceOffsetState(false);
        updateSpotifySetupGate(false);
        handleLaunchIntent(getIntent());
        if (savedInstanceState != null) restorePages(savedInstanceState);
        requestDefaultRemoteFocus(false);
    }

    /** What the last instance left behind for this one, which nothing else tells it. */
    private void restorePages(Bundle state) {
        if (state.containsKey("motion_lyrics.orientation")) {
            // The system keeps the orientation motion lyrics held, and the mode does not reopen.
            requestOrientationQuietly(state.getInt("motion_lyrics.orientation"));
        }
        restoreSettingsPage(state);
        if (IvLyricsBridge.isEmbedded(this)) return;
        boolean lyricsPageOpen = state.getBoolean("lyrics_page.open");
        if (isPictureInPictureUiActive()) {
            // No mode change is reported to an instance that starts in the window.
            pendingOpenLyricsPageFromIntent = false;
            lyricsPageVisibleBeforePictureInPicture = lyricsPageOpen;
            setPictureInPictureUiVisible(true);
            return;
        }
        // The launch intent still tells how the first instance opened.
        pendingOpenLyricsPageFromIntent = restoringLyricsPage = lyricsPageOpen;
        // Behind motion lyrics the page waits for an upright window, as when the mode closes.
        lyricsPageOpenBeforeMotionMode = lyricsPageOpen && isLandscapeLayout();
    }

    private void observeLocalLyricsChanges() {
        stopObservingLocalLyricsChanges();
        localLyricsChangeCleanup = new LocalLyricsStore(this).observe(this::onLocalLyricsChanged);
    }

    void onLocalLyricsChanged(String key) {
        if (key == null) return;
        synchronized (pendingLocalLyricsRefreshes) {
            if (!pendingLocalLyricsRefreshes.add(key)) return;
        }
        handler.post(() -> {
            synchronized (pendingLocalLyricsRefreshes) {
                pendingLocalLyricsRefreshes.remove(key);
            }
            if (isFinishing() || isDestroyed() || lyricsRepository == null || currentTrack == null
                    || !currentTrack.stableKey().equals(key)) return;
            lyricsRepository.invalidateProviderSelection();
            reloadCurrentLyricsFromSettings();
        });
    }

    private void stopObservingLocalLyricsChanges() {
        if (localLyricsChangeCleanup != null) {
            localLyricsChangeCleanup.run();
            localLyricsChangeCleanup = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putString("local_lyrics.import_key", localLyricsImportKey);
        outState.putLong("local_lyrics.import_duration", localLyricsImportDuration);
        rememberSpotifySetupDraft();
        outState.putInt("first_use.step", onboardingStep);
        outState.putString("first_use.client_id", onboardingClientIdDraft);
        outState.putString("first_use.client_secret", onboardingClientSecretDraft);
        outState.putBoolean("first_use.greeting_ko", onboardingGreetingRotation.isKorean());
        outState.putBoolean("first_use.language_interacted", onboardingGreetingRotation.hasLanguageInteraction());
        if (motionStageTurn != 0 || (motionModeVisible && !IvLyricsBridge.isEmbedded(this))) {
            outState.putInt("motion_lyrics.orientation", orientationBeforeMotionMode);
        }
        outState.putBoolean("lyrics_page.open", isPictureInPictureUiActive()
                ? lyricsPageVisibleBeforePictureInPicture : lyricsPageVisible || lyricsPageOpenBeforeMotionMode);
        saveSettingsPage(outState);
        super.onSaveInstanceState(outState);
    }

    private void saveSettingsPage(Bundle outState) {
        if (!isSettingsPanelVisible() || settingsPanelClosing) return;
        rememberSettingsScroll();
        Integer scroll = settingsScrollMemory.get(settingsRoute);
        outState.putString("settings.route", settingsRoute);
        outState.putInt("settings.scroll", scroll == null ? 0 : scroll);
        outState.putString("settings.lyrics_provider", settingsLyricsProviderId);
        outState.putString("settings.ai_provider", settingsAiProviderId);
    }

    /** Brings open settings back on the same page, for example after the theme or the font size has changed. */
    private void restoreSettingsPage(Bundle state) {
        String route = state.getString("settings.route");
        if (route == null || !isSetupFinished() || isPictureInPictureUiActive()) return;
        settingsLyricsProviderId = state.getString("settings.lyrics_provider", "");
        settingsAiProviderId = state.getString("settings.ai_provider", "");
        settingsScrollMemory.put(route, state.getInt("settings.scroll"));
        settingsRoute = route;
        showSettingsPanel(true, false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent);
        // The shortcut asks for the lyrics. Settings that are open would stay in front of them.
        if (pendingOpenLyricsPageFromIntent && isSettingsPanelVisible()) showSettingsPanel(false);
        consumeOpenLyricsPageRequest();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (youtubeBackgroundView != null) youtubeBackgroundView.setPageStopped(false);
        // The screen going off stops such a page, and it can show again without a resume.
        if (usesLivePlayback() && showsWhilePaused()) {
            SpotifyShortcutOverlayController.setIvLyricsForeground(this, true);
            NowPlayingService.register(this);
            NowPlayingService.requestRefresh(this);
            startPlaybackClock();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (motionModeVisible) {
            handler.removeCallbacks(motionLyricsTick);
            handler.post(motionLyricsTick);
            watchMotionStageDirection(motionStageTurn != 0);
        }
        onboardingResumed = true;
        updateOnboardingGreetingActivity();
        if (!usesLivePlayback()) return;
        if (IvLyricsBridge.isEmbedded(this)) IvLyricsBridge.setLyricsPageForeground(this, true);
        if (!IvLyricsBridge.isEmbedded(this)) SpotifyShortcutOverlayController.setIvLyricsForeground(this, true);
        NowPlayingService.register(this);
        updatePermissionState();
        NowPlayingService.requestRefresh(this);
        refreshBluetoothAudioDeviceOffsetState(false);
        onNowPlayingChanged(NowPlayingService.getLatestSnapshot());
        applyDebugLyricsLoadingState(getIntent());
        updateSpotifySetupGate(false);
        updateOnboardingPermissionState();
        applySystemBarsForOrientation();
        applyKeepScreenOnSetting(aiLyricsSettings.snapshot());
        applyLandscapeControlsAutoHideSetting();
        startPlaybackClock();
        consumeOpenLyricsPageRequest();
        if (!isPictureInPictureUiActive()) {
            setPictureInPictureUiVisible(false);
        }
        maybeStartAutomaticUpdateCheck();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        updateOnboardingGreetingActivity();
        if (hasFocus) {
            applySystemBarsForOrientation();
            applyLandscapeControlsAutoHideSetting();
        }
    }

    private void registerAudioDeviceCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || audioManager == null || audioDeviceCallback != null) {
            return;
        }
        audioDeviceCallback = new AudioDeviceCallback() {
            @Override
            public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
                refreshBluetoothAudioDeviceOffsetState(true);
            }

            @Override
            public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
                refreshBluetoothAudioDeviceOffsetState(true);
            }
        };
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, handler);
    }

    private void unregisterAudioDeviceCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || audioManager == null || audioDeviceCallback == null) {
            return;
        }
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback);
        audioDeviceCallback = null;
    }

    private void refreshBluetoothAudioDeviceOffsetState(boolean deviceChanged) {
        BluetoothAudioDevice device = currentBluetoothAudioDevice();
        String nextKey = device == null ? "" : device.key;
        String nextName = device == null ? "" : device.name;
        boolean changed = !nextKey.equals(currentBluetoothAudioDeviceKey);
        currentBluetoothAudioDeviceKey = nextKey;
        currentBluetoothAudioDeviceName = nextName;
        currentBluetoothLyricsOffsetMs = nextKey.isEmpty() || aiLyricsSettings == null
                ? 0
                : aiLyricsSettings.bluetoothSyncOffsetMs(nextKey);
        updateLyricsSyncSettingsUi();
        if (changed || deviceChanged) {
            if (changed && deviceChanged) {
                appendLog(nextKey.isEmpty()
                        ? "bluetooth audio offset: no bluetooth output detected"
                        : "bluetooth audio offset: device=\"" + nextName + "\" / offset=" + formatSignedMs(currentBluetoothLyricsOffsetMs));
            }
            updateLyricsOffsetSensitiveViews();
        }
    }

    private BluetoothAudioDevice currentBluetoothAudioDevice() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || audioManager == null) {
            return null;
        }
        AudioDeviceInfo[] devices;
        try {
            devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        } catch (Exception ignored) {
            return null;
        }
        BluetoothAudioDevice fallback = null;
        for (AudioDeviceInfo device : devices) {
            if (device == null || !device.isSink() || !isBluetoothAudioDevice(device)) {
                continue;
            }
            BluetoothAudioDevice candidate = bluetoothAudioDevice(device);
            if (fallback == null) {
                fallback = candidate;
            }
            if (device.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                    || isBleSpeakerDevice(device)
                    || isBleHeadsetDevice(device)) {
                return candidate;
            }
        }
        return fallback;
    }

    private BluetoothAudioDevice bluetoothAudioDevice(AudioDeviceInfo device) {
        String name = "";
        CharSequence productName = device.getProductName();
        if (productName != null) {
            name = productName.toString().trim();
        }
        // Saved offsets are keyed by the English type label; only the name shown is localized.
        String keyLabel = name.isEmpty() ? bluetoothAudioDeviceTypeLabel(device.getType()) : name;
        String shownName = name.isEmpty() ? bluetoothAudioDeviceTypeName(device.getType()) : name;
        String keyName = keyLabel.isEmpty() ? "id:" + device.getId() : keyLabel.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return new BluetoothAudioDevice(
                "type:" + device.getType() + "|name:" + keyName,
                shownName.isEmpty() ? ui("bluetooth_sync.unknown_device") : shownName
        );
    }

    private boolean isBluetoothAudioDevice(AudioDeviceInfo device) {
        int type = device.getType();
        return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                || isBleHeadsetDevice(device)
                || isBleSpeakerDevice(device)
                || isHearingAidDevice(device);
    }

    private boolean isBleHeadsetDevice(AudioDeviceInfo device) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && device.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET;
    }

    private boolean isBleSpeakerDevice(AudioDeviceInfo device) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && device.getType() == AudioDeviceInfo.TYPE_BLE_SPEAKER;
    }

    private boolean isHearingAidDevice(AudioDeviceInfo device) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                && device.getType() == AudioDeviceInfo.TYPE_HEARING_AID;
    }

    private String bluetoothAudioDeviceTypeLabel(int type) {
        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) {
            return "Bluetooth A2DP";
        }
        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
            return "Bluetooth SCO";
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET) {
            return "BLE headset";
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_SPEAKER) {
            return "BLE speaker";
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && type == AudioDeviceInfo.TYPE_HEARING_AID) {
            return "Hearing aid";
        }
        return ui("bluetooth_sync.unknown_device");
    }

    /** The type of a device without a product name, as shown in the UI language. */
    private String bluetoothAudioDeviceTypeName(int type) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET) {
            return ui("bluetooth_sync.device_ble_headset");
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_SPEAKER) {
            return ui("bluetooth_sync.device_ble_speaker");
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && type == AudioDeviceInfo.TYPE_HEARING_AID) {
            return ui("bluetooth_sync.device_hearing_aid");
        }
        // "Bluetooth A2DP" and "Bluetooth SCO" are profile names and read the same in every language.
        return bluetoothAudioDeviceTypeLabel(type);
    }

    private static final class BluetoothAudioDevice {
        final String key;
        final String name;

        BluetoothAudioDevice(String key, String name) {
            this.key = key == null ? "" : key.trim();
            this.name = name == null ? "" : name.trim();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (isPictureInPictureUiActive()) {
            updatePictureInPictureUiFromCurrentState();
            updatePictureInPictureParamsIfNeeded();
            return;
        }
        if (youtubeBackgroundView != null) {
            youtubeBackgroundView.suppressHardSyncFor(900L);
        }
        cancelLyricsMetaLongPress();
        dismissLyricsMetaMenuPopup();
        rebuildContentViewAfterConfigurationChange();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        // Dispatch first so a touch on the hidden control only reveals it, like the vocal control.
        boolean handled = dispatchLyricsTouchEvent(event);
        if (pronunciationFirstButton != null && event != null) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE
                    || action == MotionEvent.ACTION_UP) {
                pronunciationFirstButton.revealTemporarily();
            }
        }
        return handled;
    }

    private boolean dispatchLyricsTouchEvent(MotionEvent event) {
        // First-use controls own their gestures even where hidden player controls overlap.
        if (vinylModeVisible || (spotifySetupPanel != null && spotifySetupPanel.getVisibility() == View.VISIBLE)) {
            return super.dispatchTouchEvent(event);
        }
        if (motionModeVisible) {
            return super.dispatchTouchEvent(event);
        }
        if (handlePictureInPicturePinch(event)) {
            return true;
        }
        boolean shouldConsumeReveal = handleLandscapeControlTouch(event);
        if (shouldConsumeReveal) {
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private boolean handlePictureInPicturePinch(MotionEvent event) {
        if (IvLyricsBridge.isEmbedded(this) || event == null || isPictureInPictureUiActive()) {
            resetPictureInPicturePinch();
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_POINTER_DOWN:
                if (event.getPointerCount() >= 2 && canEnterPictureInPictureFromGesture()) {
                    pictureInPicturePinchTracking = true;
                    pictureInPicturePinchTriggered = false;
                    pictureInPicturePinchStartDistance = pointerDistance(event);
                    cancelLyricsMetaLongPress();
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!pictureInPicturePinchTracking || pictureInPicturePinchTriggered || event.getPointerCount() < 2) {
                    return false;
                }
                float distance = pointerDistance(event);
                float startDistance = Math.max(1f, pictureInPicturePinchStartDistance);
                float distanceDelta = startDistance - distance;
                boolean scaleMatched = distance / startDistance <= PIP_PINCH_TRIGGER_SCALE;
                boolean distanceMatched = distanceDelta >= dp(PIP_PINCH_TRIGGER_DISTANCE_DP);
                if (scaleMatched && distanceMatched) {
                    pictureInPicturePinchTriggered = true;
                    prepareTouchStateForPictureInPictureGesture();
                    if (rootView != null) {
                        rootView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    }
                    enterLyricsPictureInPicture();
                    return true;
                }
                return false;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                boolean consume = pictureInPicturePinchTriggered;
                resetPictureInPicturePinch();
                return consume;
            default:
                return false;
        }
    }

    private boolean canEnterPictureInPictureFromGesture() {
        return supportsLyricsPictureInPicture() && !isSpotifySetupPanelVisible();
    }

    private float pointerDistance(MotionEvent event) {
        if (event == null || event.getPointerCount() < 2) {
            return 0f;
        }
        float dx = event.getX(0) - event.getX(1);
        float dy = event.getY(0) - event.getY(1);
        return (float) Math.hypot(dx, dy);
    }

    private void resetPictureInPicturePinch() {
        pictureInPicturePinchTracking = false;
        pictureInPicturePinchTriggered = false;
        pictureInPicturePinchStartDistance = 0f;
    }

    private void prepareTouchStateForPictureInPictureGesture() {
        cancelLyricsMetaLongPress();
        cancelArtworkLongPress();
        pageDragging = false;
        artworkSwipeDragging = false;
        recyclePageVelocityTracker();
        recycleArtworkVelocityTracker();
        if (artworkView != null) {
            settleArtworkSwipe(artworkView);
        }
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(motionLyricsTick);
        watchMotionStageDirection(false);
        if (pendingLrclibEndpointSave != null) {
            handler.removeCallbacks(pendingLrclibEndpointSave);
            pendingLrclibEndpointSave.run();
        }
        onboardingResumed = false;
        updateOnboardingGreetingActivity();
        if (IvLyricsBridge.isEmbedded(this)) IvLyricsBridge.setLyricsPageForeground(this, false);
        if (usesLivePlayback()) NowPlayingService.requestRefresh(this);
        if (!showsWhilePaused()) stopFollowingPlayback();
        super.onPause();
    }

    /**
     * Picture-in-picture is paused but shows, and before Android 10 so does the window of a split
     * screen that is not in use. The page then follows playback until onStop.
     */
    private boolean showsWhilePaused() {
        return isPictureInPictureUiActive() || (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && !IvLyricsBridge.isEmbedded(this) && isInMultiWindowMode());
    }

    /** Closing picture-in-picture only stops the page; nothing it does for playback may outlive its window. */
    @Override
    protected void onStop() {
        stopFollowingPlayback();
        if (youtubeBackgroundView != null) youtubeBackgroundView.setPageStopped(true);
        super.onStop();
    }

    private void stopFollowingPlayback() {
        if (!IvLyricsBridge.isEmbedded(this)) SpotifyShortcutOverlayController.setIvLyricsForeground(this, false);
        NowPlayingService.unregister(this);
        stopPlaybackClock();
        handler.removeCallbacks(landscapeControlsAutoHideRunnable);
        cancelLyricsMetaLongPress();
        cancelArtworkLongPress();
        dismissLyricsMetaMenuPopup();
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (IvLyricsBridge.isEmbedded(this)) return;
        pictureInPictureUiActive = isInPictureInPictureMode;
        setPictureInPictureUiVisible(isInPictureInPictureMode);
        if (isInPictureInPictureMode) {
            pictureInPictureActionsInitialized = false;
            NowPlayingService.register(this);
            NowPlayingService.requestRefresh(this);
            updatePictureInPictureActionsIfNeeded(currentTrack != null && currentTrack.playing);
            startPlaybackClock();
            return;
        }
        pictureInPictureActionsInitialized = false;
        if (lyricsPageVisibleBeforePictureInPicture && !isLandscapeLayout()) {
            handler.postDelayed(() -> showLyricsPage(true), 80L);
        }
        lyricsPageVisibleBeforePictureInPicture = false;
        applySystemBarsForOrientation();
        applyLandscapeControlsAutoHideSetting();
        requestDefaultRemoteFocus(false);
    }

    @Override
    protected void onDestroy() {
        stopObservingLocalLyricsChanges();
        onboardingResumed = false;
        if (onboardingGreetingRotation != null) onboardingGreetingRotation.setActive(false);
        if (onboardingAnimatorScaleCleanup != null) {
            onboardingAnimatorScaleCleanup.run();
            onboardingAnimatorScaleCleanup = null;
        }
        getContentResolver().unregisterContentObserver(onboardingMotionObserver);
        if (onboardingAccessibilityManager != null) {
            onboardingAccessibilityManager.removeAccessibilityStateChangeListener(onboardingAccessibilityListener);
            onboardingAccessibilityManager.removeTouchExplorationStateChangeListener(onboardingTouchExplorationListener);
        }
        stopPlaybackClock();
        handler.removeCallbacks(motionLyricsTick);
        watchMotionStageDirection(false);
        if (motionLyricsModeView != null) {
            motionLyricsModeView.release();
            motionLyricsModeView = null;
        }
        if (firstLanguagePromptDialog != null) {
            firstLanguagePromptDialog.setOnDismissListener(null);
            firstLanguagePromptDialog.dismiss();
            firstLanguagePromptDialog = null;
        }
        SettingsSheet.dismissAll(this);
        if (lyricsActivityHost != null) lyricsActivityHost.destroy();
        pictureInPictureUiActive = false;
        pictureInPictureActionsInitialized = false;
        if (!IvLyricsBridge.isEmbedded(this)) SpotifyShortcutOverlayController.setIvLyricsForeground(this, false);
        NowPlayingService.unregister(this);
        handler.removeCallbacksAndMessages(null);
        dismissLyricsMetaTip();
        dismissLyricsMetaMenuPopup();
        dismissResearchTokenConsentDialog();
        dismissResearchSheet();
        cancelArtworkLongPress();
        if (pendingLyricsProviderReload != null) {
            handler.removeCallbacks(pendingLyricsProviderReload);
            pendingLyricsProviderReload = null;
        }
        if (lyricsRepository != null) {
            lyricsRepository.shutdown();
        }
        if (aiLyricsRepository != null) {
            aiLyricsRepository.shutdown();
        }
        if (furiganaRepository != null) {
            furiganaRepository.shutdown();
        }
        if (aiLyricsSettings != null) {
            aiLyricsSettings.shutdown();
        }
        if (youtubeBackgroundRepository != null) {
            youtubeBackgroundRepository.shutdown();
        }
        if (updateChecker != null) {
            updateChecker.shutdown();
        }
        if (creatorSupportRepository != null) {
            creatorSupportRepository.shutdown();
        }
        unregisterAudioDeviceCallback();
        destroyInAppBrowserWebView();
        destroyYouTubeBackgroundView();
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.release();
        }
        seekExecutor.shutdownNow();
        updateExecutor.shutdownNow();
        pollinationsAuthExecutor.shutdownNow();
        aiModelExecutor.shutdownNow();
        creatorPrivacyExecutor.shutdownNow();
        researchMediaExecutor.shutdownNow();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (isInAppBrowserVisible()) {
            lastBackPressElapsedMs = 0L;
            showInAppBrowser(false);
            return;
        }
        if (researchTokenConsentDialog != null && researchTokenConsentDialog.isShowing()) {
            lastBackPressElapsedMs = 0L;
            dismissResearchTokenConsentDialog();
            return;
        }
        if (researchSheet != null) {
            lastBackPressElapsedMs = 0L;
            dismissResearchSheet();
            return;
        }
        if (motionModeVisible) {
            lastBackPressElapsedMs = 0L;
            showMotionLyricsMode(false);
            return;
        }
        if (vinylModeVisible) {
            lastBackPressElapsedMs = 0L;
            showVinylMode(false);
            return;
        }
        if (isLyricsMetaMenuPopupVisible()) {
            lastBackPressElapsedMs = 0L;
            dismissLyricsMetaMenuPopup();
            return;
        }
        if (isSpotifySetupPanelVisible()) {
            lastBackPressElapsedMs = 0L;
            if (onboardingStep > 0) {
                showOnboardingStep(onboardingStep - 1);
                return;
            }
            Toast.makeText(this, ui("toast.setup_required"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (isSettingsPanelVisible()) {
            // Back walks up inside settings (menu → list → closed), like the navigation bar's back button.
            if (!handleSettingsBack()) {
                showSettingsPanel(false);
            }
            lastBackPressElapsedMs = 0L;
            return;
        }
        if (isDebugPanelVisible()) {
            toggleDebugPanel();
            lastBackPressElapsedMs = 0L;
            return;
        }
        if (lyricsPageVisible) {
            showLyricsPage(false);
            lastBackPressElapsedMs = 0L;
            return;
        }

        if (IvLyricsBridge.isEmbedded(this)) {
            finish();
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastBackPressElapsedMs <= 1800L) {
            super.onBackPressed();
            return;
        }
        lastBackPressElapsedMs = now;
        Toast.makeText(this, ui("toast.back_exit"), Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event != null && handleRemoteKeyBeforeDefault(event)) {
            return true;
        }
        boolean handled = super.dispatchKeyEvent(event);
        if (handled) {
            return true;
        }
        return event != null && handleRemoteKeyFallback(event);
    }

    private boolean handleRemoteKeyBeforeDefault(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) {
            return false;
        }
        int keyCode = event.getKeyCode();
        boolean textInputFocused = isTextInputFocused();
        if (keyCode == KeyEvent.KEYCODE_ESCAPE || (keyCode == KeyEvent.KEYCODE_DEL && !textInputFocused)) {
            onBackPressed();
            return true;
        }
        if (textInputFocused) {
            return false;
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                runTransportCommand(() -> NowPlayingService.togglePlayback());
                return true;
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                runTransportCommand(() -> NowPlayingService.skipToNext());
                return true;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                runTransportCommand(() -> NowPlayingService.skipToPrevious());
                return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                seekPlayerBy(-remoteSeekStep(event));
                return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                seekPlayerBy(remoteSeekStep(event));
                return true;
            case KeyEvent.KEYCODE_MENU:
                showSettingsPanel(!isSettingsPanelVisible());
                return true;
            default:
                return false;
        }
    }

    private boolean handleRemoteKeyFallback(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN || isTextInputFocused()) {
            return false;
        }
        int keyCode = event.getKeyCode();
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_PAGE_DOWN:
                return routeRemoteKeyToLyrics(event);
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (getCurrentFocus() == null && playerProgressView != null && playerProgressView.isShown()) {
                    playerProgressView.requestFocus();
                    return playerProgressView.dispatchKeyEvent(event);
                }
                return false;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                return activateRemoteDefaultAction();
            case KeyEvent.KEYCODE_SPACE:
                runTransportCommand(() -> NowPlayingService.togglePlayback());
                return true;
            default:
                return false;
        }
    }

    private boolean routeRemoteKeyToLyrics(KeyEvent event) {
        if (isInAppBrowserVisible()
                || isLyricsMetaMenuPopupVisible()
                || isSpotifySetupPanelVisible()
                || isSettingsPanelVisible()) {
            return false;
        }
        LyricsView target = activeLyricsViewForRemoteKeys();
        if (target == null || !target.isShown()) {
            return false;
        }
        target.requestFocus();
        return target.dispatchKeyEvent(event);
    }

    private LyricsView activeLyricsViewForRemoteKeys() {
        if (isLandscapeLayout()) {
            return landscapeLyricsView;
        }
        return lyricsPageVisible ? lyricsView : null;
    }

    private boolean activateRemoteDefaultAction() {
        View focused = getCurrentFocus();
        if (focused != null && focused.isShown() && focused.isClickable()) {
            focused.performClick();
            return true;
        }
        if (isLyricsMetaMenuPopupVisible()
                || isInAppBrowserVisible()
                || isSpotifySetupPanelVisible()
                || isSettingsPanelVisible()) {
            requestDefaultRemoteFocus(true);
            return false;
        }
        LyricsView target = activeLyricsViewForRemoteKeys();
        if (target != null && target.isShown()) {
            target.requestFocus();
            return target.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER));
        }
        if (playPauseButton != null && playPauseButton.isShown()) {
            playPauseButton.requestFocus();
            playPauseButton.performClick();
            return true;
        }
        return false;
    }

    private boolean isTextInputFocused() {
        return getCurrentFocus() instanceof EditText;
    }

    private long remoteSeekStep(KeyEvent event) {
        return event != null && event.isShiftPressed() ? REMOTE_SEEK_LARGE_STEP_MS : REMOTE_SEEK_STEP_MS;
    }

    private void seekPlayerBy(long deltaMs) {
        TrackSnapshot snapshot = currentTrack != null ? currentTrack : NowPlayingService.getLatestSnapshot();
        if (snapshot == null || snapshot.durationMs <= 0L) {
            return;
        }
        long current = currentPlaybackPosition(snapshot);
        seekPlayerToPosition(Math.max(0L, Math.min(snapshot.durationMs, current + deltaMs)));
    }

    private void requestDefaultRemoteFocus(boolean force) {
        isolateCoveredPages();
        handler.post(() -> {
            View current = getCurrentFocus();
            if (!force && current != null && current.isShown()) {
                return;
            }
            View target = defaultRemoteFocusTarget();
            if (target != null && target.isShown()) {
                target.requestFocus();
            }
        });
    }

    /** Settings, first use and the log lie over the player; keys and screen readers must not reach what they hide. */
    private void isolateCoveredPages() {
        boolean covered = isSettingsPanelVisible() || isSpotifySetupPanelVisible() || isDebugPanelVisible();
        for (FrameLayout page : new FrameLayout[]{mainPage, lyricsPage}) {
            if (page == null) continue;
            // The embedded player page is an empty anchor that is never shown.
            boolean hidden = covered || (page == mainPage && IvLyricsBridge.isEmbedded(this));
            page.setImportantForAccessibility(hidden ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            page.setDescendantFocusability(hidden ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        }
    }

    private View defaultRemoteFocusTarget() {
        if (isLyricsMetaMenuPopupVisible()) {
            return firstFocusableDescendant(lyricsLanguageSettingsPanel);
        }
        if (isSpotifySetupPanelVisible()) {
            // The step itself, or the button that goes on, and not the back arrow above them.
            View first = firstFocusableDescendant(onboardingBody);
            return first == null ? onboardingNextButton : first;
        }
        if (isSettingsPanelVisible()) {
            return firstFocusableDescendant(settingsPanel);
        }
        if (isDebugPanelVisible()) {
            return firstFocusableDescendant(debugPanel);
        }
        if (lyricsPageVisible && lyricsView != null) {
            return lyricsView;
        }
        if (isLandscapeLayout() && landscapeLyricsView != null) {
            return landscapeLyricsView;
        }
        return playPauseButton;
    }

    private View firstFocusableDescendant(View view) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return null;
        }
        if (view.isFocusable() && view.isEnabled() && isUsefulRemoteFocusTarget(view)) {
            return view;
        }
        if (!(view instanceof ViewGroup)) {
            return null;
        }
        ViewGroup group = (ViewGroup) view;
        for (int index = 0; index < group.getChildCount(); index++) {
            View child = firstFocusableDescendant(group.getChildAt(index));
            if (child != null) {
                return child;
            }
        }
        return null;
    }

    private boolean isUsefulRemoteFocusTarget(View view) {
        return view != null
                && (view.isClickable()
                || view instanceof EditText
                || view instanceof SeekBar
                || view instanceof Switch
                || view instanceof LyricsView
                || view instanceof PlayerProgressView
                || view instanceof TransportButtonView);
    }

    @Override
    public void onNowPlayingChanged(TrackSnapshot snapshot) {
        if (isDebugLyricsLoadingIntent(getIntent())) {
            applyDebugLyricsLoadingState(getIntent());
            return;
        }
        // The running lookup, or the one that found these lyrics, may have had this ISRC already.
        boolean embeddedMetadataEnriched = IvLyricsBridge.isEmbedded(this) && currentTrack != null && snapshot != null
                && currentTrack.stableKey().equals(snapshot.stableKey()) && !snapshot.isrc.isEmpty()
                && !snapshot.isrc.equals(currentTrack.isrc) && (!snapshot.isrc.equals(currentResolvedIsrc)
                || (!lyricsLookupInFlight && currentBaseLyricsResult.lines.isEmpty()));
        currentTrack = snapshot;
        lastProgressUiUpdateMs = 0L;
        requestPlaybackFrame();
        updateLyricsSearchEntry(snapshot);
        updateCurrentTrackSettingsMenu();
        onLyricsHostTrackChanged(snapshot == null || snapshot.trackId.isEmpty()
                ? "" : "spotify:track:" + snapshot.trackId);
        updatePictureInPictureActionsIfNeeded(snapshot != null && snapshot.playing);
        updatePermissionState();
        // A searched song needs no Spotify API: its title and artist are all lyrics lookup needs.
        // With setup left for lyrics search, an empty player is simply waiting, not misconfigured.
        if (!isSpotifyApiConfigured()
                && (snapshot == null ? !isSpotifySetupSkipped() : !snapshot.isLyricsSearch())) {
            updateSpotifySetupGate(false);
            setSpotifySetupRequiredState(snapshot);
            return;
        }
        spotifySetupRequired = false;

        if (snapshot == null || !snapshot.hasUsableMetadata()) {
            spotifyDjLyricsTimeline.reset();
            currentSpotifyDjLyricsOffsetMs = 0L;
            if (vinylPlayerModeView != null) {
                vinylPlayerModeView.setTrack(null, null, false);
            }
            if (vinylModeVisible) {
                showVinylMode(false);
            }
            if (motionModeVisible) {
                showMotionLyricsMode(false);
            }
            if (titleView != null) titleView.setText("ivLyrics");
            if (artistView != null) artistView.setText(ui("status.waiting_spotify"));
            applyNowPlayingTextColors();
            lyricsTitleView.setText("ivLyrics");
            lyricsArtistView.setText(ui("status.waiting_spotify"));
            updatePictureInPictureMetadataText("ivLyrics", ui("status.waiting_spotify"));
            translatedTrackTitle = "";
            translatedTrackArtist = "";
            updateArtwork(null, "");
            updateProgressViews(0L, 0L);
            if (playPauseButton != null) playPauseButton.setPlaying(false);
            sourceView.setText("");
            statusView.setText(NowPlayingService.isNotificationAccessEnabled(this)
                    ? ui("status.detecting_media")
                    : ui("status.permission_required"));
            debugProgressView.setText("0:00 / 0:00");
            pendingSeekPositionMs = -1L;
            resetLogs("waiting for current track");
            lyricsLookupInFlight = false;
            lyricsLoadingProviderName = "";
            currentLyricsResult = LyricsResult.empty(ui("status.waiting_current_track"));
            currentBaseLyricsResult = currentLyricsResult;
            currentFuriganaResult = null;
            currentFuriganaKey = "";
            currentCulturalAnnotations = Collections.emptyList();
            currentCulturalAnnotationRequestKey = "";
            setCulturalAnnotationsLoading(false);
            setLyricsTrackDurationOnViews(0L);
            setLyricsResultOnViews(currentLyricsResult);
            setLyricsSupplementLoading(false, false, false);
            updateLyricPreview(0L);
            currentLyricsKey = "";
            resetWordSyncState();
            currentArtworkKey = "";
            currentResolvedIsrc = "";
            currentResolvedSpotifyTrackId = "";
            currentArtworkFromSpotify = false;
            currentTrackSyncOffsetMs = 0;
            currentVideoSyncOffsetMs = 0;
            aiLyricsGenerating = false;
            detectedLyricsSourceLang = "en";
            selectedRuleSourceLang = "auto";
            updateLyricsLanguageSettingsUi();
            resetManualLrclibSearchForTrack(null);
            resetYouTubeBackgroundForTrack();
            applyBackgroundSettings(aiLyricsSettings.snapshot());
            return;
        }

        String nextKey = snapshot.stableKey();
        boolean trackChanged = !nextKey.equals(currentLyricsKey);
        if (vinylPlayerModeView != null) {
            // Keep the Spotify API artwork already applied to this track. Media-session
            // snapshots can keep publishing a smaller notification bitmap and must not
            // downgrade the LP cover after the high-resolution image arrives.
            Bitmap vinylArtwork = !trackChanged && currentArtworkFromSpotify && currentArtworkBitmap != null
                    ? currentArtworkBitmap
                    : snapshot.artwork;
            vinylPlayerModeView.setTrack(snapshot, vinylArtwork, trackChanged);
            updateVinylDisplayMetadata(vinylPlayerModeView, snapshot);
        }
        if (trackChanged) {
            // A seek belongs to the track it was issued for. Clear it before
            // calculating the first progress frame of the incoming track.
            pendingSeekPositionMs = -1L;
            currentArtworkFromSpotify = false;
            translatedTrackTitle = "";
            translatedTrackArtist = "";
            currentResolvedIsrc = snapshot.isrc;
            currentResolvedSpotifyTrackId = snapshot.trackId;
            currentTrackSyncOffsetMs = aiLyricsSettings == null ? 0 : aiLyricsSettings.trackSyncOffsetMs(nextKey);
            currentVideoSyncOffsetMs = aiLyricsSettings == null ? 0 : aiLyricsSettings.trackVideoSyncOffsetMs(nextKey);
        }
        updateTrackMetadataTextViews(snapshot);
        String artworkKey = snapshot.artworkKey();
        if (trackChanged || (!currentArtworkFromSpotify && !artworkKey.equals(currentArtworkKey))) {
            currentArtworkKey = artworkKey;
            updateArtwork(snapshot.artwork, artworkKey);
        }
        long timelinePlayerPosition = snapshot.positionNow();
        long spotifyLyricsPosition = spotifyDjLyricsTimeline.update(
                nextKey,
                timelinePlayerPosition,
                snapshot.playing,
                snapshot.spotifyAutomix,
                snapshot.isSpotifyDjSegment(),
                snapshot.spotifyContextKnown,
                snapshot.automixFadeInStartMs,
                snapshot.automixFadeInCueMs,
                snapshot.automixFadeOverlapMs,
                SystemClock.elapsedRealtime()
        );
        currentSpotifyDjLyricsOffsetMs = Math.max(
                0L,
                spotifyLyricsPosition - timelinePlayerPosition
        );
        long playerPosition = currentPlaybackPosition(snapshot);
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.setPlayback(playerPosition, snapshot.durationMs, snapshot.playing);
        }
        updateProgressViews(playerPosition, snapshot.durationMs);
        setLyricsPlaybackPositionOnViews(lyricsPlaybackPosition(playerPosition, snapshot.durationMs));
        setLyricsTrackDurationOnViews(snapshot.durationMs);
        if (playPauseButton != null) playPauseButton.setPlaying(snapshot.playing);

        if (snapshot.isSpotifyDjSegment()) {
            if (trackChanged) {
                setSpotifyDjSegmentState(snapshot, nextKey);
            }
            return;
        }

        if (trackChanged) {
            if (firstLanguagePromptDialog != null) {
                firstLanguagePromptDialog.setOnDismissListener(null);
                firstLanguagePromptDialog.dismiss();
                firstLanguagePromptDialog = null;
            }
            currentLyricsKey = nextKey;
            resetWordSyncState();
            currentTrackSyncOffsetMs = aiLyricsSettings == null ? 0 : aiLyricsSettings.trackSyncOffsetMs(currentLyricsKey);
            currentVideoSyncOffsetMs = aiLyricsSettings == null ? 0 : aiLyricsSettings.trackVideoSyncOffsetMs(currentLyricsKey);
            aiLyricsGenerating = false;
            currentCulturalAnnotations = Collections.emptyList();
            currentCulturalAnnotationRequestKey = "";
            setCulturalAnnotationsLoading(false);
            lyricsLoadingProviderName = "";
            detectedLyricsSourceLang = "en";
            selectedRuleSourceLang = "auto";
            updateLyricsLanguageSettingsUi();
            resetManualLrclibSearchForTrack(snapshot);
            sourceView.setText(lyricsLoadingText());
            statusView.setText(snapshot.isrc.isEmpty()
                    ? ui("status.lyrics_lookup_spotify")
                    : ui("status.lyrics_lookup_player"));
            resetLogs("new media track");
            appendLog("media session snapshot: "
                    + "id=" + snapshot.trackId
                    + " / title=\"" + snapshot.title + "\""
                    + " / artist=\"" + snapshot.artist + "\""
                    + " / artwork=" + artworkDebug(snapshot)
                    + packageSuffix(snapshot.packageName));
            lyricsLookupInFlight = lyricsRepository != null;
            currentLyricsResult = LyricsResult.loading(lyricsLoadingText());
            currentBaseLyricsResult = currentLyricsResult;
            currentFuriganaResult = null;
            currentFuriganaKey = "";
            resetYouTubeBackgroundForTrack();
            applyBackgroundSettings(aiLyricsSettings.snapshot());
            if (!currentResolvedIsrc.isEmpty()) {
                syncYouTubeBackgroundState();
            }
            setLyricsTrackDurationOnViews(snapshot.durationMs);
            setLyricsResultOnViews(currentLyricsResult);
            setLyricsSupplementLoading(false, false);
            updateLyricPreview(0L);
            if (lyricsRepository != null) {
                boolean localOverride = lyricsRepository.hasLocalLyrics(snapshot);
                LyricsResult embeddedResult = !localOverride && !embeddedInitialLyricsConsumed && IvLyricsBridge.isEmbedded(this)
                        ? IvLyricsBridge.cachedLyrics(snapshot) : null;
                embeddedInitialLyricsConsumed = true;
                awaitingCardLyrics = false;
                if (embeddedResult != null && !embeddedResult.lines.isEmpty()) {
                    onLyricsLoaded(nextKey, embeddedResult);
                } else if (!localOverride && IvLyricsBridge.isEmbedded(this) && IvLyricsBridge.awaitCardLyrics(snapshot)) {
                    // Complete the card's existing request, then hand supplements to this page.
                    awaitingCardLyrics = true;
                } else {
                    lyricsRepository.loadLyrics(snapshot, this);
                }
            }
        }
        if (!trackChanged && awaitingCardLyrics) {
            embeddedMetadataEnriched = false;
            if (!IvLyricsBridge.awaitCardLyrics(snapshot)) {
                // The card's lookup ended while this page was in the background, or was given up.
                awaitingCardLyrics = false;
                LyricsResult cardResult = IvLyricsBridge.finishedCardLyrics(snapshot);
                if (cardResult != null) onLyricsLoaded(nextKey, cardResult);
                else lyricsRepository.loadLyrics(snapshot, this);
            }
        }
        if (!trackChanged && embeddedMetadataEnriched && lyricsRepository != null) {
            currentResolvedIsrc = snapshot.isrc;
            lyricsRepository.invalidateProviderSelection();
            lyricsLookupInFlight = true;
            lyricsRepository.loadLyrics(snapshot, new LyricsRepository.Callback() {
                @Override public void onLyricsLoaded(String key, LyricsResult value) { BaseLyricsActivity.this.onLyricsLoaded(key, value); }
                @Override public void onLyricsError(String key, String message) {
                    if (!key.equals(currentLyricsKey)) return;
                    lyricsLookupInFlight = false;
                    appendLog("embedded metadata refresh: " + message);
                    updateVinylLoadingIndicator(true);
                }
                @Override public void onLyricsProviderLoading(String key, String provider) {
                    if (!key.equals(currentLyricsKey) || !lyricsLookupInFlight) return;
                    // ISRC enrichment refreshes the current song in the background.
                    // Keep its base identity so the running AI completion still applies
                    // if this lookup fails; only a loaded replacement starts new AI work.
                    appendLog("embedded metadata refresh provider: " + provider);
                }
                @Override public void onLyricsLog(String key, String message) { BaseLyricsActivity.this.onLyricsLog(key, message); }
                @Override public void onLyricsArtworkLoaded(String key, Bitmap bitmap, String artworkKey) { BaseLyricsActivity.this.onLyricsArtworkLoaded(key, bitmap, artworkKey); }
                @Override public void onLyricsMetadataResolved(String key, String isrc, String trackId) { BaseLyricsActivity.this.onLyricsMetadataResolved(key, isrc, trackId); }
                @Override public void onLyricsWordSyncStarted(String key) { BaseLyricsActivity.this.onLyricsWordSyncStarted(key); }
                @Override public void onLyricsWordSyncFinished(String key, LyricsResult upgraded) { BaseLyricsActivity.this.onLyricsWordSyncFinished(key, upgraded); }
            });
        }
        updateYouTubeBackgroundPlaybackState();
    }

    private void setSpotifyDjSegmentState(TrackSnapshot snapshot, String trackKey) {
        currentLyricsKey = trackKey == null ? "" : trackKey;
        resetWordSyncState();
        currentResolvedIsrc = "";
        currentResolvedSpotifyTrackId = "";
        currentTrackSyncOffsetMs = 0;
        currentVideoSyncOffsetMs = 0;
        aiLyricsGenerating = false;
        lyricsLookupInFlight = false;
        lyricsLoadingProviderName = "";
        detectedLyricsSourceLang = "en";
        selectedRuleSourceLang = "auto";
        translatedTrackTitle = "";
        translatedTrackArtist = "";
        pendingSeekPositionMs = -1L;
        currentLyricsResult = LyricsResult.empty("");
        currentBaseLyricsResult = currentLyricsResult;
        currentFuriganaResult = null;
        currentFuriganaKey = "";
        currentCulturalAnnotations = Collections.emptyList();
        currentCulturalAnnotationRequestKey = "";
        setCulturalAnnotationsLoading(false);
        sourceView.setText("");
        statusView.setText("");
        setLyricsResultOnViews(currentLyricsResult);
        setLyricsSupplementLoading(false, false, false);
        updateLyricPreview(0L);
        updateLyricsLanguageSettingsUi();
        resetManualLrclibSearchForTrack(snapshot);
        resetYouTubeBackgroundForTrack();
        if (aiLyricsSettings != null) {
            applyBackgroundSettings(aiLyricsSettings.snapshot());
        }
        resetLogs("spotify dj segment");
        appendLog("spotify dj segment: skipped Spotify metadata, lyrics, and background lookup"
                + " / title=\"" + snapshot.title + "\""
                + " / artist=\"" + snapshot.artist + "\"");
    }

    private void setSpotifySetupRequiredState(TrackSnapshot snapshot) {
        if (IvLyricsBridge.isEmbedded(this)) return;
        if (!spotifySetupRequired) {
            resetLogs("spotify api setup required");
            appendLog("spotify api: client id/secret required before Spotify Web API lookup");
        }
        spotifySetupRequired = true;
        titleView.setText(ui("status.spotify_required_title"));
        artistView.setText(ui("status.spotify_required_subtitle"));
        applyNowPlayingTextColors();
        lyricsTitleView.setText(ui("status.spotify_required_title"));
        lyricsArtistView.setText(ui("status.spotify_required_subtitle"));
        updatePictureInPictureMetadataText(ui("status.spotify_required_title"), ui("status.spotify_required_subtitle"));
        translatedTrackTitle = "";
        translatedTrackArtist = "";
        updateArtwork(null, "");
        updateProgressViews(0L, snapshot == null ? 0L : snapshot.durationMs);
        playPauseButton.setPlaying(false);
        sourceView.setText(ui("status.spotify_required_title"));
        statusView.setText(ui("status.spotify_required_detail"));
        debugProgressView.setText("0:00 / 0:00");
        pendingSeekPositionMs = -1L;
        lyricsLookupInFlight = false;
        lyricsLoadingProviderName = "";
        currentLyricsResult = LyricsResult.empty(ui("status.spotify_required_plain"));
        currentBaseLyricsResult = currentLyricsResult;
        currentFuriganaResult = null;
        currentFuriganaKey = "";
        setLyricsTrackDurationOnViews(0L);
        setLyricsResultOnViews(currentLyricsResult);
        setLyricsSupplementLoading(false, false);
        updateLyricPreview(0L);
        currentLyricsKey = "";
        resetWordSyncState();
        currentArtworkKey = "";
        currentResolvedIsrc = "";
        currentResolvedSpotifyTrackId = "";
        currentArtworkFromSpotify = false;
        currentTrackSyncOffsetMs = 0;
        currentVideoSyncOffsetMs = 0;
        aiLyricsGenerating = false;
        detectedLyricsSourceLang = "en";
        selectedRuleSourceLang = "auto";
        updateLyricsLanguageSettingsUi();
        resetManualLrclibSearchForTrack(null);
        resetYouTubeBackgroundForTrack();
        if (aiLyricsSettings != null) {
            applyBackgroundSettings(aiLyricsSettings.snapshot());
        }
    }

    @Override
    public void onLyricsLoaded(String trackKey, LyricsResult result) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        awaitingCardLyrics = false;
        // The debug page fixtures deliver rows without a repository.
        if (result != null && !"local".equals(result.providerId)
                && lyricsRepository != null && lyricsRepository.hasLocalLyrics(currentTrack)) {
            lyricsRepository.loadLyrics(currentTrack, this);
            return;
        }
        lyricsLookupInFlight = false;
        lyricsLoadingProviderName = "";
        aiLyricsGenerating = false;
        currentBaseLyricsResult = result;
        currentLyricsResult = result;
        resetWordSyncState();
        lyricsWordSyncLoading = lyricsRepository != null
                && LyricsTimingUpgrade.canUpgrade(result)
                && lyricsRepository.isWordSyncGenerating(trackKey);
        if (result != null) {
            currentResolvedIsrc = nonEmpty(result.isrc, currentResolvedIsrc);
            currentResolvedSpotifyTrackId = nonEmpty(result.spotifyTrackId, currentResolvedSpotifyTrackId);
        }
        currentFuriganaResult = null;
        currentFuriganaKey = "";
        currentCulturalAnnotations = Collections.emptyList();
        currentCulturalAnnotationRequestKey = "";
        setLyricsResultOnViews(result);
        startLyricsSearchTimeline(result);
        setLyricsSupplementLoading(false, false);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        sourceView.setText(result.providerLabel);
        statusView.setText(result.detail);
        updateDetectedLyricsSourceLanguage(result);
        updateLyricsLanguageSettingsUi();
        requestMetadataTranslation(false);
        if (!maybeShowFirstLanguagePrompt()) {
            requestAiLyrics(false);
        }
        syncYouTubeBackgroundState();
    }

    @Override
    public void onLyricsWordSyncStarted(String trackKey) {
        if (!trackKey.equals(currentLyricsKey) || !LyricsTimingUpgrade.canUpgrade(currentBaseLyricsResult)) {
            return;
        }
        handler.removeCallbacks(hideWordSyncFailure);
        lyricsWordSyncFailed = false;
        lyricsWordSyncLoading = true;
        refreshWordSyncIndicator();
    }

    @Override
    public void onLyricsWordSyncFinished(String trackKey, LyricsResult upgraded) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        boolean announced = lyricsWordSyncLoading;
        lyricsWordSyncLoading = false;
        boolean applied = upgraded != null && applyLyricsTimingUpgrade(upgraded);
        if (!applied && announced) {
            // Keep the current lyrics and say so, instead of finishing as if timing loaded.
            lyricsWordSyncFailed = true;
            handler.removeCallbacks(hideWordSyncFailure);
            handler.postDelayed(hideWordSyncFailure, 4000L);
            appendLog("lrc.red word timing unavailable; current lyrics kept");
        }
        refreshWordSyncIndicator();
    }

    /** Replaces only the timing of the displayed lyrics; supplements and requests continue. */
    private boolean applyLyricsTimingUpgrade(LyricsResult upgraded) {
        LyricsResult base = currentBaseLyricsResult;
        if (!LyricsTimingUpgrade.upgrades(base, upgraded)) {
            return false;
        }
        timingUpgradeSourceBase = base;
        currentBaseLyricsResult = upgraded;
        currentLyricsResult = LyricsTimingUpgrade.retime(currentLyricsResult, upgraded);
        setLyricsResultOnViews(currentLyricsResult);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        sourceView.setText(upgraded.providerLabel);
        appendLog("lrc.red word timing applied: lines=" + upgraded.lines.size());
        return true;
    }

    /** True for supplements generated for the displayed base, including its pre-timing form. */
    private boolean isCurrentSupplementBase(LyricsResult result) {
        return AiLyricsRepository.hasSameBaseLyrics(currentBaseLyricsResult, result)
                || (timingUpgradeSourceBase != null
                && AiLyricsRepository.hasSameBaseLyrics(timingUpgradeSourceBase, result));
    }

    private void resetWordSyncState() {
        handler.removeCallbacks(hideWordSyncFailure);
        lyricsWordSyncLoading = false;
        lyricsWordSyncFailed = false;
        timingUpgradeSourceBase = null;
        // Generated pronunciation timing belongs to the replaced lyrics as well.
        handler.removeCallbacks(hidePronunciationSyncFailure);
        handler.removeCallbacks(requestPronunciationTimingRunnable);
        pronunciationTimedParts = Collections.emptyMap();
        pronunciationTimedSignature = "";
        pronunciationTimingRequestKey = "";
        pronunciationTimingRequestSignature = "";
        pronunciationSyncLoading = false;
        pronunciationSyncFailed = false;
        refreshWordSyncIndicator();
    }

    private void refreshWordSyncIndicator() {
        updateLyricsSupplementLoadingText();
        updateLyricsSupplementLoadingIndicator(lyricsSupplementPronunciationLoading
                || lyricsSupplementTranslationLoading
                || lyricsSupplementFuriganaLoading
                || lyricsCulturalAnnotationsLoading
                || metadataTranslationLoading);
        updateVinylLoadingIndicator(true);
    }

    /** Another page has found the lyrics of this song. That ended the card's lookup, for which this one may be waiting. */
    void acceptSharedLyrics(String trackKey, LyricsResult result) {
        if (trackKey.equals(currentLyricsKey) && (currentBaseLyricsResult == null || currentBaseLyricsResult.lines.isEmpty())) {
            onLyricsLoaded(trackKey, result);
        }
    }

    boolean acceptEmbeddedLyrics(String trackKey, LyricsResult result) {
        if (!IvLyricsBridge.isEmbedded(this) || !trackKey.equals(currentLyricsKey)
                || (!lyricsLookupInFlight && !awaitingCardLyrics)) return false;
        onLyricsLoaded(trackKey, result);
        return true;
    }

    @Override
    public void onLyricsError(String trackKey, String message) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        awaitingCardLyrics = false;
        lyricsLookupInFlight = false;
        lyricsLoadingProviderName = "";
        currentLyricsResult = LyricsResult.empty(ui("status.lyrics_request_failed"));
        currentBaseLyricsResult = currentLyricsResult;
        currentFuriganaResult = null;
        currentFuriganaKey = "";
        currentCulturalAnnotations = Collections.emptyList();
        currentCulturalAnnotationRequestKey = "";
        setLyricsResultOnViews(currentLyricsResult);
        setLyricsSupplementLoading(false, false);
        updateLyricPreview(0L);
        sourceView.setText("");
        statusView.setText(message);
        updateDetectedLyricsSourceLanguage(null);
        updateLyricsLanguageSettingsUi();
        requestMetadataTranslation(false);
        resetYouTubeBackgroundForTrack();
    }

    @Override
    public void onLyricsProviderLoading(String trackKey, String providerName) {
        if (!trackKey.equals(currentLyricsKey) || !lyricsLookupInFlight) {
            return;
        }
        lyricsLoadingProviderName = providerName == null ? "" : providerName.trim();
        String loadingText = lyricsLoadingText();
        currentLyricsResult = LyricsResult.loading(loadingText);
        currentBaseLyricsResult = currentLyricsResult;
        setLyricsResultOnViews(currentLyricsResult);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        sourceView.setText(lyricsLoadingProviderName.isEmpty() ? loadingText : lyricsLoadingProviderName);
        statusView.setText(loadingText);
        updateVinylLoadingIndicator(true);
    }

    @Override
    public void onLyricsLog(String trackKey, String message) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        appendLog(message);
    }

    @Override
    public void onLyricsArtworkLoaded(String trackKey, Bitmap artwork, String artworkKey) {
        if (!trackKey.equals(currentLyricsKey) || artwork == null) {
            return;
        }
        currentArtworkKey = artworkKey == null ? "" : artworkKey;
        currentArtworkFromSpotify = true;
        updateArtwork(artwork, currentArtworkKey);
        appendLog("spotify artwork applied: " + artwork.getWidth() + "x" + artwork.getHeight());
    }

    @Override
    public void onLyricsMetadataResolved(String trackKey, String isrc, String spotifyTrackId) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        String normalizedIsrc = TrackSnapshot.normalizeIsrc(isrc);
        String safeSpotifyTrackId = spotifyTrackId == null ? "" : spotifyTrackId.trim();
        boolean changed = false;
        if (!normalizedIsrc.isEmpty() && !normalizedIsrc.equals(currentResolvedIsrc)) {
            currentResolvedIsrc = normalizedIsrc;
            changed = true;
        }
        if (!safeSpotifyTrackId.isEmpty() && !safeSpotifyTrackId.equals(currentResolvedSpotifyTrackId)) {
            currentResolvedSpotifyTrackId = safeSpotifyTrackId;
            changed = true;
        }
        if (changed && !currentResolvedIsrc.isEmpty()) {
            appendLog("youtube background: metadata ready, preloading video isrc="
                    + currentResolvedIsrc
                    + (currentResolvedSpotifyTrackId.isEmpty() ? "" : " / trackId=" + currentResolvedSpotifyTrackId));
            syncYouTubeBackgroundState();
        }
    }

    @Override
    public void onManualLrclibSearchResults(String trackKey, List<LyricsRepository.ManualLrclibCandidate> candidates) {
        if (!isCurrentManualLrclibTrack(trackKey)) {
            return;
        }
        manualLrclibSearchInFlight = false;
        renderManualLrclibCandidates(candidates);
    }

    @Override
    public void onManualLrclibLyricsLoaded(String trackKey, LyricsResult result) {
        if (!isCurrentManualLrclibTrack(trackKey)) {
            return;
        }
        awaitingCardLyrics = false;
        manualLrclibSearchInFlight = false;
        lyricsLookupInFlight = false;
        lyricsLoadingProviderName = "";
        aiLyricsGenerating = false;
        currentBaseLyricsResult = result;
        currentLyricsResult = result;
        currentFuriganaResult = null;
        currentFuriganaKey = "";
        currentCulturalAnnotations = Collections.emptyList();
        currentCulturalAnnotationRequestKey = "";
        setLyricsResultOnViews(result);
        setLyricsSupplementLoading(false, false);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        sourceView.setText(result.providerLabel);
        statusView.setText(result.detail);
        updateDetectedLyricsSourceLanguage(result);
        updateLyricsLanguageSettingsUi();
        setManualLrclibStatus(ui("lyrics.lrclib_search.loaded"));
        showSavedToast(ui("lyrics.lrclib_search.loaded"));
        requestMetadataTranslation(false);
        if (!maybeShowFirstLanguagePrompt()) {
            requestAiLyrics(false);
        }
        syncYouTubeBackgroundState();
    }

    @Override
    public void onManualLrclibError(String trackKey, String message) {
        if (!isCurrentManualLrclibTrack(trackKey)) {
            return;
        }
        manualLrclibSearchInFlight = false;
        lyricsLookupInFlight = false;
        lyricsLoadingProviderName = "";
        String detail = message == null || message.trim().isEmpty()
                ? ui("repo.lyrics_not_found")
                : message.trim();
        setManualLrclibStatus(uiFormat("lyrics.lrclib_search.error_format", detail));
        showSavedToast(detail);
    }

    @Override
    public void onManualLrclibLog(String trackKey, String message) {
        if (!isCurrentManualLrclibTrack(trackKey)) {
            return;
        }
        appendLog(message);
    }

    @Override
    public void onYouTubeBackgroundLoaded(String requestKey, YouTubeBackgroundRepository.VideoInfo info, boolean fromCache) {
        if (!isCurrentYouTubeBackgroundRequest(requestKey)) {
            return;
        }
        currentYouTubeBackgroundLoading = false;
        currentYouTubeBackgroundInfo = info;
        appendLog("youtube background: "
                + (fromCache ? "cache" : "loaded")
                + " / videoId=" + info.youtubeVideoId
                + (info.youtubeTitle.isEmpty() ? "" : " / title=\"" + info.youtubeTitle + "\"")
                + (info.hasCaptionStartTime ? " / captionStart=" + info.captionStartTimeSeconds + "s" : "")
                + (info.autoGenerated ? " / auto" : ""));
        if (youtubeBackgroundView != null && isVideoBackgroundMode()) {
            youtubeBackgroundView.loadVideo(info);
            updateYouTubeBackgroundPlaybackState();
        }
    }

    @Override
    public void onYouTubeBackgroundError(String requestKey, String message) {
        if (!isCurrentYouTubeBackgroundRequest(requestKey)) {
            return;
        }
        currentYouTubeBackgroundLoading = false;
        currentYouTubeBackgroundInfo = null;
        appendLog(message == null || message.trim().isEmpty()
                ? "youtube background: unavailable"
                : message.trim());
        if (youtubeBackgroundView != null) {
            youtubeBackgroundView.clearVideo();
        }
    }

    @Override
    public void onYouTubeBackgroundLog(String requestKey, String message) {
        if (!isCurrentYouTubeBackgroundRequest(requestKey)
                || message == null
                || message.trim().isEmpty()) {
            return;
        }
        appendLog(message.trim());
    }

    @Override
    public void onAiLyricsLoaded(String trackKey, LyricsResult result) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        if (!isCurrentSupplementBase(result)) {
            appendLog("stale ai lyrics result discarded after base lyrics changed");
            return;
        }
        aiLyricsGenerating = false;
        // Supplements started on line timing keep any word timing that arrived meanwhile.
        currentLyricsResult = mergeCurrentFuriganaInto(
                AiLyricsRepository.hasSameBaseLyrics(currentBaseLyricsResult, result)
                        ? result
                        : LyricsTimingUpgrade.retime(result, currentBaseLyricsResult)
        );
        setLyricsResultOnViews(currentLyricsResult);
        setLyricsSupplementLoading(false, false, lyricsSupplementFuriganaLoading);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        statusView.setText(currentLyricsResult.detail);
        if (aiSettingsStatusView != null) {
            aiSettingsStatusView.setText(ui("status.ai_applied"));
        }
    }

    @Override
    public void onAiLyricsPartialLoaded(
            String trackKey,
            LyricsResult result,
            boolean pronunciationLoading,
            boolean translationLoading,
            boolean finished,
            boolean hadError
    ) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        if (!isCurrentSupplementBase(result)) {
            appendLog("stale ai lyrics partial discarded after base lyrics changed");
            return;
        }
        aiLyricsGenerating = !finished && (pronunciationLoading || translationLoading);
        setLyricsSupplementLoading(!finished && pronunciationLoading, !finished && translationLoading,
                lyricsSupplementFuriganaLoading);
        currentLyricsResult = mergeAiSupplementsIntoResult(currentLyricsResult, result);
        currentLyricsResult = mergeCurrentFuriganaInto(currentLyricsResult);
        setLyricsResultOnViews(currentLyricsResult);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        statusView.setText(currentLyricsResult.detail);
        if (aiSettingsStatusView != null && !hadError) {
            aiSettingsStatusView.setText(finished
                    ? ui("status.ai_applied")
                    : aiProviderLoadingText(
                            "status.ai_generating_provider_format",
                            "status.ai_generating"
                    ));
        }
    }

    @Override
    public void onAiLyricsError(String trackKey, String message) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        aiLyricsGenerating = false;
        setLyricsSupplementLoading(false, false, lyricsSupplementFuriganaLoading);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        if (aiSettingsStatusView != null) {
            aiSettingsStatusView.setText(uiFormat("status.ai_failed_format", message));
        }
    }

    @Override
    public void onAiLyricsTaskError(
            String trackKey,
            String message,
            boolean pronunciationLoading,
            boolean translationLoading,
            boolean finished
    ) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        aiLyricsGenerating = !finished && (pronunciationLoading || translationLoading);
        setLyricsSupplementLoading(!finished && pronunciationLoading, !finished && translationLoading,
                lyricsSupplementFuriganaLoading);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        if (aiSettingsStatusView != null) {
            aiSettingsStatusView.setText(uiFormat("status.ai_failed_format", message));
        }
    }

    @Override
    public void onAiLyricsLog(String trackKey, String message) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        appendLog(message);
    }

    @Override
    public void onAiLyricsProviderChanged(String trackKey, boolean pronunciation, String providerLabel) {
        if (!trackKey.equals(currentLyricsKey)) return;
        String label = providerLabel == null ? "" : providerLabel.trim();
        if (pronunciation) pronunciationLoadingProviderName = label;
        else translationLoadingProviderName = label;
        // A fallback can change providers while the same lyric row is displayed.
        clearPreviewRowsCache();
        updateLyricsSupplementLoadingText();
        updateVinylLoadingIndicator(true);
        if (aiSettingsStatusView != null && aiLyricsGenerating) {
            aiSettingsStatusView.setText(supplementLoadingText());
        }
    }

    @Override
    public void onFuriganaLoaded(String trackKey, LyricsResult result) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        currentFuriganaKey = trackKey;
        currentFuriganaResult = result;
        currentLyricsResult = mergeFuriganaIntoResult(currentLyricsResult, result);
        setLyricsResultOnViews(currentLyricsResult);
        setLyricsSupplementLoading(lyricsSupplementPronunciationLoading, lyricsSupplementTranslationLoading, false);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        statusView.setText(currentLyricsResult.detail);
    }

    @Override
    public void onFuriganaError(String trackKey, String message) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        setLyricsSupplementLoading(lyricsSupplementPronunciationLoading, lyricsSupplementTranslationLoading, false);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        appendLog("furigana js error: " + message);
    }

    @Override
    public void onFuriganaLog(String trackKey, String message) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        appendLog(message);
    }

    @Override
    public void onAiMetadataTranslationLoaded(String trackKey, AiLyricsRepository.MetadataTranslation translation) {
        if (!trackKey.equals(currentLyricsKey) || translation == null) {
            return;
        }
        setMetadataTranslationLoading(false);
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings == null ? null : aiLyricsSettings.snapshot();
        String source = effectiveSelectedSourceLang();
        String target = snapshot == null ? "" : snapshot.resolveTargetLanguage(source);
        String normalizedSource = AiLyricsSettings.normalizeLanguageCode(source);
        if (snapshot == null
                || !snapshot.metadataTranslationEnabled
                || AiLyricsSettings.isSameLanguage(source, target)
                || !normalizedSource.equalsIgnoreCase(translation.sourceLang)
                || !AiLyricsSettings.normalizeLanguageCode(target).equalsIgnoreCase(translation.targetLang)) {
            return;
        }
        translatedTrackTitle = translation.title;
        translatedTrackArtist = translation.artist;
        updateTrackMetadataTextViews(currentTrack);
    }

    @Override
    public void onAiMetadataTranslationError(String trackKey, String message) {
        if (!trackKey.equals(currentLyricsKey)) {
            return;
        }
        setMetadataTranslationLoading(false);
        appendLog("ai metadata failed: " + message);
    }

    @Override
    public void onAiTmiLoaded(String trackKey, AiLyricsRepository.TmiInfo info) {
        if (!trackKey.equals(currentTmiRequestKey)) {
            return;
        }
        tmiRequestInFlight = false;
        currentTmiInfo = info;
        if (researchSheet != null) researchSheet.showInfo(info, false);
    }

    @Override
    public void onAiTmiPartialLoaded(
            String trackKey,
            AiLyricsRepository.TmiInfo info,
            boolean webSearchFallback,
            boolean reset
    ) {
        if (!trackKey.equals(currentTmiRequestKey)) return;
        if (reset) {
            currentTmiInfo = null;
            if (researchSheet != null) {
                showResearchLoading();
                researchSheet.warnWithoutSearch();
            }
            return;
        }
        if (info == null) return;
        currentTmiInfo = info;
        if (researchSheet != null) researchSheet.showInfo(info, true);
    }

    @Override
    public void onAiTmiError(String trackKey, String message) {
        if (!trackKey.equals(currentTmiRequestKey)) {
            return;
        }
        tmiRequestInFlight = false;
        currentTmiInfo = null;
        if (researchSheet != null) researchSheet.showError(message);
    }

    @Override
    public void onAiCulturalAnnotationsLoaded(
            String trackKey,
            String requestKey,
            List<CulturalAnnotation> annotations
    ) {
        if (!trackKey.equals(currentLyricsKey)
                || !requestKey.equals(currentCulturalAnnotationRequestKey)
                || aiLyricsSettings == null
                || !aiLyricsSettings.snapshot().culturalAnnotationsEnabled) {
            return;
        }
        currentCulturalAnnotations = annotations == null ? Collections.emptyList() : annotations;
        setCulturalAnnotationsLoading(false);
        applyCulturalAnnotationsToViews();
    }

    @Override
    public void onAiCulturalAnnotationsError(String trackKey, String requestKey, String message) {
        if (!trackKey.equals(currentLyricsKey)
                || !requestKey.equals(currentCulturalAnnotationRequestKey)) {
            return;
        }
        setCulturalAnnotationsLoading(false);
        appendLog("ai cultural annotations failed: " + message);
    }

    // ------------------------------------------------------------------
    // Pronunciation-first mode
    // ------------------------------------------------------------------

    private boolean pronunciationShownForCurrentSource() {
        if (aiLyricsSettings == null) return false;
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        return snapshot.enabled() && snapshot.ruleForSource(effectiveSelectedSourceLang()).pronunciationEnabled;
    }

    /** Pronunciation-first, its toggle and the fill belong to synced pronunciation. */
    private boolean syncedPronunciationOn() {
        return aiLyricsSettings != null && aiLyricsSettings.syncedPronunciationEnabled();
    }

    private boolean pronunciationFirstActive() {
        return aiLyricsSettings != null
                && syncedPronunciationOn()
                && aiLyricsSettings.pronunciationFirstEnabled()
                && pronunciationShownForCurrentSource();
    }

    /** Pronunciation rows fill along karaoke timing (only while pronunciation-first is off). */
    private boolean pronunciationFillActive() {
        return aiLyricsSettings != null
                && syncedPronunciationOn()
                && aiLyricsSettings.pronunciationKaraokeFillEnabled()
                && !aiLyricsSettings.pronunciationFirstEnabled()
                && pronunciationShownForCurrentSource();
    }

    /** Either display needs AI unit timing for the pronunciation. */
    private boolean pronunciationTimingWanted() {
        return pronunciationFirstActive() || pronunciationFillActive();
    }

    /** AI unit timing when it was made for this result's units and readings. */
    private Map<String, List<String>> currentPronunciationTiming(LyricsResult result) {
        String signature = result != null && result.karaoke ? pronunciationSignatureOf(result) : "";
        return !signature.isEmpty() && signature.equals(pronunciationTimedSignature) ? pronunciationTimedParts : null;
    }

    private PronunciationFirst.Fill pronunciationFillFor(LyricsResult result) {
        if (result == null || !result.karaoke || !pronunciationFillActive()) {
            return PronunciationFirst.Fill.NONE;
        }
        Map<String, List<String>> timed = currentPronunciationTiming(result);
        if (result != pronunciationFillSource || timed != pronunciationFillTimed) {
            pronunciationFillSource = result;
            pronunciationFillTimed = timed;
            pronunciationFill = PronunciationFirst.fill(result, timed);
        }
        return pronunciationFill;
    }

    /** Cached pronunciation signature of the given result (karaoke units and their readings). */
    private String pronunciationSignatureOf(LyricsResult result) {
        if (result != pronunciationSignatureSource) {
            pronunciationSignatureSource = result;
            List<PronunciationFirst.Item> items = PronunciationFirst.timingItems(result);
            if (items.isEmpty() || aiLyricsSettings == null) {
                pronunciationSignature = "";
            } else {
                String source = effectiveSelectedSourceLang();
                String target = aiLyricsSettings.snapshot().resolveTargetLanguage(source);
                pronunciationSignature = PronunciationFirst.signature(items, target, source);
            }
        }
        return pronunciationSignature;
    }

    private LyricsResult pronunciationFirstDisplay(LyricsResult result) {
        if (result == null || result.lines.isEmpty() || !pronunciationFirstActive()) return result;
        return PronunciationFirst.apply(result, currentPronunciationTiming(result));
    }

    private void updatePronunciationFirstButton(LyricsResult result) {
        if (pronunciationFirstButton == null || aiLyricsSettings == null) return;
        boolean available = result != null && !result.lines.isEmpty()
                && syncedPronunciationOn() && pronunciationShownForCurrentSource() && result.hasSupplement(true);
        pronunciationFirstButton.setDescriptions(ui("pronunciation_first.state_on"), ui("pronunciation_first.state_off"));
        pronunciationFirstButton.setState(available, aiLyricsSettings.pronunciationFirstEnabled());
    }

    private void togglePronunciationFirst(boolean enabled) {
        if (aiLyricsSettings == null) return;
        aiLyricsSettings.setPronunciationFirstEnabled(enabled);
        if (!pronunciationTimingWanted()) {
            handler.removeCallbacks(requestPronunciationTimingRunnable);
            pronunciationSyncLoading = false;
            refreshWordSyncIndicator();
        }
        setLyricsResultOnViews(currentLyricsResult);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
    }

    private void setPronunciationKaraokeFill(boolean enabled) {
        if (aiLyricsSettings == null) return;
        aiLyricsSettings.setPronunciationKaraokeFillEnabled(enabled);
        if (!pronunciationTimingWanted()) {
            handler.removeCallbacks(requestPronunciationTimingRunnable);
            pronunciationSyncLoading = false;
            refreshWordSyncIndicator();
        }
        setLyricsResultOnViews(currentLyricsResult);
    }

    private void setSyncedPronunciation(boolean enabled) {
        if (aiLyricsSettings == null) return;
        aiLyricsSettings.setSyncedPronunciationEnabled(enabled);
        if (!pronunciationTimingWanted()) {
            handler.removeCallbacks(requestPronunciationTimingRunnable);
            pronunciationSyncLoading = false;
            refreshWordSyncIndicator();
        }
        setLyricsResultOnViews(currentLyricsResult);
        updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
    }

    /** Asks AI for unit timing once the pronunciation of a karaoke result has settled. */
    private void schedulePronunciationTiming() {
        handler.removeCallbacks(requestPronunciationTimingRunnable);
        // An answer can reach a page that has been destroyed, whose requests are refused.
        if (isDestroyed() || !pronunciationTimingWanted() || currentLyricsResult == null || !currentLyricsResult.karaoke) return;
        handler.postDelayed(requestPronunciationTimingRunnable, 700L);
    }

    private void requestPronunciationTiming() {
        LyricsResult result = currentLyricsResult;
        if (!pronunciationTimingWanted() || result == null || !result.karaoke || currentTrack == null
                || aiLyricsRepository == null || lyricsSupplementPronunciationLoading) {
            return;
        }
        String signature = pronunciationSignatureOf(result);
        if (signature.isEmpty() || signature.equals(pronunciationTimedSignature)
                || signature.equals(pronunciationTimingRequestSignature)) {
            return;
        }
        pronunciationTimingRequestSignature = signature;
        pronunciationTimingRequestKey = aiLyricsRepository.loadTimedPronunciation(
                currentTrack,
                result,
                aiLyricsSettings.snapshot().forResearch(),
                effectiveSelectedSourceLang(),
                this
        );
    }

    @Override
    public void onTimedPronunciationStarted(String trackKey, String requestKey) {
        if (!trackKey.equals(currentLyricsKey) || !requestKey.equals(pronunciationTimingRequestKey)) return;
        handler.removeCallbacks(hidePronunciationSyncFailure);
        pronunciationSyncFailed = false;
        pronunciationSyncLoading = true;
        refreshWordSyncIndicator();
    }

    @Override
    public void onTimedPronunciationLoaded(String trackKey, String requestKey, Map<String, List<String>> parts) {
        if (!trackKey.equals(currentLyricsKey) || !requestKey.equals(pronunciationTimingRequestKey)) return;
        pronunciationSyncLoading = false;
        pronunciationTimedParts = parts == null ? Collections.emptyMap() : parts;
        pronunciationTimedSignature = pronunciationTimingRequestSignature;
        refreshWordSyncIndicator();
        setLyricsResultOnViews(currentLyricsResult);
        appendLog("pronunciation timing applied: items=" + pronunciationTimedParts.size());
    }

    @Override
    public void onTimedPronunciationError(String trackKey, String requestKey, String message) {
        if (!trackKey.equals(currentLyricsKey) || !requestKey.equals(pronunciationTimingRequestKey)) return;
        pronunciationSyncLoading = false;
        // Proportional timing stays on screen; say that the AI timing failed.
        pronunciationSyncFailed = true;
        handler.removeCallbacks(hidePronunciationSyncFailure);
        handler.postDelayed(hidePronunciationSyncFailure, 4000L);
        refreshWordSyncIndicator();
        appendLog("pronunciation timing failed: " + message);
    }


    private View buildContentView() {
        // Rebuilding replaces the credential fields; capture the old form before that.
        rememberSpotifySetupDraft();
        // Its texts are in the language of the content it was made for.
        songMenuKit = null;
        FrameLayout root = new FrameLayout(this);
        rootView = root;
        backgroundView = new PlayerBackgroundView(this);
        root.addView(backgroundView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        youtubeBackgroundView = reusableYouTubeBackgroundView();
        root.addView(youtubeBackgroundView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            applyAppearanceInsets(insets);
            return insets;
        });

        coveredMainPage = null;
        mainPage = buildMainPage();
        root.addView(mainPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        lyricsPage = buildLyricsPage();
        lyricsPage.setVisibility(View.GONE);
        stopLyricsPageSlide();
        FrameLayout.LayoutParams lyricsPageParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        root.addView(lyricsPage, lyricsPageParams);

        if (!IvLyricsBridge.isEmbedded(this)) {
            vinylPlayerModeView = buildVinylPlayerModeView();
            root.addView(vinylPlayerModeView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            if (vinylModeVisible) {
                if (mainPage != null) mainPage.setVisibility(View.INVISIBLE);
                if (lyricsPage != null) lyricsPage.setVisibility(View.INVISIBLE);
                vinylPlayerModeView.show(false);
            }
        }
        // A content rebuild keeps the motion page it already has (it is first built when the mode opens).
        if (motionLyricsModeView != null) {
            detachFromParent(motionLyricsModeView);
            applyMotionLyricsUiText();
            root.addView(motionLyricsModeView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            if (motionModeVisible) {
                if (mainPage != null) mainPage.setVisibility(View.INVISIBLE);
                if (lyricsPage != null) lyricsPage.setVisibility(View.INVISIBLE);
                motionLyricsModeView.show(false);
            }
        }

        debugPanel = buildDebugPanel();
        root.addView(debugPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // Settings are built when they are first opened: see ensureSettingsPanel.
        settingsPanel = null;
        clearSettingsPageViews();

        if (!IvLyricsBridge.isEmbedded(this)) {
            spotifySetupPanel = buildSpotifySetupPanel();
            root.addView(spotifySetupPanel, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
        }

        inAppBrowserPage = buildInAppBrowserPage();
        inAppBrowserPage.setVisibility(View.GONE);
        stopInAppBrowserSlide();
        root.addView(inAppBrowserPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        if (!IvLyricsBridge.isEmbedded(this)) {
            pictureInPicturePage = buildPictureInPicturePage();
            pictureInPicturePage.setVisibility(View.GONE);
            root.addView(pictureInPicturePage, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
        }

        if (IvLyricsBridge.isEmbedded(this)) {
            // The host card opens a lyrics destination in the Spotify task.
            mainPage.setVisibility(View.INVISIBLE);
            lyricsPage.setVisibility(View.VISIBLE);
            lyricsPageVisible = true;
        }
        if (lyricsActivityHost != null) lyricsActivityHost.attachRoot(root, false);
        return root;
    }

    private VinylPlayerModeView buildVinylPlayerModeView() {
        VinylPlayerModeView view = new VinylPlayerModeView(this);
        view.setUiText(
                ui("vinyl.mode"),
                ui("vinyl.close_hint"),
                ui("vinyl.record_hint"),
                ui("vinyl.tonearm_hint"),
                ui("vinyl.tmi_hint")
        );
        view.setListener(new VinylPlayerModeView.Listener() {
            @Override
            public void onClose() {
                showVinylMode(false);
            }

            @Override
            public void onTogglePlayback() {
                runTransportCommand(() -> NowPlayingService.togglePlayback());
            }

            @Override
            public void onSeek(long positionMs) {
                seekPlayerToPosition(positionMs);
            }

            @Override
            public void onStopPlayback() {
                runTransportCommand(() -> NowPlayingService.pausePlayback());
            }

            @Override
            public void onShowTmi() {
                showTmiForCurrentTrack(false);
            }
        });
        if (aiLyricsSettings != null) {
            AiLyricsSettings.Snapshot settings = aiLyricsSettings.snapshot();
            view.lyricView().setKaraokeBounceEffectEnabled(settings.karaokeBounceEffectEnabled);
            view.lyricView().setKaraokeExpressiveMotion(aiLyricsSettings.karaokeExpressiveMotionEnabled());
            view.lyricView().setKaraokeDisplayGranularity(settings.karaokeDisplayGranularity);
            view.setCustomization(settings.vinyl, settings.typography);
        }
        view.setLoadingText(vinylLoadingText(), false);
        if (currentTrack != null && currentTrack.hasUsableMetadata()) {
            view.setTrack(currentTrack, currentArtworkBitmap, false);
            updateVinylDisplayMetadata(view, currentTrack);
            view.setPlayback(
                    currentPlaybackPosition(currentTrack),
                    currentTrack.durationMs,
                    currentTrack.playing
            );
        }
        return view;
    }

    private void showVinylMode(boolean show) {
        if (IvLyricsBridge.isEmbedded(this)) return;
        if (show && (currentTrack == null || !currentTrack.hasUsableMetadata())) {
            Toast.makeText(this, ui("status.waiting_current_track"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (vinylPlayerModeView == null || show == vinylModeVisible) {
            return;
        }
        lastBackPressElapsedMs = 0L;
        vinylModeVisible = show;
        if (show) {
            cancelArtworkLongPress();
            vinylPlayerModeView.setTrack(currentTrack, currentArtworkBitmap, false);
            updateVinylDisplayMetadata(vinylPlayerModeView, currentTrack);
            vinylPlayerModeView.setPlayback(
                    currentPlaybackPosition(currentTrack),
                    currentTrack.durationMs,
                    currentTrack.playing
            );
            updateLyricPreview(currentLyricsPlaybackPosition(currentTrack));
            vinylPlayerModeView.show(true);
            fadeNormalPlayer(false);
            return;
        }
        fadeNormalPlayer(true);
        vinylPlayerModeView.hide(true, this::requestDefaultRemoteFocusAfterVinylClose);
    }

    private void fadeNormalPlayer(boolean show) {
        boolean animationsEnabled = aiLyricsSettings == null
                || aiLyricsSettings.snapshot().vinyl.animationsEnabled;
        if (mainPage != null) {
            mainPage.animate().cancel();
            if (!animationsEnabled) {
                mainPage.setAlpha(1f);
                mainPage.setScaleX(1f);
                mainPage.setScaleY(1f);
                mainPage.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
            } else if (show) {
                mainPage.setVisibility(View.VISIBLE);
                mainPage.setAlpha(0f);
                mainPage.setScaleX(0.985f);
                mainPage.setScaleY(0.985f);
                mainPage.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(360L)
                        .setInterpolator(new DecelerateInterpolator(1.45f))
                        .start();
            } else {
                mainPage.animate()
                        .alpha(0f)
                        .scaleX(0.985f)
                        .scaleY(0.985f)
                        .setDuration(260L)
                        .withEndAction(() -> {
                            if (vinylModeVisible && mainPage != null) {
                                mainPage.setVisibility(View.INVISIBLE);
                            }
                        })
                        .start();
            }
        }
        if (lyricsPage != null && vinylModeVisible) {
            lyricsPage.setVisibility(View.INVISIBLE);
        }
    }

    private MotionLyricsModeView buildMotionLyricsModeView() {
        return new MotionLyricsModeView(this, new MotionLyricsModeView.Listener() {
            @Override
            public void onClose() {
                showMotionLyricsMode(false);
            }

            @Override
            public void onDirectionRequested(String prompt, MotionLyricsModeView.DirectionCallback callback) {
                AiLyricsSettings.Snapshot settings = aiLyricsSettings.snapshot().forResearch();
                if (!settings.canResearch()) {
                    callback.onAnswer(null, ui("motion.direction_provider_required"));
                    return;
                }
                appendLog("motion lyrics: asking " + settings.provider.label + " for a direction");
                aiLyricsRepository.requestMotionDirection(prompt, settings, (answer, error) -> {
                    if (error != null) {
                        appendLog("motion lyrics: direction failed: " + error);
                    }
                    callback.onAnswer(answer, error);
                });
            }

            @Override
            public String onCacheRead(String key) {
                return aiLyricsRepository.cachedMotionDirection(key);
            }

            @Override
            public void onCacheWrite(String key, String value) {
                aiLyricsRepository.storeMotionDirection(key, value);
            }

            @Override
            public void onBackgroundFrame(float rotate, float scale, float x, float y) {
                motionCameraRotate = rotate;
                motionCameraScale = scale;
                motionCameraX = x;
                motionCameraY = y;
                applyMotionCamera();
            }

            @Override
            public void onLog(String message) {
                appendLog(message);
            }
        });
    }

    /** The page is a web view with half a megabyte of script: it is built when the mode first opens. */
    private MotionLyricsModeView ensureMotionLyricsModeView() {
        if (motionLyricsModeView == null && rootView != null) {
            motionLyricsModeView = buildMotionLyricsModeView();
            applyMotionLyricsUiText();
            rootView.addView(motionLyricsModeView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
        }
        return motionLyricsModeView;
    }

    /**
     * Turns the background with the page's camera. The page reports its offset in dp along the
     * stage's own axes, which a turned stage has a quarter turn round from the window's.
     */
    private void applyMotionCamera() {
        float density = getResources().getDisplayMetrics().density;
        float x = motionCameraX * density;
        float y = motionCameraY * density;
        float windowX = motionStageTurn > 0 ? -y : motionStageTurn < 0 ? y : x;
        float windowY = motionStageTurn > 0 ? x : motionStageTurn < 0 ? -x : y;
        float rotate = motionStageTurn + motionCameraRotate;
        turnWithMotionCamera(backgroundView, rotate, motionCameraScale, windowX, windowY);
        turnWithMotionCamera(youtubeBackgroundView, rotate, motionCameraScale, windowX, windowY);
    }

    /** The page scales, then rotates, then moves its background about the centre; so does a view. */
    private static void turnWithMotionCamera(View view, float rotate, float scale, float x, float y) {
        if (view == null) {
            return;
        }
        view.setScaleX(scale);
        view.setScaleY(scale);
        view.setRotation(rotate);
        view.setTranslationX(x);
        view.setTranslationY(y);
    }

    private void applyMotionLyricsUiText() {
        if (motionLyricsModeView != null) {
            motionLyricsModeView.setUiText(
                    ui("button.close"), ui("motion.unavailable"), ui("motion.directing"), ui("motion.direct_failed"));
            motionLyricsModeView.setOptionsText(ui("motion.options"), ui("motion.redirect"),
                    ui("motion.intensity"), new String[]{ui("motion.intensity_calm"), ui("motion.intensity_normal"), ui("motion.intensity_wild")},
                    ui("motion.rotation"), new String[]{ui("motion.rotation_full"), ui("motion.rotation_gentle"), ui("motion.rotation_off")},
                    ui("motion.safe"));
            motionLyricsModeView.setDirectionText(ui("motion.direction_ai"), ui("motion.direction_builtin"),
                    ui("motion.direction_provider_required"));
            motionLyricsModeView.setOptionsLayoutDirection(uiDirection());
        }
    }

    /** Why motion lyrics cannot open now, in the UI language, or null when it can. */
    private String motionLyricsUnavailableMessage() {
        if (currentTrack == null || !currentTrack.hasUsableMetadata()) {
            return ui("status.waiting_current_track");
        }
        return MotionLyricsSong.canPlay(currentLyricsResult) ? null : ui("motion.unavailable");
    }

    /**
     * Motion lyrics: the desktop kinetic-typography presentation over the player background. It is
     * composed for a wide screen, so a phone shows it in landscape: the standalone app turns its
     * window, and the Spotify module's sheet, whose window cannot turn, turns the stage inside it.
     */
    private void showMotionLyricsMode(boolean show) {
        if (show == motionModeVisible) {
            return;
        }
        boolean embedded = IvLyricsBridge.isEmbedded(this);
        if (show) {
            String unavailable = motionLyricsUnavailableMessage();
            if (unavailable != null) {
                Toast.makeText(this, unavailable, Toast.LENGTH_SHORT).show();
                return;
            }
            MotionLyricsModeView view = ensureMotionLyricsModeView();
            if (view == null) {
                return;
            }
            if (vinylModeVisible) {
                showVinylMode(false);
            }
            lyricsPageOpenBeforeMotionMode = !embedded && lyricsPageVisible && !isLandscapeLayout();
            // The sheet's only page is the lyrics page: closing it would close the sheet.
            if (!embedded) {
                showLyricsPage(false);
            }
            lastBackPressElapsedMs = 0L;
            motionModeVisible = true;
            motionSongLyrics = null;
            holdLandscapeForMotionLyrics(true);
            applyKeepScreenOnSetting(aiLyricsSettings == null ? null : aiLyricsSettings.snapshot());
            syncMotionLyricsMode();
            view.bringToFront();
            view.show(true);
            if (mainPage != null) mainPage.setVisibility(View.INVISIBLE);
            if (lyricsPage != null) lyricsPage.setVisibility(View.INVISIBLE);
            handler.removeCallbacks(motionLyricsTick);
            handler.postDelayed(motionLyricsTick, MOTION_LYRICS_SYNC_MS);
            return;
        }
        motionModeVisible = false;
        handler.removeCallbacks(motionLyricsTick);
        applyKeepScreenOnSetting(aiLyricsSettings == null ? null : aiLyricsSettings.snapshot());
        if (embedded) {
            // The stage stays turned while it fades out; the sheet's page returns to an upright background.
            motionLyricsModeView.hide(true, () -> {
                if (motionModeVisible) {
                    return;
                }
                holdLandscapeForMotionLyrics(false);
                if (lyricsPage != null) {
                    lyricsPage.setVisibility(View.VISIBLE);
                    lyricsPage.setAlpha(0f);
                    lyricsPage.animate().alpha(1f).setDuration(180L).start();
                }
                requestDefaultRemoteFocus(false);
            });
            return;
        }
        holdLandscapeForMotionLyrics(false);
        if (mainPage != null) {
            mainPage.setVisibility(View.VISIBLE);
            refreshMainPagePlayback();
        }
        motionLyricsModeView.hide(true, () -> requestDefaultRemoteFocus(false));
        reopenLyricsPageAfterMotionMode();
    }

    /** The lyrics page motion lyrics was opened from returns once the window is upright again. */
    private void reopenLyricsPageAfterMotionMode() {
        if (!lyricsPageOpenBeforeMotionMode || motionModeVisible || isLandscapeLayout()) {
            return;
        }
        lyricsPageOpenBeforeMotionMode = false;
        showLyricsPage(true);
    }

    /** Tablets and TVs are wide enough either way; only a phone is turned. */
    private void holdLandscapeForMotionLyrics(boolean hold) {
        boolean phone = getResources().getConfiguration().smallestScreenWidthDp < 600;
        if (IvLyricsBridge.isEmbedded(this)) {
            // Spotify recreates the sheet's Activity whenever its window turns.
            turnMotionStage(hold && phone);
            return;
        }
        // A phone unfolded since then still takes back what it asked for.
        if (hold && !phone) {
            return;
        }
        if (hold) {
            orientationBeforeMotionMode = getRequestedOrientation();
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        } else {
            setRequestedOrientation(orientationBeforeMotionMode);
        }
    }

    /**
     * Lays the motion stage and the background out as a wide screen, a quarter turn round inside
     * an upright window, or back as they were. The phone itself is what the listener turns.
     */
    private void turnMotionStage(boolean turn) {
        if (rootView == null) {
            return;
        }
        boolean upright = rootView.getHeight() > rootView.getWidth();
        int wanted = turn && upright ? (motionStageTurn != 0 ? motionStageTurn : 90) : 0;
        if (wanted == motionStageTurn) {
            return;
        }
        if (motionStageTurn == 0) {
            // Spotify's player lies behind the sheet's window: none of it may show past a turning stage.
            rootBackgroundBeforeMotionStageTurn = rootView.getBackground();
            rootView.setBackgroundColor(Color.BLACK);
            rootView.addOnLayoutChangeListener(motionStageRootLayout);
            // The window stays as it is while the phone lies on its side. One that turned with the
            // phone would be recreated, and the system offers to turn one the user keeps upright.
            orientationBeforeMotionMode = getRequestedOrientation();
            requestOrientationQuietly(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
        } else if (wanted == 0) {
            rootView.removeOnLayoutChangeListener(motionStageRootLayout);
            rootView.setBackground(rootBackgroundBeforeMotionStageTurn);
            rootBackgroundBeforeMotionStageTurn = null;
            requestOrientationQuietly(orientationBeforeMotionMode);
        }
        motionStageTurn = wanted;
        layoutMotionStageTurn();
        watchMotionStageDirection(wanted != 0);
        applySystemBarsForOrientation();
    }

    /** Android 8.0 refuses an orientation request from a window it takes for translucent. */
    private void requestOrientationQuietly(int orientation) {
        try {
            setRequestedOrientation(orientation);
        } catch (RuntimeException ignored) {
            // The stage is turned either way.
        }
    }

    private void layoutMotionStageTurn() {
        if (rootView == null) {
            return;
        }
        int width = rootView.getWidth();
        int height = rootView.getHeight();
        if (motionLyricsModeView != null) {
            motionLyricsModeView.setQuarterTurn(motionStageTurn, width, height);
        }
        layoutForMotionStage(backgroundView, width, height);
        layoutForMotionStage(youtubeBackgroundView, width, height);
        applyMotionCamera();
    }

    /** A turned stage's background is the window's size with its sides swapped, turned about the centre. */
    private void layoutForMotionStage(View view, int windowWidth, int windowHeight) {
        if (view == null || !(view.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
            return;
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) view.getLayoutParams();
        boolean turned = motionStageTurn != 0;
        int width = turned ? windowHeight : ViewGroup.LayoutParams.MATCH_PARENT;
        int height = turned ? windowWidth : ViewGroup.LayoutParams.MATCH_PARENT;
        int gravity = turned ? Gravity.CENTER : FrameLayout.LayoutParams.UNSPECIFIED_GRAVITY;
        if (params.width == width && params.height == height && params.gravity == gravity) {
            return;
        }
        params.width = width;
        params.height = height;
        params.gravity = gravity;
        view.setLayoutParams(params);
    }

    /**
     * A turned stage reads upright whichever way the phone is laid on its side: with its right
     * edge up the stage is turned clockwise, with its left edge up the other way. Held upright
     * or flat, it stays as it was.
     */
    private void watchMotionStageDirection(boolean watch) {
        if (!watch) {
            if (motionStageDirection != null) {
                motionStageDirection.disable();
            }
            return;
        }
        if (motionStageDirection == null) {
            motionStageDirection = new android.view.OrientationEventListener(this) {
                @Override
                public void onOrientationChanged(int degrees) {
                    if (degrees == ORIENTATION_UNKNOWN || motionStageTurn == 0) {
                        return;
                    }
                    int wanted = degrees >= 240 && degrees <= 300 ? 90
                            : degrees >= 60 && degrees <= 120 ? -90 : motionStageTurn;
                    if (wanted != motionStageTurn) {
                        motionStageTurn = wanted;
                        layoutMotionStageTurn();
                    }
                }
            };
        }
        if (motionStageDirection.canDetectOrientation()) {
            motionStageDirection.enable();
        }
    }

    /** Sends the page the song when it changed, and the lyric position. */
    private void syncMotionLyricsMode() {
        if (motionLyricsModeView == null || !motionModeVisible) {
            return;
        }
        TrackSnapshot track = currentTrack;
        if (track == null || !track.hasUsableMetadata()) {
            motionSongLyrics = null;
            motionSongKey = "";
            motionLyricsModeView.setSong("", "", false);
            return;
        }
        AiLyricsSettings.Snapshot settings = aiLyricsSettings == null ? null : aiLyricsSettings.snapshot().forResearch();
        String director = "";
        if (settings != null && settings.canResearch()) {
            Set<String> models = new LinkedHashSet<>();
            for (AiLyricsSettings.Snapshot connection : settings.openAIConnectionSnapshots()) {
                boolean hasKey = "chatgpt".equals(connection.provider.id)
                        ? !connection.apiKeys.trim().isEmpty() : connection.hasApiKey();
                if (hasKey && connection.model != null && !connection.model.trim().isEmpty()) {
                    models.add(connection.model.trim());
                }
            }
            if (!models.isEmpty()) director = settings.provider.label + " · " + TextUtils.join(", ", models);
        }
        motionLyricsModeView.setAiDirector(director);
        int accent = motionLyricsAccent(track);
        String key = track.stableKey() + "|" + accent;
        if (currentLyricsResult != motionSongLyrics || !key.equals(motionSongKey)) {
            motionSongLyrics = currentLyricsResult;
            motionSongKey = key;
            String uri = MotionLyricsSong.uri(track.trackId, track.stableKey());
            motionLyricsModeView.setSong(
                    uri,
                    MotionLyricsSong.json(uri, track.title, track.artist,
                            String.format(Locale.US, "#%06x", accent & 0xffffff),
                            effectiveSelectedSourceLang(), currentLyricsResult, track.artworkUri),
                    !currentLyricsResult.loading && !currentLyricsResult.lines.isEmpty());
        }
        motionLyricsModeView.setPlayback(currentLyricsPlaybackPosition(track), track.playing, track.playbackSpeed);
    }

    /**
     * VinylPlayerModeView.artworkAccent for the current artwork, sampled again only for another bitmap:
     * this runs four times a second while motion lyrics shows, and artwork bitmaps never change in place.
     * Without usable artwork the accent comes from the track key, which costs nothing to work out.
     */
    private int motionLyricsAccent(TrackSnapshot track) {
        Bitmap artwork = currentArtworkBitmap;
        if (artwork == null || artwork.isRecycled() || artwork.getWidth() <= 0 || artwork.getHeight() <= 0) {
            return VinylPlayerModeView.artworkAccent(artwork, track.stableKey());
        }
        if (motionAccentArtwork.get() != artwork) {
            motionAccent = VinylPlayerModeView.artworkAccent(artwork, track.stableKey());
            motionAccentArtwork = new java.lang.ref.WeakReference<>(artwork);
        }
        return motionAccent;
    }

    private void requestDefaultRemoteFocusAfterVinylClose() {
        if (mainPage != null) {
            mainPage.setAlpha(1f);
            mainPage.setScaleX(1f);
            mainPage.setScaleY(1f);
        }
        requestDefaultRemoteFocus(false);
    }

    private YouTubeBackgroundView reusableYouTubeBackgroundView() {
        if (youtubeBackgroundView == null) {
            return new YouTubeBackgroundView(this);
        }
        detachFromParent(youtubeBackgroundView);
        youtubeBackgroundAttachedToPictureInPicture = false;
        return youtubeBackgroundView;
    }

    private void detachFromParent(View view) {
        if (view == null) {
            return;
        }
        ViewParent parent = view.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(view);
        }
    }

    private FrameLayout buildMainPage() {
        if (IvLyricsBridge.isEmbedded(this)) {
            // Retain the page transition anchor without building the standalone player UI.
            FrameLayout anchor = new FrameLayout(this);
            anchor.setVisibility(View.INVISIBLE);
            anchor.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            return anchor;
        }
        if (isLandscapeLayout()) {
            return buildLandscapeMainPage();
        }

        int pageHorizontalPadding = dp(24);
        FrameLayout page = new FrameLayout(this);
        page.setPadding(pageHorizontalPadding, dp(20), pageHorizontalPadding, dp(26));
        page.setClipChildren(false);
        page.setClipToPadding(false);

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setClipChildren(false);
        main.setClipToPadding(false);
        ScrollView compactScroll = new ScrollView(this);
        compactScroll.setFillViewport(true);
        compactScroll.setClipToPadding(false);
        compactScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        compactScroll.addView(main, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        page.addView(compactScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        FrameLayout top = new FrameLayout(this);
        main.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(56)
        ));

        ImageButton menuButton = iconButton(R.drawable.ic_more_horizontal, 44, 18, Color.WHITE, Color.TRANSPARENT, ui("settings.title"));
        menuButton.setOnClickListener(view -> showSettingsPanel(true));
        FrameLayout.LayoutParams menuParams = new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.END | Gravity.TOP);
        menuParams.topMargin = dp(8);
        top.addView(menuButton, menuParams);
        if (!IvLyricsBridge.isEmbedded(this)) {
            ImageButton searchButton = iconButton(R.drawable.ic_search, 44, 20, Color.WHITE, Color.TRANSPARENT, ui("lyrics_search.title"));
            searchButton.setOnClickListener(view -> showLyricsSearchDialog());
            FrameLayout.LayoutParams searchParams = new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.START | Gravity.TOP);
            searchParams.topMargin = dp(8);
            top.addView(searchButton, searchParams);
        }

        artworkView = new ImageView(this);
        artworkView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        artworkView.setAdjustViewBounds(false);
        artworkView.setCropToPadding(false);
        artworkView.setBackground(albumFallbackDrawable());
        attachArtworkSwipe(artworkView);
        clipRound(artworkView, 24);
        main.addView(flexSpacer(0.55f), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                0.55f
        ));

        Rect windowBounds = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? getWindowManager().getCurrentWindowMetrics().getBounds()
                : new Rect(0, 0, getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        float heightDp = windowBounds.height() / getResources().getDisplayMetrics().density;
        float artworkHeightFraction = heightDp < 700f ? 0.31f : 0.45f;
        int artworkSize = Math.max(dp(132), Math.min(
                windowBounds.width() - pageHorizontalPadding * 2,
                Math.round(windowBounds.height() * artworkHeightFraction)
        ));
        LinearLayout.LayoutParams artworkParams = new LinearLayout.LayoutParams(artworkSize, artworkSize);
        artworkParams.gravity = Gravity.CENTER_HORIZONTAL;
        artworkParams.bottomMargin = dp(8);
        main.addView(artworkView, artworkParams);

        main.addView(flexSpacer(0.45f), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                0.45f
        ));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.HORIZONTAL);
        info.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        main.addView(info, infoParams);

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        info.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        titleView = slidingLabel("ivLyrics", 28f, Color.WHITE, AppFonts.bold(this));
        titleView.setMaxLines(1);
        attachSpotifyMetaTap(titleView);
        meta.addView(titleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        artistView = slidingLabel(ui("status.waiting_spotify"), 18f, Color.argb(190, 255, 255, 255), AppFonts.regular(this));
        artistView.setSingleLine(true);
        attachSpotifyMetaTap(artistView);
        LinearLayout.LayoutParams artistParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        artistParams.topMargin = dp(7);
        meta.addView(artistView, artistParams);

        playerProgressView = new PlayerProgressView(this);
        playerProgressView.setOnSeekListener(this::seekPlayerToPosition);
        playerProgressView.setOnPreviewListener(this::updateProgressLabels);
        // Taller than the bar looks, for the finger: it reaches into the space above and the times below.
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
        );
        progressParams.leftMargin = dp(2);
        progressParams.rightMargin = dp(2);
        progressParams.topMargin = dp(14);
        progressParams.bottomMargin = dp(-12);
        main.addView(playerProgressView, progressParams);

        LinearLayout times = new LinearLayout(this);
        times.setOrientation(LinearLayout.HORIZONTAL);
        // Playback runs from left to right in every language, like its bar and its icons.
        times.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        times.setGravity(Gravity.CENTER_VERTICAL);
        elapsedView = label("0:00", 12f, Color.argb(204, 255, 255, 255), AppFonts.regular(this));
        remainingView = label("-0:00", 12f, Color.argb(174, 255, 255, 255), AppFonts.regular(this));
        remainingView.setGravity(Gravity.END);
        times.addView(elapsedView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        times.addView(remainingView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        main.addView(times, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        controls.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams controlsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        controls.setMinimumHeight(dp(76));
        controlsParams.topMargin = dp(8);
        main.addView(controls, controlsParams);

        TransportButtonView previousButton = new TransportButtonView(this, TransportButtonView.TYPE_PREVIOUS, false);
        previousButton.setContentDescription(ui("button.prev_track"));
        previousButton.setOnClickListener(view -> runTransportCommand(() -> NowPlayingService.skipToPrevious()));
        controls.addView(previousButton, fixedControlParams(62, 12));

        playPauseButton = new TransportButtonView(this, TransportButtonView.TYPE_PLAY_PAUSE, true);
        playPauseButton.setContentDescription(ui("debug.play_pause"));
        playPauseButton.setOnClickListener(view -> runTransportCommand(() -> NowPlayingService.togglePlayback()));
        controls.addView(playPauseButton, fixedControlParams(72, 18));

        TransportButtonView nextButton = new TransportButtonView(this, TransportButtonView.TYPE_NEXT, false);
        nextButton.setContentDescription(ui("button.next_track"));
        nextButton.setOnClickListener(view -> runTransportCommand(() -> NowPlayingService.skipToNext()));
        controls.addView(nextButton, fixedControlParams(62, 12));

        main.addView(flexSpacer(1.0f), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1.0f
        ));

        lyricPreviewContainer = new LinearLayout(this);
        lyricPreviewContainer.setOrientation(LinearLayout.VERTICAL);
        lyricPreviewContainer.setGravity(Gravity.CENTER);
        lyricPreviewContainer.setPadding(dp(12), dp(8), dp(12), dp(8));
        lyricPreviewContainer.setOnClickListener(view -> showLyricsPage(true));
        makeRemoteFocusable(lyricPreviewContainer);
        attachPageSwipe(lyricPreviewContainer, true, true);
        lyricPreviewView = new MainLyricPreviewView(this);
        lyricPreviewView.setKaraokeBounceEffectEnabled(aiLyricsSettings.snapshot().karaokeBounceEffectEnabled);
        lyricPreviewView.setKaraokeExpressiveMotion(aiLyricsSettings.karaokeExpressiveMotionEnabled());
        lyricPreviewView.setKaraokeDisplayGranularity(aiLyricsSettings.snapshot().karaokeDisplayGranularity);
        lyricPreviewView.setTypographySettings(aiLyricsSettings.snapshot().typography);
        lyricPreviewView.setLyricTextAlignment(aiLyricsSettings.snapshot().lyricsTextAlignment);
        lyricPreviewContainer.addView(lyricPreviewView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        if (!IvLyricsBridge.isEmbedded(this)) {
            lyricsSearchEntryCard = buildLyricsSearchEntryCard();
            lyricsSearchEntryCard.setVisibility(lyricsSearchEntryVisible ? View.VISIBLE : View.GONE);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            cardParams.bottomMargin = dp(12);
            main.addView(lyricsSearchEntryCard, cardParams);
        }
        main.addView(lyricPreviewContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        attachPageSwipe(page, true, false);
        return page;
    }

    private FrameLayout buildPictureInPicturePage() {
        ScaledPictureInPictureFrameLayout page = new ScaledPictureInPictureFrameLayout(
                this,
                dp(pictureInPictureStageWidthDp()),
                dp(pictureInPictureStageHeightDp())
        );
        pictureInPictureStage = page;
        page.setClickable(true);
        page.setClipChildren(false);
        page.setClipToPadding(false);
        page.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        rebuildPictureInPictureStageContent();
        return page;
    }

    private void rebuildPictureInPictureStageContent() {
        if (pictureInPictureStage == null) {
            return;
        }
        if (youtubeBackgroundView != null && youtubeBackgroundView.getParent() == pictureInPictureStage) {
            detachFromParent(youtubeBackgroundView);
            youtubeBackgroundAttachedToPictureInPicture = false;
        }
        pictureInPictureStage.removeAllViews();
        pictureInPictureStage.setVirtualSize(dp(pictureInPictureStageWidthDp()), dp(pictureInPictureStageHeightDp()));

        pictureInPictureArtworkView = null;
        pictureInPictureTitleView = null;
        pictureInPictureArtistView = null;
        pictureInPictureLyricsView = null;

        pictureInPictureBackgroundView = new PlayerBackgroundView(this);
        pictureInPictureBackgroundView.setArtwork(currentArtworkBitmap, currentArtworkKey);
        if (aiLyricsSettings != null) {
            pictureInPictureBackgroundView.setBackgroundSettings(
                    fallbackBackgroundSettings(effectiveBackgroundSettings(aiLyricsSettings.snapshot())));
        }
        pictureInPictureStage.addView(pictureInPictureBackgroundView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        View shade = new View(this);
        shade.setBackgroundColor(Color.argb(42, 4, 5, 10));
        pictureInPictureStage.addView(shade, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        if (pictureInPictureShowArtwork()) {
            if (pictureInPictureSquare()) {
                buildSquarePictureInPictureContent(pictureInPictureStage);
            } else if (pictureInPicturePortrait()) {
                buildPortraitPictureInPictureContent(pictureInPictureStage);
            } else {
                buildLandscapePictureInPictureContent(pictureInPictureStage);
            }
        } else {
            buildLyricsOnlyPictureInPictureContent(pictureInPictureStage);
        }

        updatePictureInPictureUiFromCurrentState();
        syncPictureInPictureBackgroundLayer(isVideoBackgroundMode());
    }

    private void buildLandscapePictureInPictureContent(FrameLayout page) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setPadding(dp(26), dp(18), dp(30), dp(18));
        page.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setGravity(Gravity.CENTER_HORIZONTAL);
        meta.setClipChildren(false);
        meta.setClipToPadding(false);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                0.82f
        );
        metaParams.rightMargin = dp(24);
        row.addView(meta, metaParams);

        meta.addView(flexSpacer(0.18f), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                0.18f
        ));

        pictureInPictureArtworkView = new ImageView(this);
        pictureInPictureArtworkView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pictureInPictureArtworkView.setAdjustViewBounds(false);
        pictureInPictureArtworkView.setCropToPadding(false);
        pictureInPictureArtworkView.setBackground(albumFallbackDrawable());
        clipRound(pictureInPictureArtworkView, 12);
        LinearLayout.LayoutParams artworkParams = new LinearLayout.LayoutParams(dp(150), dp(150));
        artworkParams.gravity = Gravity.CENTER_HORIZONTAL;
        meta.addView(pictureInPictureArtworkView, artworkParams);

        pictureInPictureTitleView = label("ivLyrics", 22f, Color.WHITE, AppFonts.bold(this));
        pictureInPictureTitleView.setGravity(Gravity.CENTER);
        pictureInPictureTitleView.setSingleLine(true);
        pictureInPictureTitleView.setEllipsize(TextUtils.TruncateAt.END);
        pictureInPictureTitleView.setIncludeFontPadding(true);
        pictureInPictureTitleView.setShadowLayer(dp(2), 0f, dp(1), Color.argb(145, 0, 0, 0));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        titleParams.topMargin = dp(14);
        meta.addView(pictureInPictureTitleView, titleParams);

        pictureInPictureArtistView = label(ui("status.waiting_spotify"), 15f, Color.argb(202, 255, 255, 255), AppFonts.regular(this));
        pictureInPictureArtistView.setGravity(Gravity.CENTER);
        pictureInPictureArtistView.setSingleLine(true);
        pictureInPictureArtistView.setEllipsize(TextUtils.TruncateAt.END);
        pictureInPictureArtistView.setIncludeFontPadding(true);
        pictureInPictureArtistView.setShadowLayer(dp(1.5f), 0f, dp(1), Color.argb(130, 0, 0, 0));
        LinearLayout.LayoutParams artistParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        artistParams.topMargin = dp(5);
        meta.addView(pictureInPictureArtistView, artistParams);

        meta.addView(flexSpacer(0.30f), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                0.30f
        ));

        pictureInPictureLyricsView = new LyricsView(this);
        configureLyricsViewUiText(pictureInPictureLyricsView);
        configurePictureInPictureLyricsViewFromSettings(pictureInPictureLyricsView, 0.50f);
        pictureInPictureLyricsView.setTrackDuration(currentTrack == null ? 0L : lyricsTrackDuration(currentTrack.durationMs));
        pictureInPictureLyricsView.setResult(currentLyricsResult);
        pictureInPictureLyricsView.setSupplementLoading(lyricsSupplementPronunciationLoading, lyricsSupplementTranslationLoading, lyricsTranslationRows);
        row.addView(pictureInPictureLyricsView, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                1f
        ));
    }

    private void buildPortraitPictureInPictureContent(FrameLayout page) {
        FrameLayout content = new FrameLayout(this);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        page.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        pictureInPictureLyricsView = new LyricsView(this);
        configureLyricsViewUiText(pictureInPictureLyricsView);
        configurePictureInPictureLyricsViewFromSettings(pictureInPictureLyricsView, 0.50f);
        pictureInPictureLyricsView.setTrackDuration(currentTrack == null ? 0L : lyricsTrackDuration(currentTrack.durationMs));
        pictureInPictureLyricsView.setResult(currentLyricsResult);
        pictureInPictureLyricsView.setSupplementLoading(lyricsSupplementPronunciationLoading, lyricsSupplementTranslationLoading, lyricsTranslationRows);
        FrameLayout.LayoutParams lyricsParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        lyricsParams.leftMargin = dp(18);
        lyricsParams.rightMargin = dp(18);
        lyricsParams.topMargin = dp(26 + 112 + 18);
        lyricsParams.bottomMargin = dp(18);
        content.addView(pictureInPictureLyricsView, lyricsParams);

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.setClipChildren(false);
        meta.setClipToPadding(false);
        FrameLayout.LayoutParams metaParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        metaParams.leftMargin = dp(22);
        metaParams.rightMargin = dp(22);
        metaParams.topMargin = dp(26);
        content.addView(meta, metaParams);

        pictureInPictureArtworkView = new ImageView(this);
        pictureInPictureArtworkView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pictureInPictureArtworkView.setAdjustViewBounds(false);
        pictureInPictureArtworkView.setCropToPadding(false);
        pictureInPictureArtworkView.setBackground(albumFallbackDrawable());
        clipRound(pictureInPictureArtworkView, 12);
        meta.addView(pictureInPictureArtworkView, new LinearLayout.LayoutParams(dp(112), dp(112)));

        LinearLayout textColumn = new LinearLayout(this);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        textColumn.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        );
        textParams.leftMargin = dp(16);
        meta.addView(textColumn, textParams);

        pictureInPictureTitleView = label("ivLyrics", 21f, Color.WHITE, AppFonts.bold(this));
        pictureInPictureTitleView.setGravity(Gravity.CENTER_VERTICAL);
        pictureInPictureTitleView.setSingleLine(true);
        pictureInPictureTitleView.setEllipsize(TextUtils.TruncateAt.END);
        pictureInPictureTitleView.setIncludeFontPadding(true);
        pictureInPictureTitleView.setShadowLayer(dp(2), 0f, dp(1), Color.argb(145, 0, 0, 0));
        textColumn.addView(pictureInPictureTitleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        pictureInPictureArtistView = label(ui("status.waiting_spotify"), 14f, Color.argb(202, 255, 255, 255), AppFonts.regular(this));
        pictureInPictureArtistView.setGravity(Gravity.CENTER_VERTICAL);
        pictureInPictureArtistView.setSingleLine(true);
        pictureInPictureArtistView.setEllipsize(TextUtils.TruncateAt.END);
        pictureInPictureArtistView.setIncludeFontPadding(true);
        pictureInPictureArtistView.setShadowLayer(dp(1.5f), 0f, dp(1), Color.argb(130, 0, 0, 0));
        LinearLayout.LayoutParams artistParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        artistParams.topMargin = dp(5);
        textColumn.addView(pictureInPictureArtistView, artistParams);
    }

    private void buildSquarePictureInPictureContent(FrameLayout page) {
        FrameLayout content = new FrameLayout(this);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        page.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        pictureInPictureLyricsView = new LyricsView(this);
        configureLyricsViewUiText(pictureInPictureLyricsView);
        configurePictureInPictureLyricsViewFromSettings(pictureInPictureLyricsView, 0.50f);
        pictureInPictureLyricsView.setTrackDuration(currentTrack == null ? 0L : lyricsTrackDuration(currentTrack.durationMs));
        pictureInPictureLyricsView.setResult(currentLyricsResult);
        pictureInPictureLyricsView.setSupplementLoading(lyricsSupplementPronunciationLoading, lyricsSupplementTranslationLoading, lyricsTranslationRows);
        FrameLayout.LayoutParams lyricsParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        lyricsParams.leftMargin = dp(20);
        lyricsParams.rightMargin = dp(20);
        lyricsParams.topMargin = dp(22 + 96 + 18);
        lyricsParams.bottomMargin = dp(16);
        content.addView(pictureInPictureLyricsView, lyricsParams);

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.setClipChildren(false);
        meta.setClipToPadding(false);
        FrameLayout.LayoutParams metaParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        metaParams.leftMargin = dp(24);
        metaParams.rightMargin = dp(24);
        metaParams.topMargin = dp(22);
        content.addView(meta, metaParams);

        pictureInPictureArtworkView = new ImageView(this);
        pictureInPictureArtworkView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pictureInPictureArtworkView.setAdjustViewBounds(false);
        pictureInPictureArtworkView.setCropToPadding(false);
        pictureInPictureArtworkView.setBackground(albumFallbackDrawable());
        clipRound(pictureInPictureArtworkView, 10);
        meta.addView(pictureInPictureArtworkView, new LinearLayout.LayoutParams(dp(96), dp(96)));

        LinearLayout textColumn = new LinearLayout(this);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        textColumn.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        );
        textParams.leftMargin = dp(16);
        meta.addView(textColumn, textParams);

        pictureInPictureTitleView = label("ivLyrics", 22f, Color.WHITE, AppFonts.bold(this));
        pictureInPictureTitleView.setGravity(Gravity.CENTER_VERTICAL);
        pictureInPictureTitleView.setSingleLine(true);
        pictureInPictureTitleView.setEllipsize(TextUtils.TruncateAt.END);
        pictureInPictureTitleView.setIncludeFontPadding(true);
        pictureInPictureTitleView.setShadowLayer(dp(2), 0f, dp(1), Color.argb(145, 0, 0, 0));
        textColumn.addView(pictureInPictureTitleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        pictureInPictureArtistView = label(ui("status.waiting_spotify"), 15f, Color.argb(202, 255, 255, 255), AppFonts.regular(this));
        pictureInPictureArtistView.setGravity(Gravity.CENTER_VERTICAL);
        pictureInPictureArtistView.setSingleLine(true);
        pictureInPictureArtistView.setEllipsize(TextUtils.TruncateAt.END);
        pictureInPictureArtistView.setIncludeFontPadding(true);
        pictureInPictureArtistView.setShadowLayer(dp(1.5f), 0f, dp(1), Color.argb(130, 0, 0, 0));
        LinearLayout.LayoutParams artistParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        artistParams.topMargin = dp(5);
        textColumn.addView(pictureInPictureArtistView, artistParams);
    }

    private void buildLyricsOnlyPictureInPictureContent(FrameLayout page) {
        pictureInPictureLyricsView = new LyricsView(this);
        configureLyricsViewUiText(pictureInPictureLyricsView);
        configurePictureInPictureLyricsViewFromSettings(pictureInPictureLyricsView, 0.50f);
        pictureInPictureLyricsView.setTrackDuration(currentTrack == null ? 0L : lyricsTrackDuration(currentTrack.durationMs));
        pictureInPictureLyricsView.setResult(currentLyricsResult);
        pictureInPictureLyricsView.setSupplementLoading(lyricsSupplementPronunciationLoading, lyricsSupplementTranslationLoading, lyricsTranslationRows);
        FrameLayout.LayoutParams lyricsParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        int sidePadding = pictureInPicturePortrait() ? 10 : (pictureInPictureSquare() ? 14 : 18);
        lyricsParams.leftMargin = dp(sidePadding);
        lyricsParams.rightMargin = dp(sidePadding);
        page.addView(pictureInPictureLyricsView, lyricsParams);
    }

    private boolean pictureInPicturePortrait() {
        return aiLyricsSettings != null
                && AiLyricsSettings.PIP_ORIENTATION_PORTRAIT.equals(aiLyricsSettings.snapshot().pipOrientation);
    }

    private boolean pictureInPictureSquare() {
        return aiLyricsSettings != null
                && AiLyricsSettings.PIP_ORIENTATION_SQUARE.equals(aiLyricsSettings.snapshot().pipOrientation);
    }

    private boolean pictureInPictureShowArtwork() {
        return aiLyricsSettings == null || aiLyricsSettings.snapshot().pipShowArtwork;
    }

    private int pictureInPictureStageWidthDp() {
        if (pictureInPictureSquare()) {
            return LYRICS_PIP_STAGE_SQUARE_DP;
        }
        return pictureInPicturePortrait() ? LYRICS_PIP_STAGE_HEIGHT_DP : LYRICS_PIP_STAGE_WIDTH_DP;
    }

    private int pictureInPictureStageHeightDp() {
        if (pictureInPictureSquare()) {
            return LYRICS_PIP_STAGE_SQUARE_DP;
        }
        return pictureInPicturePortrait() ? LYRICS_PIP_STAGE_WIDTH_DP : LYRICS_PIP_STAGE_HEIGHT_DP;
    }

    private FrameLayout buildLandscapeMainPage() {
        FrameLayout page = new FrameLayout(this);
        page.setPadding(dp(22), dp(16), dp(22), dp(16));
        page.setClipChildren(false);
        page.setClipToPadding(false);

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        main.setGravity(Gravity.CENTER_VERTICAL);
        main.setClipChildren(false);
        main.setClipToPadding(false);
        landscapeContentRow = main;
        page.addView(main, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout player = new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                // As ever, the buttons may use the space the page keeps clear at its lower end.
                fitLandscapeArtwork(View.MeasureSpec.getSize(widthSpec),
                        View.MeasureSpec.getSize(heightSpec) + page.getPaddingBottom() - dp(4));
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        player.setOrientation(LinearLayout.VERTICAL);
        player.setGravity(Gravity.CENTER_HORIZONTAL);
        player.setClipChildren(false);
        player.setClipToPadding(false);
        landscapePlayerPane = player;
        main.addView(player, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                0.88f
        ));

        artworkView = new ImageView(this);
        artworkView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        artworkView.setAdjustViewBounds(false);
        artworkView.setCropToPadding(false);
        artworkView.setBackground(albumFallbackDrawable());
        attachArtworkSwipe(artworkView);
        clipRound(artworkView, 20);

        int artworkSize = landscapeArtworkSize();
        LinearLayout.LayoutParams artworkParams = new LinearLayout.LayoutParams(artworkSize, artworkSize);
        artworkParams.gravity = Gravity.CENTER_HORIZONTAL;
        player.addView(flexSpacer(landscapeTopSpacerWeight()), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                landscapeTopSpacerWeight()
        ));

        landscapeHeroContainer = new LinearLayout(this);
        landscapeHeroContainer.setOrientation(LinearLayout.VERTICAL);
        landscapeHeroContainer.setGravity(Gravity.CENTER_HORIZONTAL);
        landscapeHeroContainer.setClipChildren(false);
        landscapeHeroContainer.setClipToPadding(false);
        player.addView(landscapeHeroContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        landscapeHeroContainer.addView(artworkView, artworkParams);

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setGravity(Gravity.CENTER_HORIZONTAL);
        landscapeMetaContainer = meta;
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        metaParams.gravity = Gravity.CENTER_HORIZONTAL;
        metaParams.topMargin = landscapeMetadataTopMargin(true);
        landscapeHeroContainer.addView(meta, metaParams);

        titleView = label("ivLyrics", 23f, Color.WHITE, AppFonts.bold(this));
        titleView.setGravity(Gravity.CENTER);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setMinHeight(dp(30));
        titleView.setIncludeFontPadding(true);
        titleView.setShadowLayer(dp(3), 0f, dp(1), Color.argb(150, 0, 0, 0));
        titleView.setTextColor(Color.WHITE);
        attachSpotifyMetaTap(titleView);
        LinearLayout.LayoutParams landscapeTitleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        landscapeTitleParams.gravity = Gravity.CENTER_HORIZONTAL;
        meta.addView(titleView, landscapeTitleParams);

        artistView = label(ui("status.waiting_spotify"), 15f, Color.argb(190, 255, 255, 255), AppFonts.regular(this));
        artistView.setGravity(Gravity.CENTER);
        artistView.setSingleLine(true);
        artistView.setEllipsize(TextUtils.TruncateAt.END);
        artistView.setMinHeight(dp(22));
        artistView.setIncludeFontPadding(true);
        artistView.setShadowLayer(dp(2), 0f, dp(1), Color.argb(130, 0, 0, 0));
        artistView.setTextColor(Color.argb(224, 255, 255, 255));
        attachSpotifyMetaTap(artistView);
        LinearLayout.LayoutParams artistParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        artistParams.gravity = Gravity.CENTER_HORIZONTAL;
        artistParams.topMargin = dp(4);
        meta.addView(artistView, artistParams);

        LinearLayout landscapeControls = new LinearLayout(this);
        landscapeControls.setOrientation(LinearLayout.VERTICAL);
        landscapeControls.setGravity(Gravity.CENTER_HORIZONTAL);
        landscapeControlsContainer = landscapeControls;
        player.addView(landscapeControls, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        playerProgressView = new PlayerProgressView(this);
        playerProgressView.setOnSeekListener(this::seekPlayerToPosition);
        playerProgressView.setOnPreviewListener(this::updateProgressLabels);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(42)
        );
        progressParams.leftMargin = dp(10);
        progressParams.rightMargin = dp(10);
        progressParams.topMargin = dp(2);
        progressParams.bottomMargin = dp(-10);
        landscapeControls.addView(playerProgressView, progressParams);

        LinearLayout times = new LinearLayout(this);
        times.setOrientation(LinearLayout.HORIZONTAL);
        // Playback runs from left to right in every language, like its bar and its icons.
        times.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        times.setGravity(Gravity.CENTER_VERTICAL);
        elapsedView = label("0:00", 11f, Color.argb(204, 255, 255, 255), AppFonts.regular(this));
        remainingView = label("-0:00", 11f, Color.argb(174, 255, 255, 255), AppFonts.regular(this));
        remainingView.setGravity(Gravity.END);
        times.addView(elapsedView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        times.addView(remainingView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams timesParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        timesParams.leftMargin = dp(12);
        timesParams.rightMargin = dp(12);
        landscapeControls.addView(times, timesParams);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        controls.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams controlsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(62)
        );
        controlsParams.topMargin = dp(4);
        landscapeControls.addView(controls, controlsParams);

        TransportButtonView previousButton = new TransportButtonView(this, TransportButtonView.TYPE_PREVIOUS, false);
        previousButton.setContentDescription(ui("button.prev_track"));
        previousButton.setOnClickListener(view -> runTransportCommand(() -> NowPlayingService.skipToPrevious()));
        controls.addView(previousButton, fixedControlParams(54, 10));

        playPauseButton = new TransportButtonView(this, TransportButtonView.TYPE_PLAY_PAUSE, true);
        playPauseButton.setContentDescription(ui("debug.play_pause"));
        playPauseButton.setOnClickListener(view -> runTransportCommand(() -> NowPlayingService.togglePlayback()));
        controls.addView(playPauseButton, fixedControlParams(62, 14));

        TransportButtonView nextButton = new TransportButtonView(this, TransportButtonView.TYPE_NEXT, false);
        nextButton.setContentDescription(ui("button.next_track"));
        nextButton.setOnClickListener(view -> runTransportCommand(() -> NowPlayingService.skipToNext()));
        controls.addView(nextButton, fixedControlParams(54, 10));

        player.addView(flexSpacer(landscapeBottomSpacerWeight()), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                landscapeBottomSpacerWeight()
        ));

        FrameLayout lyricsPane = new FrameLayout(this);
        landscapeLyricsPane = lyricsPane;
        LinearLayout.LayoutParams lyricsPaneParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                1.12f
        );
        lyricsPaneParams.leftMargin = dp(18);
        main.addView(lyricsPane, lyricsPaneParams);

        landscapeLyricsView = new LyricsView(this);
        configureLyricsViewUiText(landscapeLyricsView);
        landscapeLyricsView.setVerticalCenterBias(0.50f);
        landscapeLyricsView.setAutoInstrumentalBreakEnabled(aiLyricsSettings.snapshot().autoInstrumentalBreakEnabled);
        landscapeLyricsView.setInterludeLabelsEnabled(aiLyricsSettings.snapshot().interludeLabelsEnabled);
        landscapeLyricsView.setSyncedLyricsKaraokeAnimationEnabled(aiLyricsSettings.snapshot().syncedLyricsKaraokeAnimationEnabled);
        landscapeLyricsView.setKaraokeBounceEffectEnabled(aiLyricsSettings.snapshot().karaokeBounceEffectEnabled);
        landscapeLyricsView.setKaraokeExpressiveMotion(aiLyricsSettings.karaokeExpressiveMotionEnabled());
        landscapeLyricsView.setKaraokeDisplayGranularity(aiLyricsSettings.snapshot().karaokeDisplayGranularity);
        landscapeLyricsView.setJapaneseFuriganaEnabled(aiLyricsSettings.snapshot().japaneseFuriganaEnabled);
        landscapeLyricsView.setTypographySettings(aiLyricsSettings.snapshot().typography);
        landscapeLyricsView.setLyricTextAlignment(aiLyricsSettings.snapshot().lyricsTextAlignment);
        landscapeLyricsView.setOnSeekListener(this::seekToPosition);
        landscapeLyricsView.setTrackDuration(currentTrack == null ? 0L : lyricsTrackDuration(currentTrack.durationMs));
        landscapeLyricsView.setResult(currentLyricsResult);
        landscapeLyricsView.setSupplementLoading(lyricsSupplementPronunciationLoading, lyricsSupplementTranslationLoading, lyricsTranslationRows);
        FrameLayout.LayoutParams landscapeLyricsParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        landscapeLyricsParams.leftMargin = dp(2);
        landscapeLyricsParams.rightMargin = dp(10);
        lyricsPane.addView(landscapeLyricsView, landscapeLyricsParams);

        landscapeLyricsProviderAttributionView = createLyricsProviderAttributionView(true);
        FrameLayout.LayoutParams attributionParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
        );
        attributionParams.leftMargin = dp(12);
        attributionParams.rightMargin = dp(12);
        attributionParams.bottomMargin = dp(8);
        lyricsPane.addView(landscapeLyricsProviderAttributionView.container, attributionParams);
        updateLyricsProviderAttribution(currentLyricsResult);

        landscapeLyricsSupplementLoadingIndicator = createLyricsSupplementLoadingIndicator();
        FrameLayout.LayoutParams loadingParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(28),
                Gravity.END | Gravity.TOP
        );
        loadingParams.topMargin = dp(8);
        loadingParams.setMarginEnd(dp(18));
        lyricsPane.addView(landscapeLyricsSupplementLoadingIndicator, loadingParams);
        setLoadingIndicatorVisible(
                landscapeLyricsSupplementLoadingIndicator,
                lyricsSupplementPronunciationLoading || lyricsSupplementTranslationLoading || lyricsSupplementFuriganaLoading,
                false
        );

        ImageButton menuButton = iconButton(R.drawable.ic_more_horizontal, 44, 18, Color.WHITE, Color.TRANSPARENT, ui("settings.title"));
        landscapeMenuButton = menuButton;
        menuButton.setOnClickListener(view -> showSettingsPanel(true));
        FrameLayout.LayoutParams menuParams = new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.END | Gravity.TOP);
        menuParams.topMargin = dp(8);
        page.addView(menuButton, menuParams);

        applyLandscapeControlsAutoHideSetting();
        applyLandscapeNoLyricsLayout(false);
        return page;
    }

    private boolean isLandscapeLayout() {
        if (IvLyricsBridge.isEmbedded(this)) return false;
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private boolean isLandscapeTabletLayout() {
        Configuration configuration = getResources().getConfiguration();
        return isLandscapeLayout() && configuration.smallestScreenWidthDp >= 600;
    }

    private boolean shouldCenterLandscapePlayerForNoLyrics() {
        return isLandscapeLayout()
                && aiLyricsSettings != null
                && aiLyricsSettings.snapshot().landscapeCenterNoLyrics
                && !lyricsLookupInFlight
                && !hasRenderableLyrics(currentLyricsResult);
    }

    private boolean hasRenderableLyrics(LyricsResult result) {
        return result != null && result.lines != null && !result.lines.isEmpty();
    }

    private void applyLandscapeNoLyricsLayout(boolean animate) {
        if (landscapePlayerPane == null || landscapeLyricsPane == null || landscapeContentRow == null) {
            return;
        }
        boolean centerPlayer = shouldCenterLandscapePlayerForNoLyrics();
        landscapeContentRow.setGravity(centerPlayer ? Gravity.CENTER : Gravity.CENTER_VERTICAL);

        ViewGroup.LayoutParams rawPlayerParams = landscapePlayerPane.getLayoutParams();
        if (rawPlayerParams instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams playerParams = (LinearLayout.LayoutParams) rawPlayerParams;
            if (centerPlayer) {
                playerParams.width = Math.min(
                        getResources().getDisplayMetrics().widthPixels - dp(44),
                        dp(isLandscapeTabletLayout() ? 720 : 560)
                );
                playerParams.weight = 0f;
            } else {
                playerParams.width = 0;
                playerParams.weight = 0.88f;
            }
            playerParams.gravity = Gravity.CENTER;
            landscapePlayerPane.setLayoutParams(playerParams);
        }

        ViewGroup.LayoutParams rawLyricsParams = landscapeLyricsPane.getLayoutParams();
        if (rawLyricsParams instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lyricsParams = (LinearLayout.LayoutParams) rawLyricsParams;
            lyricsParams.width = 0;
            lyricsParams.weight = centerPlayer ? 0f : 1.12f;
            lyricsParams.leftMargin = centerPlayer ? 0 : dp(18);
            landscapeLyricsPane.setLayoutParams(lyricsParams);
        }

        setLandscapeLyricsPaneVisible(!centerPlayer, animate);
    }

    private void setLandscapeLyricsPaneVisible(boolean visible, boolean animate) {
        if (landscapeLyricsPane == null) {
            return;
        }
        landscapeLyricsPane.animate().cancel();
        if (visible) {
            if (landscapeLyricsPane.getVisibility() != View.VISIBLE) {
                landscapeLyricsPane.setAlpha(animate ? 0f : 1f);
                landscapeLyricsPane.setVisibility(View.VISIBLE);
            }
            if (animate) {
                landscapeLyricsPane.animate().alpha(1f).setDuration(180L).start();
            }
            return;
        }
        if (animate && landscapeLyricsPane.getVisibility() == View.VISIBLE) {
            landscapeLyricsPane.animate()
                    .alpha(0f)
                    .setDuration(140L)
                    .withEndAction(() -> {
                        if (landscapeLyricsPane != null) {
                            landscapeLyricsPane.setVisibility(View.GONE);
                            landscapeLyricsPane.setAlpha(1f);
                        }
                    })
                    .start();
        } else {
            landscapeLyricsPane.setVisibility(View.GONE);
            landscapeLyricsPane.setAlpha(1f);
        }
    }

    private int landscapeArtworkSize() {
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        boolean tablet = isLandscapeTabletLayout();
        float heightFraction = tablet ? 0.53f : 0.45f;
        float widthFraction = tablet ? 0.28f : 0.23f;
        int size = Math.min(
                Math.round(metrics.heightPixels * heightFraction),
                Math.round(metrics.widthPixels * widthFraction)
        );
        return Math.max(dp(tablet ? 190 : 132), size);
    }

    /** The cover gives way in a low window. The buttons under it were cut off by the edge of the screen. */
    private void fitLandscapeArtwork(int width, int room) {
        int exact = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        int free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        landscapeMetaContainer.measure(exact, free);
        landscapeControlsContainer.measure(exact, free);
        // Counted with the buttons, also while they are hidden, so that the cover keeps its size.
        int below = landscapeMetadataTopMargin(true) + landscapeMetaContainer.getMeasuredHeight()
                + landscapeControlsContainer.getMeasuredHeight();
        int size = Math.min(landscapeArtworkSize(), Math.max(dp(72), room - below));
        ViewGroup.LayoutParams params = artworkView.getLayoutParams();
        if (params.height == size) return;
        params.width = params.height = size;
        artworkView.forceLayout();
        landscapeHeroContainer.forceLayout();
    }

    @SuppressWarnings("deprecation")
    private void applySystemBarsForOrientation() {
        Window window = getWindow();
        if (window == null) {
            return;
        }
        if (isPictureInPictureUiActive()) {
            return;
        }
        // Setup is a regular form. Keep Android navigation available, including in landscape;
        // entering immersive mode here also adds an unnecessary first-launch system tutorial.
        if (isSpotifySetupPanelVisible()) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            window.setNavigationBarColor(settingsPalette().bg);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && window.getInsetsController() != null) {
                window.getInsetsController().show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
            }
            applySettingsStatusBarAppearance();
            return;
        }
        window.setNavigationBarColor(Color.rgb(17, 18, 22));
        // A turned motion stage is a landscape screen inside an upright window.
        boolean landscape = isLandscapeLayout() || motionStageTurn != 0;
        View decorView = window.getDecorView();
        if (landscape) {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            decorView.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            );
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController controller = window.getInsetsController();
                if (controller != null) {
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                }
            }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            decorView.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            );
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController controller = window.getInsetsController();
                if (controller != null) {
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.show(WindowInsets.Type.statusBars());
                    controller.hide(WindowInsets.Type.navigationBars());
                }
            }
        }
        applySettingsStatusBarAppearance();
    }

    private boolean landscapeControlsAutoHideEnabled() {
        return isLandscapeLayout()
                && aiLyricsSettings != null
                && aiLyricsSettings.snapshot().landscapeAutoHideControls
                // A screen reader takes the touches that bring hidden controls back.
                && (onboardingAccessibilityManager == null || !onboardingAccessibilityManager.isTouchExplorationEnabled());
    }

    private void applyLandscapeControlsAutoHideSetting() {
        handler.removeCallbacks(landscapeControlsAutoHideRunnable);
        if (!landscapeControlsAutoHideEnabled() || isSettingsPanelVisible()) {
            setLandscapeControlsVisible(true, false);
            return;
        }
        setLandscapeControlsVisible(true, false);
        scheduleLandscapeControlsAutoHide();
    }

    private boolean handleLandscapeControlTouch(MotionEvent event) {
        if (!landscapeControlsAutoHideEnabled()) {
            consumeLandscapeRevealGesture = false;
            return false;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            boolean wasHidden = !landscapeControlsVisible;
            boolean hitHiddenControl = wasHidden && isTouchInsideLandscapeHiddenControls(event);
            setLandscapeControlsVisible(true, true);
            handler.removeCallbacks(landscapeControlsAutoHideRunnable);
            consumeLandscapeRevealGesture = hitHiddenControl;
            return hitHiddenControl;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            scheduleLandscapeControlsAutoHide();
            boolean consume = consumeLandscapeRevealGesture;
            consumeLandscapeRevealGesture = false;
            return consume;
        }
        return consumeLandscapeRevealGesture;
    }

    private void scheduleLandscapeControlsAutoHide() {
        handler.removeCallbacks(landscapeControlsAutoHideRunnable);
        if (!landscapeControlsAutoHideEnabled() || isSettingsPanelVisible()) {
            return;
        }
        handler.postDelayed(landscapeControlsAutoHideRunnable, 2800L);
    }

    private boolean isTouchInsideLandscapeHiddenControls(MotionEvent event) {
        return isTouchInsideView(event, landscapeControlsContainer)
                || isTouchInsideView(event, landscapeMenuButton);
    }

    private boolean isTouchInsideView(MotionEvent event, View view) {
        if (view == null) {
            return false;
        }
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        float rawX = event.getRawX();
        float rawY = event.getRawY();
        return rawX >= location[0]
                && rawX <= location[0] + view.getWidth()
                && rawY >= location[1]
                && rawY <= location[1] + view.getHeight();
    }

    private void setLandscapeControlsVisible(boolean visible, boolean animate) {
        landscapeControlsVisible = visible;
        setAutoHideViewVisible(landscapeControlsContainer, visible, animate);
        setAutoHideViewVisible(landscapeMenuButton, visible, animate);
        updateLandscapeHeroForControls(visible, animate);
    }

    private void updateLandscapeHeroForControls(boolean controlsVisible, boolean animate) {
        if (!isLandscapeLayout()) {
            return;
        }
        float heroTranslationY = controlsVisible ? 0f : dp(42);
        float artworkScale = controlsVisible ? 1f : 1.08f;
        long duration = controlsVisible ? 180L : 260L;
        updateLandscapeMetadataGap(controlsVisible);

        if (landscapeHeroContainer != null) {
            landscapeHeroContainer.animate().cancel();
            if (animate) {
                landscapeHeroContainer.animate()
                        .translationY(heroTranslationY)
                        .setDuration(duration)
                        .start();
            } else {
                landscapeHeroContainer.setTranslationY(heroTranslationY);
            }
        }
        if (artworkView != null) {
            artworkView.animate().cancel();
            if (animate) {
                artworkView.animate()
                        .scaleX(artworkScale)
                        .scaleY(artworkScale)
                        .setDuration(duration)
                        .start();
            } else {
                artworkView.setScaleX(artworkScale);
                artworkView.setScaleY(artworkScale);
            }
        }
    }

    private int landscapeMetadataTopMargin(boolean controlsVisible) {
        if (isLandscapeTabletLayout()) {
            return dp(controlsVisible ? 24 : 34);
        }
        return dp(controlsVisible ? 12 : 24);
    }

    private float landscapeTopSpacerWeight() {
        return isLandscapeTabletLayout() ? 0.42f : 0.38f;
    }

    private float landscapeBottomSpacerWeight() {
        return isLandscapeTabletLayout() ? 0.26f : 0.24f;
    }

    private void updateLandscapeMetadataGap(boolean controlsVisible) {
        if (landscapeMetaContainer == null) {
            return;
        }
        ViewGroup.LayoutParams rawParams = landscapeMetaContainer.getLayoutParams();
        if (!(rawParams instanceof LinearLayout.LayoutParams)) {
            return;
        }
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) rawParams;
        int nextTopMargin = landscapeMetadataTopMargin(controlsVisible);
        if (params.topMargin == nextTopMargin) {
            return;
        }
        params.topMargin = nextTopMargin;
        params.gravity = Gravity.CENTER_HORIZONTAL;
        landscapeMetaContainer.setLayoutParams(params);
    }

    private void setAutoHideViewVisible(View view, boolean visible, boolean animate) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        view.setEnabled(visible);
        if (visible) {
            view.setVisibility(View.VISIBLE);
            if (animate) {
                view.animate().alpha(1f).setDuration(150L).start();
            } else {
                view.setAlpha(1f);
            }
            return;
        }
        if (animate) {
            view.animate()
                    .alpha(0f)
                    .setDuration(230L)
                    .withEndAction(() -> {
                        if (!landscapeControlsVisible) {
                            view.setVisibility(View.INVISIBLE);
                        }
                    })
                    .start();
        } else {
            view.setAlpha(0f);
            view.setVisibility(View.INVISIBLE);
        }
    }

    private FrameLayout buildLyricsPage() {
        FrameLayout page = new FrameLayout(this);

        View lyricsShade = new View(this);
        lyricsBackgroundShade = lyricsShade;
        lyricsShade.setBackgroundColor(Color.argb(54, 6, 7, 12));
        page.addView(lyricsShade, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        lyricsPageContent = content;
        lyricsPageContentTopPaddingPx = dp(LYRICS_PAGE_TOP_PADDING_EXPANDED_DP);
        content.setPadding(dp(24), lyricsPageContentTopPaddingPx, dp(24), dp(22));
        page.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        FrameLayout header = new FrameLayout(this);
        content.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        header.setMinimumHeight(dp(66));

        View handle = new View(this);
        handle.setBackground(roundDrawable(Color.argb(82, 255, 255, 255), dp(1.5f)));
        FrameLayout.LayoutParams handleParams = new FrameLayout.LayoutParams(dp(42), dp(3), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        header.addView(handle, handleParams);

        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams metaRowParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
        );
        metaRow.setMinimumHeight(dp(54));
        header.addView(metaRow, metaRowParams);

        LinearLayout lyricsMeta = new LinearLayout(this);
        lyricsMeta.setOrientation(LinearLayout.VERTICAL);
        lyricsMeta.setGravity(Gravity.CENTER_VERTICAL);
        metaRow.addView(lyricsMeta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        lyricsTitleView = label("ivLyrics", 19f, Color.WHITE, AppFonts.bold(this));
        lyricsTitleView.setSingleLine(true);
        lyricsTitleView.setEllipsize(TextUtils.TruncateAt.END);
        lyricsTitleView.setIncludeFontPadding(true);
        LinearLayout.LayoutParams lyricsTitleParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lyricsTitleParams.leftMargin = IvLyricsBridge.isEmbedded(this) ? 0 : dp(5);
        lyricsMeta.addView(lyricsTitleView, lyricsTitleParams);

        LinearLayout lyricsSubtitleRow = new LinearLayout(this);
        lyricsSubtitleRow.setOrientation(LinearLayout.HORIZONTAL);
        lyricsSubtitleRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams subtitleRowParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subtitleRowParams.topMargin = dp(3);
        subtitleRowParams.leftMargin = IvLyricsBridge.isEmbedded(this) ? 0 : dp(5);
        lyricsMeta.addView(lyricsSubtitleRow, subtitleRowParams);

        lyricsArtistView = label(ui("status.waiting_spotify"), 14f, Color.argb(190, 255, 255, 255), AppFonts.regular(this));
        lyricsArtistView.setSingleLine(true);
        lyricsArtistView.setEllipsize(TextUtils.TruncateAt.END);
        lyricsArtistView.setIncludeFontPadding(true);
        lyricsSubtitleRow.addView(lyricsArtistView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        lyricsContributorView = label("", 9f, Color.argb(118, 255, 255, 255), AppFonts.regular(this));
        lyricsContributorView.setSingleLine(true);
        lyricsContributorView.setEllipsize(TextUtils.TruncateAt.END);
        lyricsContributorView.setIncludeFontPadding(true);
        lyricsContributorView.setVisibility(View.GONE);
        LinearLayout.LayoutParams lyricsContributorParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lyricsContributorParams.leftMargin = dp(8);
        lyricsSubtitleRow.addView(lyricsContributorView, lyricsContributorParams);
        ImageButton settings = lyricsToolbarButton(LyricsToolbarIcon.MORE, ui("settings.title"));
        settings.setTag("lyrics.settings");
        settings.setOnClickListener(view -> showSettingsPanel(true));
        LinearLayout.LayoutParams settingsParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        settingsParams.leftMargin = dp(8);
        metaRow.addView(settings, settingsParams);
        attachLyricsMetaSwipe(lyricsTitleView);
        attachLyricsMetaSwipe(lyricsArtistView);

        // The status floats over the upper edge of the lyrics: a row of its own pushed the line being sung down
        // when it came and back up when it went.
        FrameLayout lyricsArea = new FrameLayout(this);
        lyricsSupplementLoadingIndicator = createLyricsSupplementLoadingIndicator();
        setLoadingIndicatorVisible(
                lyricsSupplementLoadingIndicator,
                lyricsSupplementPronunciationLoading || lyricsSupplementTranslationLoading || lyricsSupplementFuriganaLoading,
                false
        );

        lyricsView = new LyricsView(this);
        configureLyricsViewUiText(lyricsView);
        lyricsView.setVerticalCenterBias(0.42f);
        lyricsView.setAutoInstrumentalBreakEnabled(aiLyricsSettings.snapshot().autoInstrumentalBreakEnabled);
        lyricsView.setInterludeLabelsEnabled(aiLyricsSettings.snapshot().interludeLabelsEnabled);
        lyricsView.setSyncedLyricsKaraokeAnimationEnabled(aiLyricsSettings.snapshot().syncedLyricsKaraokeAnimationEnabled);
        lyricsView.setKaraokeBounceEffectEnabled(aiLyricsSettings.snapshot().karaokeBounceEffectEnabled);
        lyricsView.setKaraokeExpressiveMotion(aiLyricsSettings.karaokeExpressiveMotionEnabled());
        lyricsView.setKaraokeDisplayGranularity(aiLyricsSettings.snapshot().karaokeDisplayGranularity);
        lyricsView.setJapaneseFuriganaEnabled(aiLyricsSettings.snapshot().japaneseFuriganaEnabled);
        lyricsView.setTypographySettings(aiLyricsSettings.snapshot().typography);
        lyricsView.setLyricTextAlignment(aiLyricsSettings.snapshot().lyricsTextAlignment);
        lyricsView.setOnSeekListener(this::seekToPosition);
        lyricsArea.addView(lyricsView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        lyricsArea.addView(lyricsSupplementLoadingIndicator, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(28), Gravity.START | Gravity.TOP));
        LinearLayout.LayoutParams lyricsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        );
        lyricsParams.topMargin = dp(16);
        content.addView(lyricsArea, lyricsParams);

        lyricsProviderAttributionView = createLyricsProviderAttributionView(false);
        LinearLayout.LayoutParams attributionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        attributionParams.gravity = Gravity.CENTER_HORIZONTAL;
        attributionParams.topMargin = dp(4);
        View footerAccessory = IvLyricsBridge.isEmbedded(this) ? createLyricsFooterAccessory() : null;
        // Attribution in the middle, the pronunciation-first toggle on the left and an optional
        // host control (the Spotify module's vocal control) on the right.
        FrameLayout footer = new FrameLayout(this);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerParams.topMargin = attributionParams.topMargin;
        content.addView(footer, footerParams);
        FrameLayout.LayoutParams creditParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        creditParams.leftMargin = dp(52);
        creditParams.rightMargin = dp(52);
        footer.addView(lyricsProviderAttributionView.container, creditParams);
        pronunciationFirstButton = new PronunciationFirstButton(this);
        pronunciationFirstButton.setListener(this::togglePronunciationFirst);
        footer.addView(pronunciationFirstButton, new FrameLayout.LayoutParams(
                dp(44), dp(44), Gravity.LEFT | Gravity.CENTER_VERTICAL));
        if (footerAccessory != null) {
            footer.addView(footerAccessory, new FrameLayout.LayoutParams(
                    dp(44), dp(44), Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        }
        updateLyricsProviderAttribution(currentLyricsResult);
        updatePronunciationFirstButton(currentLyricsResult);

        attachPageSwipe(header, false, false);
        return page;
    }

    private ImageButton lyricsToolbarButton(int icon, String description) {
        ImageButton button = new ImageButton(this);
        button.setImageDrawable(new LyricsToolbarIcon(icon));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setMinimumWidth(dp(46));
        button.setMinimumHeight(dp(46));
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.argb(36, 255, 255, 255)),
                roundDrawable(Color.argb(12, 255, 255, 255), dp(14)),
                roundDrawable(Color.WHITE, dp(14))
        ));
        button.setContentDescription(description);
        button.setTooltipText(description);
        makeRemoteFocusable(button);
        return button;
    }

    private FrameLayout buildInAppBrowserPage() {
        FrameLayout page = new FrameLayout(this);
        page.setBackgroundColor(Color.TRANSPARENT);
        page.setClickable(true);

        inAppBrowserSheet = new FrameLayout(this);
        inAppBrowserSheet.setBackground(topRoundDrawable(inAppBrowserBackgroundColor(), dp(24)));
        clipTopRoundView(inAppBrowserSheet, 24);
        FrameLayout.LayoutParams sheetParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        sheetParams.topMargin = inAppBrowserSheetTopMarginPx();
        page.addView(inAppBrowserSheet, sheetParams);
        page.setOnApplyWindowInsetsListener((view, insets) -> {
            inAppBrowserTopInsetPx = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? insets.getInsets(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()).top
                    : insets.getSystemWindowInsetTop();
            updateInAppBrowserSheetLayout();
            return insets;
        });
        page.requestApplyInsets();

        // The WebView comes with the first page opened here. One left from replaced content goes with it.
        detachFromParent(inAppBrowserWebView);
        destroyInAppBrowserWebView();

        inAppBrowserLoadingView = buildInAppBrowserLoadingView();
        inAppBrowserLoadingView.setVisibility(View.GONE);
        inAppBrowserSheet.addView(inAppBrowserLoadingView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        inAppBrowserHandleTouchTarget = new FrameLayout(this);
        inAppBrowserHandleTouchTarget.setBackgroundColor(Color.TRANSPARENT);
        FrameLayout.LayoutParams handleTargetParams = new FrameLayout.LayoutParams(
                dp(110),
                dp(34),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        inAppBrowserSheet.addView(inAppBrowserHandleTouchTarget, handleTargetParams);
        attachInAppBrowserSwipe(inAppBrowserHandleTouchTarget);

        inAppBrowserHandleView = new View(this);
        inAppBrowserHandleView.setBackground(roundDrawable(inAppBrowserHandleColor(), dp(1.5f)));
        FrameLayout.LayoutParams handleParams = new FrameLayout.LayoutParams(dp(42), dp(3), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        handleParams.topMargin = dp(12);
        inAppBrowserHandleTouchTarget.addView(inAppBrowserHandleView, handleParams);
        return page;
    }

    /** The browser's page, beneath its loading view and drag handle. */
    private void addInAppBrowserWebView() {
        inAppBrowserWebView = new AccessibleWebView(this);
        inAppBrowserWebView.setBackgroundColor(inAppBrowserBackgroundColor());
        inAppBrowserWebView.setHapticFeedbackEnabled(false);
        inAppBrowserWebView.setOnLongClickListener(view -> true);
        WebSettings settings = inAppBrowserWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSafeBrowsingEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        attachInAppBrowserContentSwipe(inAppBrowserWebView);
        inAppBrowserWebView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null || !request.isForMainFrame()) {
                    return false;
                }
                String url = request.getUrl().toString();
                if (consumeCreatorPrivacyLoginRedirect(url)) {
                    return true;
                }
                if (creatorPrivacyLoginInProgress && isCreatorPrivacyLoginWebUrl(url)) {
                    return false;
                }
                return shouldOpenBrowserNavigationExternally(url);
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (consumeCreatorPrivacyLoginRedirect(url)) {
                    return true;
                }
                if (creatorPrivacyLoginInProgress && isCreatorPrivacyLoginWebUrl(url)) {
                    return false;
                }
                return shouldOpenBrowserNavigationExternally(url);
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                showInAppBrowserLoading(true);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                injectInAppBrowserProfileCss(view, url);
                handler.postDelayed(() -> showInAppBrowserLoading(false), 80L);
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                // Every WebView of the process shares one renderer (Spotify's, in the module). Handled,
                // so Android does not kill the app.
                if (view == inAppBrowserWebView) {
                    replaceDeadInAppBrowserWebView();
                }
                return true;
            }
        });
        inAppBrowserSheet.addView(inAppBrowserWebView, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
    }

    /**
     * The browser page's renderer died. Its WebView is released and a new one takes its place for the
     * next page; an open browser closes, as its page is gone (which also ends a Discord login).
     */
    private void replaceDeadInAppBrowserWebView() {
        AccessibleWebView dead = inAppBrowserWebView;
        inAppBrowserWebView = null;
        detachFromParent(dead);
        dead.destroy();
        if (isFinishing() || isDestroyed() || inAppBrowserSheet == null) {
            return;
        }
        addInAppBrowserWebView();
        showInAppBrowserLoading(false);
        showInAppBrowser(false);
    }

    /** The controls of the playing song, built for the place that is about to show them. */
    private LinearLayout ensureTrackPanel(SettingsKit kit) {
        if (lyricsLanguageSettingsPanel == null || trackPanelKit != kit) {
            if (lyricsLanguageSettingsPanel != null) detachFromParent(lyricsLanguageSettingsPanel);
            trackPanelKit = kit;
            lyricsLanguageSettingsPanel = buildLyricsLanguageSettingsPanel();
            updateLyricsLanguageSettingsUi();
            applyUiDirection(lyricsLanguageSettingsPanel);
        }
        return lyricsLanguageSettingsPanel;
    }

    private LinearLayout buildLyricsLanguageSettingsPanel() {
        SettingsKit kit = trackPanelKit;
        LinearLayout panel = kit.vertical();
        panel.addView(buildPlayerModeRow(), matchWrap());

        lyricsPopupTabButtonsContainer = new LinearLayout(this);
        lyricsPopupTabButtonsContainer.setOrientation(LinearLayout.HORIZONTAL);
        lyricsPopupTabButtonsContainer.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView tabScrollView = new HorizontalScrollView(this);
        tabScrollView.setHorizontalScrollBarEnabled(false);
        tabScrollView.setFillViewport(false);
        tabScrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        tabScrollView.addView(lyricsPopupTabButtonsContainer, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        panel.addView(tabScrollView, topMargin(matchWrap(), dp(12)));
        addLyricsPopupTabButton(LYRICS_POPUP_TAB_LANGUAGE, ui("lyrics.tab.language"));
        addLyricsPopupTabButton(LYRICS_POPUP_TAB_SYNC, ui("lyrics.tab.sync"));
        addLyricsPopupTabButton(LYRICS_POPUP_TAB_VIDEO, ui("lyrics.tab.video"));
        addLyricsPopupTabButton(LYRICS_POPUP_TAB_BACKGROUND, ui("lyrics.tab.background"));
        addLyricsPopupTabButton(LYRICS_POPUP_TAB_LRCLIB, ui("section.lyrics_providers"));

        lyricsLanguageSettingsContent = buildLyricsLanguageContent();
        panel.addView(lyricsLanguageSettingsContent, topMargin(matchWrap(), dp(12)));
        lyricsSyncSettingsContent = buildLyricsSyncSettingsContent();
        panel.addView(lyricsSyncSettingsContent, topMargin(matchWrap(), dp(12)));
        videoSyncSettingsContent = buildVideoSyncSettingsContent();
        panel.addView(videoSyncSettingsContent, topMargin(matchWrap(), dp(12)));
        lyricsBackgroundSettingsContent = buildLyricsBackgroundSettingsContent();
        panel.addView(lyricsBackgroundSettingsContent, topMargin(matchWrap(), dp(12)));
        lyricsManualSearchContent = buildLyricsManualSearchContent();
        panel.addView(lyricsManualSearchContent, topMargin(matchWrap(), dp(12)));
        switchLyricsPopupTab(activeLyricsPopupTab);
        return panel;
    }

    private LinearLayout buildLyricsLanguageContent() {
        SettingsKit kit = trackPanelKit;
        LinearLayout content = kit.vertical();
        LinearLayout rule = kit.group();
        sourceLanguageSelectButton = kit.valueRow(ui("lyrics.rule.track_language"));
        makeRemoteFocusable(sourceLanguageSelectButton);
        sourceLanguageSelectButton.setOnClickListener(view -> showLyricsSourceLanguagePopup(sourceLanguageSelectButton));
        rule.addView(sourceLanguageSelectButton, matchWrap());
        languageTranslationSwitch = kit.toggle(ui("lyrics.translation"), null);
        languageTranslationSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            updateSelectedLanguageRuleStatusFromUi();
            saveLyricsLanguageRuleAndRefresh();
        });
        languagePronunciationSwitch = kit.toggle(ui("lyrics.pronunciation"), null);
        languagePronunciationSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            updateSelectedLanguageRuleStatusFromUi();
            saveLyricsLanguageRuleAndRefresh();
        });
        for (Switch toggle : new Switch[]{languageTranslationSwitch, languagePronunciationSwitch}) {
            makeRemoteFocusable(toggle);
            rule.addView(toggle, matchWrap());
        }
        content.addView(rule, matchWrap());
        // The switches apply to every song in this language, so the language is named right under them.
        selectedLanguageRuleView = kit.rowDescription("");
        selectedLanguageRuleView.setPaddingRelative(dp(20), dp(10), dp(20), 0);
        content.addView(selectedLanguageRuleView, matchWrap());

        LinearLayout actions = kit.group();
        lyricsRegenerateButton = kit.actionRow(ui("lyrics.regenerate_supplements"), null, SettingsKit.ACTION_NORMAL);
        makeRemoteFocusable(lyricsRegenerateButton);
        lyricsRegenerateButton.setOnClickListener(view -> requestAiLyrics(true));
        actions.addView(lyricsRegenerateButton, matchWrap());
        culturalAnnotationRegenerateButton = kit.actionRow(
                ui("tmi.regenerate") + " · " + ui("loading.cultural_annotations"), null, SettingsKit.ACTION_NORMAL);
        makeRemoteFocusable(culturalAnnotationRegenerateButton);
        culturalAnnotationRegenerateButton.setOnClickListener(view -> requestCulturalAnnotations(true));
        actions.addView(culturalAnnotationRegenerateButton, matchWrap());
        content.addView(actions, topMargin(matchWrap(), dp(14)));
        return content;
    }

    // 24-unit stroked outlines, drawn like the settings icons.
    private static final String PLAYER_MODE_ICON_PIP =
            "M4.5 5h15A1.5 1.5 0 0 1 21 6.5v11a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 17.5v-11A1.5 1.5 0 0 1 4.5 5ZM12 12h6v4h-6z";
    private static final String PLAYER_MODE_ICON_VINYL =
            "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Zm0 6.6a2.4 2.4 0 1 0 0 4.8 2.4 2.4 0 0 0 0-4.8ZM6.6 12A5.4 5.4 0 0 1 12 6.6";
    private static final String PLAYER_MODE_ICON_MOTION =
            "M2.5 9H7M2.5 12.5h3M2.5 16H7M9.5 19 14.8 5h1.4l5.3 14M11.4 14.5h8.2";

    /**
     * What the page can turn into: picture-in-picture and LP mode (standalone app) and motion
     * lyrics. The row heads the track panel, so it is in the menu a long press on the title opens
     * as well as in the current-track settings.
     */
    private LinearLayout buildPlayerModeRow() {
        boolean embedded = IvLyricsBridge.isEmbedded(this);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        pipModeTile = null;
        vinylModeTile = null;
        if (!embedded) {
            pipModeTile = playerModeTile(PLAYER_MODE_ICON_PIP, "PiP", ui("pip.open_lyrics"), true,
                    view -> enterLyricsPictureInPicture());
            addPlayerModeTile(row, pipModeTile);
            vinylModeTile = playerModeTile(PLAYER_MODE_ICON_VINYL, ui("vinyl.mode"), null, true,
                    view -> openPlayerMode(false));
            addPlayerModeTile(row, vinylModeTile);
        }
        // On its own (the Spotify module) the entry is an ordinary one-line button.
        motionModeTile = playerModeTile(PLAYER_MODE_ICON_MOTION, ui("motion.mode"), null, !embedded,
                view -> openPlayerMode(true));
        addPlayerModeTile(row, motionModeTile);
        playerModeRow = row;
        updatePlayerModeRow();
        return row;
    }

    private void addPlayerModeTile(LinearLayout row, View tile) {
        // Tiles share the row evenly and are as tall as the tallest label makes one of them.
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (row.getChildCount() > 0) {
            params.setMarginStart(dp(8));
        }
        row.addView(tile, params);
    }

    /** stacked puts the icon above the label; otherwise it stands beside it. */
    private View playerModeTile(String iconPath, String label, String description, boolean stacked,
                                View.OnClickListener open) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER);
        tile.setMinimumHeight(dp(stacked ? 76 : 56));
        tile.setPadding(dp(8), dp(stacked ? 14 : 6), dp(8), dp(stacked ? 12 : 6));
        SettingsKit kit = trackPanelKit;
        tile.setBackground(kit.pressable(kit.rect(kit.p.surface, 18f), 18f));
        tile.setContentDescription(description == null || description.isEmpty() ? label : description);
        makeRemoteFocusable(tile);
        tile.setClickable(true);
        SettingsKit.buttonRole(tile);
        tile.setOnClickListener(open);

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new SettingsKit.SvgIcon(iconPath, kit.p.text, dp(24), 1.7f));
        tile.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));

        TextView text = kit.text(label, stacked ? 13f : 16f, kit.p.text, kit.regular);
        text.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        text.setGravity(Gravity.CENTER);
        text.setLineSpacing(dp(1), 1f);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (stacked) {
            textParams.topMargin = dp(6);
        } else {
            textParams.setMarginStart(dp(8));
        }
        tile.addView(text, textParams);
        return tile;
    }

    /** A mode that cannot open now is dimmed, and tapping it says why. Motion lyrics follows the system's animation setting. */
    private void updatePlayerModeRow() {
        if (playerModeRow == null) {
            return;
        }
        boolean hasTrack = currentTrack != null && currentTrack.hasUsableMetadata();
        if (pipModeTile != null) {
            pipModeTile.setAlpha(supportsLyricsPictureInPicture() ? 1f : 0.45f);
        }
        if (vinylModeTile != null) {
            vinylModeTile.setAlpha(hasTrack ? 1f : 0.45f);
        }
        boolean motion = MotionPreferences.animationsEnabled(this);
        if (motionModeTile != null) {
            motionModeTile.setVisibility(motion ? View.VISIBLE : View.GONE);
            motionModeTile.setAlpha(motionLyricsUnavailableMessage() == null ? 1f : 0.45f);
        }
        playerModeRow.setVisibility(motion || pipModeTile != null ? View.VISIBLE : View.GONE);
    }

    /** Opens LP mode or motion lyrics from the track panel, closing the menu or the settings showing it. */
    private void openPlayerMode(boolean motion) {
        String unavailable = motion ? motionLyricsUnavailableMessage()
                : currentTrack == null || !currentTrack.hasUsableMetadata() ? ui("status.waiting_current_track") : null;
        if (unavailable != null) {
            Toast.makeText(this, unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        dismissLyricsMetaTip();
        dismissLyricsMetaMenuPopup();
        if (isSettingsPanelVisible()) {
            showSettingsPanel(false);
        }
        if (motion) {
            showMotionLyricsMode(true);
        } else {
            showVinylMode(true);
        }
    }

    private LinearLayout buildLyricsSyncSettingsContent() {
        SettingsKit kit = trackPanelKit;
        LinearLayout content = kit.vertical();
        LinearLayout group = kit.group();
        lyricsSyncOffsetDescriptionView = kit.rowDescription("");
        lyricsSyncOffsetValueView = offsetRow(group, ui("lyrics.sync.title"), lyricsSyncOffsetDescriptionView,
                ui("lyrics.sync.reset"), this::adjustCurrentTrackSyncOffset, () -> setCurrentTrackSyncOffset(0, false));
        globalSyncOffsetDescriptionView = kit.rowDescription(ui("lyrics.global_sync.help"));
        globalSyncOffsetValueView = offsetRow(group, ui("lyrics.global_sync.title"), globalSyncOffsetDescriptionView,
                ui("lyrics.global_sync.reset"), this::adjustGlobalSyncOffset, () -> setGlobalSyncOffset(0, false));
        bluetoothSyncOffsetDescriptionView = kit.rowDescription("");
        bluetoothSyncOffsetValueView = offsetRow(group, ui("lyrics.bluetooth_sync.title"), bluetoothSyncOffsetDescriptionView,
                ui("lyrics.bluetooth_sync.reset"), this::adjustCurrentBluetoothSyncOffset, () -> setCurrentBluetoothSyncOffset(0, false));
        content.addView(group, matchWrap());
        return content;
    }

    /**
     * One timing offset: its name, the current value with a way back to zero, the steps in one row and what
     * it applies to. Returns the value's view, whose tag is the reset button.
     */
    private TextView offsetRow(LinearLayout group, String title, TextView description, String resetLabel,
                               OffsetAdjuster adjuster, Runnable reset) {
        SettingsKit kit = trackPanelKit;
        LinearLayout row = kit.vertical();
        row.setPaddingRelative(dp(20), dp(8), dp(20), dp(16));
        row.setClipToPadding(false);
        LinearLayout head = kit.horizontal();
        head.setMinimumHeight(dp(48));
        head.addView(kit.rowLabel(title), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView value = kit.text("", 17f, kit.p.accentText, kit.semi);
        value.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        value.setFontFeatureSettings("tnum");
        LinearLayout.LayoutParams valueParams = SettingsKit.wrap();
        valueParams.setMarginStart(dp(10));
        head.addView(value, valueParams);
        ImageButton clear = kit.iconButton("reset", resetLabel, 20f);
        clear.setImageDrawable(kit.icon("reset", kit.p.text2, 20f));
        makeRemoteFocusable(clear);
        clear.setOnClickListener(view -> reset.run());
        head.addView(clear, new LinearLayout.LayoutParams(dp(48), dp(48)));
        value.setTag(clear);
        showOffset(value, "", false);
        // The icon, not its touch target, ends where the row ends. The line reaches into the padding for that,
        // because a button that sticks out of its parent is not touchable there.
        LinearLayout.LayoutParams headParams = matchWrap();
        headParams.setMarginEnd(-dp(14));
        row.addView(head, headParams);
        // The steps stand like a number line, from later to earlier, in every language.
        SettingsKit.ColumnsLayout steps = kit.columns(6, 48f, 4f);
        steps.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (int delta : new int[]{-100, -50, -10, 10, 50, 100}) {
            Button step = kit.button((delta > 0 ? "+" : "−") + Math.abs(delta), SettingsKit.BUTTON_NORMAL, null);
            step.setPadding(dp(2), dp(10), dp(2), dp(10));
            step.setTextSize(14f);
            step.setMinWidth(0);
            step.setMinimumWidth(0);
            step.setContentDescription(title + ", " + offsetDeltaLabel(delta));
            makeRemoteFocusable(step);
            step.setOnClickListener(view -> adjuster.adjust(delta));
            steps.addView(step);
        }
        row.addView(steps, topMargin(matchWrap(), dp(4)));
        row.addView(description, topMargin(matchWrap(), dp(12)));
        group.addView(row, matchWrap());
        return value;
    }

    private void showOffset(TextView value, String text, boolean resettable) {
        value.setText(text);
        View clear = (View) value.getTag();
        clear.setVisibility(resettable ? View.VISIBLE : View.GONE);
        ((View) clear.getParent()).setPaddingRelative(0, 0, resettable ? 0 : dp(14), 0);
    }

    private LinearLayout buildVideoSyncSettingsContent() {
        SettingsKit kit = trackPanelKit;
        LinearLayout content = kit.vertical();
        LinearLayout group = kit.group();
        Button chooseVideo = kit.actionRow(ui("video.choose"), null, SettingsKit.ACTION_NORMAL);
        makeRemoteFocusable(chooseVideo);
        chooseVideo.setOnClickListener(view -> showVideoSelectionDialog());
        group.addView(chooseVideo, matchWrap());
        videoSyncOffsetDescriptionView = kit.rowDescription("");
        videoSyncOffsetValueView = offsetRow(group, ui("lyrics.video_sync.title"), videoSyncOffsetDescriptionView,
                ui("lyrics.video_sync.reset"), this::adjustCurrentVideoSyncOffset, () -> setCurrentVideoSyncOffset(0, true));
        videoTimingShareButton = kit.actionRow(ui("video.share_timing"), null, SettingsKit.ACTION_NORMAL);
        makeRemoteFocusable(videoTimingShareButton);
        videoTimingShareButton.setOnClickListener(view -> shareCurrentVideoTiming());
        // Sharing needs the Discord account, which the Google Play build leaves out.
        if (!DistributionChannel.isGooglePlay(this)) {
            group.addView(videoTimingShareButton, matchWrap());
        }
        content.addView(group, matchWrap());
        return content;
    }

    private LinearLayout buildLyricsBackgroundSettingsContent() {
        SettingsKit kit = trackPanelKit;
        LinearLayout content = kit.vertical();
        LinearLayout group = kit.group();
        content.addView(group, matchWrap());
        lyricsTrackBackgroundOverrideSwitch = kit.toggle(ui("lyrics.background.override"), null);
        makeRemoteFocusable(lyricsTrackBackgroundOverrideSwitch);
        lyricsTrackBackgroundOverrideSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            String trackKey = currentBackgroundTrackKey();
            if (trackKey.isEmpty()) {
                suppressSettingsEvents = true;
                lyricsTrackBackgroundOverrideSwitch.setChecked(false);
                suppressSettingsEvents = false;
                showSavedToast(ui("toast.current_track_missing"));
                return;
            }
            if (isChecked) {
                if (aiLyricsSettings.trackBackgroundSettings(trackKey) == null) {
                    aiLyricsSettings.setTrackBackgroundSettings(trackKey, aiLyricsSettings.snapshot().background);
                }
            } else {
                aiLyricsSettings.clearTrackBackgroundSettings(trackKey);
            }
            SettingsMotion.layoutChange(lyricsBackgroundSettingsContent);
            updateLyricsBackgroundSettingsUi(true);
            applyBackgroundSettings(aiLyricsSettings.snapshot());
            resizeLyricsMetaMenuPopupForActiveTab(false);
        });
        group.addView(lyricsTrackBackgroundOverrideSwitch, matchWrap());

        // Without a background of its own the song follows the settings, so there is nothing to adjust.
        lyricsBackgroundDetails = kit.group();
        content.addView(lyricsBackgroundDetails, topMargin(matchWrap(), dp(10)));
        List<SettingsKit.Option> modes = new ArrayList<>();
        for (AiLyricsSettings.BackgroundMode mode : AiLyricsSettings.BACKGROUND_MODES) {
            modes.add(new SettingsKit.Option(mode.id, backgroundModeLabel(mode.id), backgroundModeDescription(mode.id))
                    .visual(kit.modeVisual(backgroundModeVisual(mode.id), Color.rgb(30, 58, 138))));
        }
        lyricsBackgroundModeChoice = kit.tiles(modes, AiLyricsSettings.BACKGROUND_MODE_GRADIENT, 4,
                mode -> editTrackBackground(current -> new AiLyricsSettings.BackgroundSettings(mode, current.brightness,
                        current.blur, current.noise, current.reduceMotion, current.solidColor, current.videoScale)));
        focusableItems(lyricsBackgroundModeChoice);
        LinearLayout modeRow = kit.vertical();
        modeRow.setPaddingRelative(dp(12), dp(12), dp(12), dp(8));
        modeRow.addView(lyricsBackgroundModeChoice.view, matchWrap());
        lyricsBackgroundDetails.addView(modeRow, matchWrap());

        SettingsKit.Range videoScale = kit.range(100, 180, 1, 1, "%", ui("setting.video_scale"), 100);
        lyricsBackgroundVideoScaleSeekBar = videoScale.seekBar;
        videoScale.listener = (value, commit) -> {
            if (commit) editTrackBackground(current -> new AiLyricsSettings.BackgroundSettings(current.mode, current.brightness,
                    current.blur, current.noise, current.reduceMotion, current.solidColor, value));
        };
        lyricsBackgroundVideoScaleGroup = kit.rangeRow(ui("setting.video_scale"), null, videoScale);
        lyricsBackgroundDetails.addView(lyricsBackgroundVideoScaleGroup, matchWrap());

        lyricsBackgroundSolidColorGroup = kit.inlineRow(ui("field.solid_color"), null, buildLyricsBackgroundSolidColorControl());
        lyricsBackgroundDetails.addView(lyricsBackgroundSolidColorGroup, matchWrap());

        SettingsKit.Range brightness = kit.range(0, 100, 1, 1, "%", ui("setting.brightness"), 30);
        lyricsBackgroundBrightnessSeekBar = brightness.seekBar;
        brightness.listener = (value, commit) -> {
            if (commit) editTrackBackground(current -> new AiLyricsSettings.BackgroundSettings(current.mode, value,
                    current.blur, current.noise, current.reduceMotion, current.solidColor, current.videoScale));
        };
        lyricsBackgroundDetails.addView(kit.rangeRow(ui("setting.brightness"), null, brightness), matchWrap());

        SettingsKit.Range blur = kit.range(0, 100, 1, 1, "%", ui("setting.blur"), 20);
        lyricsBackgroundBlurSeekBar = blur.seekBar;
        blur.listener = (value, commit) -> {
            if (commit) editTrackBackground(current -> new AiLyricsSettings.BackgroundSettings(current.mode, current.brightness,
                    value, current.noise, current.reduceMotion, current.solidColor, current.videoScale));
        };
        lyricsBackgroundDetails.addView(kit.rangeRow(ui("setting.blur"), null, blur), matchWrap());

        lyricsBackgroundNoiseSwitch = kit.toggle(ui("setting.noise"), null);
        lyricsBackgroundNoiseSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                editTrackBackground(current -> new AiLyricsSettings.BackgroundSettings(current.mode, current.brightness,
                        current.blur, isChecked, current.reduceMotion, current.solidColor, current.videoScale)));
        lyricsBackgroundReduceMotionSwitch = kit.toggle(ui("setting.reduce_motion"), null);
        lyricsBackgroundReduceMotionSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                editTrackBackground(current -> new AiLyricsSettings.BackgroundSettings(current.mode, current.brightness,
                        current.blur, current.noise, isChecked, current.solidColor, current.videoScale)));
        for (Switch toggle : new Switch[]{lyricsBackgroundNoiseSwitch, lyricsBackgroundReduceMotionSwitch}) {
            makeRemoteFocusable(toggle);
            lyricsBackgroundDetails.addView(toggle, matchWrap());
        }
        for (SeekBar slider : new SeekBar[]{lyricsBackgroundVideoScaleSeekBar, lyricsBackgroundBrightnessSeekBar, lyricsBackgroundBlurSeekBar}) {
            makeRemoteFocusable(slider);
        }
        return content;
    }

    private void editTrackBackground(java.util.function.UnaryOperator<AiLyricsSettings.BackgroundSettings> change) {
        if (suppressSettingsEvents || aiLyricsSettings == null) {
            return;
        }
        AiLyricsSettings.BackgroundSettings current = editableTrackBackgroundSettings();
        if (current != null) saveCurrentTrackBackgroundSettings(change.apply(current), true);
    }

    private LinearLayout buildLyricsManualSearchContent() {
        SettingsKit kit = trackPanelKit;
        LinearLayout content = kit.vertical();
        LinearLayout source = kit.group();
        trackLyricsProviderRow = kit.valueRow(ui("section.lyrics_providers"));
        makeRemoteFocusable(trackLyricsProviderRow);
        trackLyricsProviderRow.setOnClickListener(view -> showTrackLyricsProviderDialog());
        source.addView(trackLyricsProviderRow, matchWrap());
        Button importLyrics = kit.actionRow(ui("lyrics.local.import"), ui("lyrics.local.description"), SettingsKit.ACTION_NORMAL);
        makeRemoteFocusable(importLyrics);
        importLyrics.setOnClickListener(view -> chooseLocalLyrics());
        source.addView(importLyrics, matchWrap());
        Button removeLyrics = kit.actionRow(ui("lyrics.local.remove"), null, SettingsKit.ACTION_DANGER);
        makeRemoteFocusable(removeLyrics);
        removeLyrics.setOnClickListener(view -> removeLocalLyrics());
        source.addView(removeLyrics, matchWrap());
        content.addView(source, matchWrap());

        content.addView(kit.sectionHeader(ui("lyrics.lrclib_search.title"), ui("lyrics.lrclib_search.desc")),
                topMargin(matchWrap(), dp(24)));
        LinearLayout search = kit.group();
        LinearLayout form = kit.vertical();
        form.setPaddingRelative(dp(20), dp(16), dp(20), dp(18));
        lyricsManualSearchTitleInput = kit.field(ui("lyrics.lrclib_search.title_hint"), false, false);
        lyricsManualSearchTitleInput.setContentDescription(ui("lyrics.lrclib_search.field_title"));
        form.addView(lyricsManualSearchTitleInput, matchWrap());
        lyricsManualSearchArtistInput = kit.field(ui("lyrics.lrclib_search.artist_hint"), false, false);
        lyricsManualSearchArtistInput.setContentDescription(ui("lyrics.lrclib_search.field_artist"));
        form.addView(lyricsManualSearchArtistInput, topMargin(matchWrap(), dp(8)));
        Button searchButton = kit.button(ui("lyrics.lrclib_search.button"), SettingsKit.BUTTON_PRIMARY, null);
        makeRemoteFocusable(searchButton);
        searchButton.setOnClickListener(view -> performManualLrclibSearch());
        form.addView(searchButton, topMargin(matchWrap(), dp(12)));
        search.addView(form, matchWrap());
        lyricsManualSearchStatusView = kit.text("", 14f, kit.p.text2, kit.regular);
        lyricsManualSearchStatusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        search.addView(kit.statusLine(lyricsManualSearchStatusView), matchWrap());
        content.addView(search, matchWrap());
        lyricsManualSearchResultsContainer = kit.group();
        content.addView(lyricsManualSearchResultsContainer, topMargin(matchWrap(), dp(10)));

        populateManualLrclibSearchDefaults(false);
        setManualLrclibStatus(ui("lyrics.lrclib_search.ready"));
        return content;
    }

    private void updateTrackLyricsProviderRow() {
        if (trackLyricsProviderRow == null || lyricsProviderSettings == null) return;
        String selected = currentTrack == null || !currentTrack.hasUsableMetadata() ? ""
                : lyricsProviderSettings.providerForTrack(currentTrack.stableKey());
        trackLyricsProviderRow.setValue(optionLabel(trackLyricsProviderOptions(), selected == null ? "" : selected));
    }

    private List<SettingsKit.Option> trackLyricsProviderOptions() {
        List<SettingsKit.Option> options = new ArrayList<>();
        options.add(new SettingsKit.Option("", ui("label.auto")));
        for (LyricsProviderSettings.Provider provider : LyricsProviderSettings.PROVIDERS) {
            options.add(new SettingsKit.Option(provider.id, provider.label));
        }
        return options;
    }

    @SuppressWarnings("deprecation")
    private void chooseLocalLyrics() {
        if (currentTrack == null || !currentTrack.hasUsableMetadata()) {
            showSavedToast(ui("toast.current_track_missing"));
            return;
        }
        localLyricsImportKey = currentTrack.stableKey();
        localLyricsImportDuration = currentTrack.durationMs;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        // Many document providers label .lrc as application/octet-stream.
        intent.setType("*/*");
        try { startActivityForResult(intent, IMPORT_LYRICS_REQUEST); }
        catch (ActivityNotFoundException error) {
            localLyricsImportKey = null;
            showSavedToast(ui("lyrics.local.error"));
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != IMPORT_LYRICS_REQUEST) return;
        final String key = localLyricsImportKey;
        final long duration = localLyricsImportDuration;
        localLyricsImportKey = null;
        if (resultCode != RESULT_OK || data == null || data.getData() == null || key == null) return;
        final Uri uri = data.getData();
        final LocalLyricsStore store = new LocalLyricsStore(this);
        final long generation = store.beginImport(key);
        new Thread(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                String name = uri.getLastPathSegment();
                try (android.database.Cursor cursor = getContentResolver().query(uri,
                        new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
                }
                if (name == null || !name.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(lrc|txt)$")) {
                    throw new IOException("Choose LRC or TXT");
                }
                if (input == null) throw new IOException("File unavailable");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (output.size() + count > LocalLyricsStore.MAX_BYTES) throw new IOException("File too large");
                    output.write(buffer, 0, count);
                }
                String text = LocalLyricsStore.decode(output.toByteArray());
                LocalLyricsStore.parse(text, duration); // Validate before replacing a previous import.
                if (!store.saveIfCurrent(key, text, generation)) return;
                handler.post(() -> {
                    if (isFinishing() || isDestroyed() || !store.isCurrentImport(key, generation)) return;
                    showSavedToast(ui("lyrics.local.saved"));
                });
            } catch (Exception error) {
                handler.post(() -> {
                    if (!isFinishing() && !isDestroyed() && store.isCurrentImport(key, generation)) {
                        showSavedToast(ui("lyrics.local.error"));
                    }
                });
            }
        }, "ivLyrics-import").start();
    }

    private void removeLocalLyrics() {
        if (currentTrack == null || !currentTrack.hasUsableMetadata()) {
            showSavedToast(ui("toast.current_track_missing"));
            return;
        }
        final String key = currentTrack.stableKey();
        SettingsSheet.confirm(this, trackPanelKit, ui("lyrics.local.remove"), currentTrack.title,
                ui("button.cancel"), true, () -> {
                    try {
                        new LocalLyricsStore(this).remove(key);
                        showSavedToast(ui("lyrics.local.removed"));
                    } catch (IOException error) { showSavedToast(ui("lyrics.local.error")); }
                });
    }

    private LinearLayout buildDebugPanel() {
        SettingsKit kit = newSettingsKit(SettingsPalette.DARK);
        ScrollView upper = new ScrollView(this);
        upper.setVerticalScrollBarEnabled(false);
        LinearLayout panel = new LinearLayout(this) {
            /** In a short window or with large text the controls scroll, so that the log keeps a place. */
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = View.MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
                upper.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                int room = View.MeasureSpec.getSize(heightSpec) - getPaddingTop() - getPaddingBottom() - dp(48 + 160);
                upper.getLayoutParams().height = Math.max(dp(80), Math.min(upper.getMeasuredHeight(), room));
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(kit.p.bg);
        panel.setVisibility(View.GONE);
        // Touches must not reach the player underneath.
        panel.setOnTouchListener((view, event) -> true);
        panel.setPadding(dp(20), dp(12), dp(20), dp(20));
        panel.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(20) + insets.getSystemWindowInsetLeft(), dp(12) + insets.getSystemWindowInsetTop(),
                    dp(20) + insets.getSystemWindowInsetRight(), dp(20) + insets.getSystemWindowInsetBottom());
            return insets;
        });

        LinearLayout header = kit.horizontal();
        TextView title = kit.text(ui("debug.title"), 24f, kit.p.text, kit.bold);
        SettingsKit.heading(title);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton closeButton = makeRemoteFocusable(kit.iconButton("close", ui("button.close"), 24f));
        closeButton.setOnClickListener(view -> toggleDebugPanel());
        header.addView(closeButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        panel.addView(header, matchWrap());

        LinearLayout state = kit.vertical();
        upper.addView(state, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(upper, matchWrap());
        sourceView = kit.text("", 14f, kit.p.text, kit.semi);
        state.addView(sourceView, topMargin(matchWrap(), dp(12)));
        statusView = kit.text("", 13.5f, kit.p.text2, kit.regular);
        statusView.setLineSpacing(dp(3), 1f);
        state.addView(statusView, topMargin(matchWrap(), dp(6)));
        debugProgressView = kit.text("0:00 / 0:00", 13.5f, kit.p.text3, kit.regular);
        state.addView(debugProgressView, topMargin(matchWrap(), dp(6)));

        if (!IvLyricsBridge.isEmbedded(this)) {
            permissionButton = debugButton(kit, ui("debug.permission"), this::openMediaPermissionSettings);
            state.addView(permissionButton, topMargin(matchWrap(), dp(14)));
        }
        SettingsKit.ButtonRow controls = kit.buttonRow();
        controls.addView(debugButton(kit, ui("debug.previous"), () -> runTransportCommand(NowPlayingService::skipToPrevious)));
        controls.addView(debugButton(kit, ui("debug.play_pause"), () -> runTransportCommand(NowPlayingService::togglePlayback)));
        controls.addView(debugButton(kit, ui("debug.next"), () -> runTransportCommand(NowPlayingService::skipToNext)));
        state.addView(controls, topMargin(matchWrap(), dp(14)));
        state.addView(debugButton(kit, ui("debug.refresh"), () -> NowPlayingService.requestRefresh(this)),
                topMargin(matchWrap(), dp(10)));

        TextView logTitle = kit.text(ui("debug.log"), 14.5f, kit.p.text2, kit.semi);
        panel.addView(logTitle, topMargin(matchWrap(), dp(22)));
        logScrollView = new ScrollView(this);
        logScrollView.setFillViewport(false);
        logScrollView.setBackground(kit.rect(kit.p.surface, 16f));
        logScrollView.setClipToOutline(true);
        logScrollView.setPadding(dp(16), dp(14), dp(16), dp(14));
        logView = kit.text(ui("debug.log_waiting"), 11.5f, kit.p.text2, Typeface.MONOSPACE);
        logView.setLineSpacing(dp(2), 1f);
        logView.setTextIsSelectable(true);
        logScrollView.addView(logView, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        panel.addView(logScrollView, topMargin(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f), dp(10)));
        return panel;
    }

    private Button debugButton(SettingsKit kit, String label, Runnable action) {
        Button button = makeRemoteFocusable(kit.button(label, SettingsKit.BUTTON_NORMAL, null));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    /**
     * The settings screen, built when it is first needed. Most visits to the lyrics never open it, and its
     * pages hold more views than the rest of this Activity together.
     */
    private FrameLayout ensureSettingsPanel() {
        if (settingsPanel == null && rootView != null) {
            settingsPanel = buildSettingsPanel();
            rootView.addView(settingsPanel, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            settingsPanel.requestApplyInsets();
        }
        return settingsPanel;
    }

    /** Forgets the controls of pages that are gone, so nothing reads or fills a page nobody can see. */
    private void clearSettingsPageViews() {
        settingsMenuPages.clear();
        settingsMenuSections.clear();
        settingsSections.clear();
        settingsSearchEntries.clear();
        settingsConditionalRows.clear();
        settingsSectionPreviews.clear();
        settingsHomeSummaries.clear();
        previewItemChips.clear();
        typographySizeRanges.clear();
        typographyWeightChoices.clear();
        typographyValueViews.clear();
        typographyRows.clear();
        speakerColorSwatches.clear();
        settingsHomePage = null;
        settingsHomeMenus = null;
        settingsHomeArtwork = null;
        settingsHomeTrack = null;
        settingsSearchInput = null;
        settingsSearchResults = null;
        settingsScrollView = null;
        settingsPreviewHost = null;
        settingsPreviewView = null;
        settingsLyricsProviderBody = null;
        settingsAiProviderBody = null;
        currentTrackSettingsSummary = null;
        uiLanguageSelectButton = outputLanguageSelectButton = pronunciationNotationRow = titleTapRow = null;
        karaokeMotionStyleRow = culturalAnnotationFontRow = culturalAnnotationVinylFontRow = null;
        metadataTranslationSwitch = japaneseFuriganaSwitch = preferLyricsTypeFirstSwitch = preferSyncDataProviderSwitch = null;
        lyricsLookupChain = aiTranslationOwnerView = aiPronunciationOwnerView = aiSettingsStatusView = null;
        aiResearchRow = null;
        aiLanguageLink = null;
        lrclibPlaybackEndpointInput = null;
        lyricsProviderList = aiProviderList = null;
        clearAiProviderDetails();
        culturalAnnotationsSwitch = null;
        culturalAnnotationColumnChoice = null;
        culturalAnnotationStandardColumn = culturalAnnotationVinylColumn = null;
        culturalAnnotationFontSizeSeekBar = culturalAnnotationFontWeightSeekBar = culturalAnnotationOpacitySeekBar = null;
        culturalAnnotationVinylFontSizeSeekBar = culturalAnnotationVinylFontWeightSeekBar = culturalAnnotationVinylOpacitySeekBar = null;
        lyricsAlignmentChoice = videoFallbackChoice = videoAspectChoice = backgroundModeChoice = typographyGroupChoice = null;
        typographyMainList = typographyLyricsList = null;
        useSyncCreatorSpeakerColorsSwitch = videoEdgeToEdgeSwitch = backgroundNoiseSwitch = backgroundReduceMotionSwitch = null;
        backgroundArtworkFixedSwitch = playerCardBackgroundSwitch = null;
        backgroundVideoScaleSeekBar = backgroundBrightnessSeekBar = backgroundBlurSeekBar = null;
        backgroundSolidColorSwatch = backgroundSolidColorGroup = backgroundVideoScaleGroup = backgroundSolidModeVisual = null;
        backgroundSolidColorValueView = null;
        landscapeShowOriginalSwitch = landscapeShowArtworkSwitch = showLyricsNotFoundSwitch = null;
        autoInstrumentalBreakSwitch = interludeLabelsSwitch = syncedLyricsKaraokeSwitch = karaokeBounceSwitch = null;
        syncedPronunciationSwitch = pronunciationFillSwitch = null;
        karaokeDisplayGranularityChoice = null;
        keepScreenOnSwitch = albumArtOpenLpSwitch = landscapeAutoHideControlsSwitch = landscapeCenterNoLyricsSwitch = null;
        pipShowArtworkSwitch = null;
        pipOrientationChoice = pipLyricsAlignmentChoice = null;
        pipLyricsSizeSeekBar = null;
        vinylAnimationsSwitch = vinylTrackChangesSwitch = vinylCenterRotationSwitch = vinylLyricsSwitch = vinylSimplifiedTitleSwitch = null;
        vinylAlbumSizeSeekBar = vinylRecordSizeSeekBar = vinylRotationSpeedSeekBar = vinylTonearmSizeSeekBar = null;
        vinylTonearmStyleChoice = vinylTonearmFinishChoice = null;
        updateStatusView = creatorPrivacyStatusView = cloudSettingsStatusView = null;
        creatorPrivacyAccountButton = creatorPrivacyRefreshButton = null;
        cloudSettingsRefreshButton = cloudSettingsUploadButton = cloudSettingsApplyButton = cloudSettingsDeleteButton = null;
        creatorProfilePrivacySwitch = null;
        spotifyDetectionPermissionButton = overlayPermissionButton = null;
        spotifyClientIdInput = spotifyClientSecretInput = null;
    }

    /** The direction of the app's own language, which may differ from the system's. */
    private int uiDirection() {
        return TextUtils.getLayoutDirectionFromLocale(Locale.forLanguageTag(aiLyricsSettings.snapshot().uiLang));
    }

    /**
     * Turns a finished view tree in the direction of the app's own language. It happens at once and not at
     * the next measure: when the padding of a parent changed in the same frame, Android would settle the
     * paddings of new children before their direction.
     */
    private void applyUiDirection(View root) {
        root.setLayoutDirection(View.LAYOUT_DIRECTION_INHERIT);
        root.setLayoutDirection(uiDirection());
    }

    private FrameLayout buildSettingsPanel() {
        dismissLyricsMetaMenuPopup();
        SettingsPalette palette = settingsPalette();
        settingsKit = newSettingsKit(palette);
        settingsKit.onChange = this::onSettingsControlChanged;
        clearSettingsPageViews();
        // Decide from the configuration up front so the first layout of a short window (landscape,
        // split screen) already keeps the preview in the page; onMeasure below still follows later changes.
        settingsPreviewInline = getResources().getConfiguration().screenHeightDp < 600;
        settingsPageMargin = dp(14);

        FrameLayout panel = new FrameLayout(this) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent event) {
                settingsTouchedAtMs = SystemClock.uptimeMillis();
                return super.dispatchTouchEvent(event);
            }

            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                settingsTouchedAtMs = SystemClock.uptimeMillis();
                return super.dispatchKeyEvent(event);
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                // A short window (landscape, split screen, large text) keeps the live preview in the
                // page instead of pinning it above the scroll area. Decide before the children are
                // measured so the very first layout at a new size is already right.
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    boolean inline = MeasureSpec.getSize(heightMeasureSpec) < dp(600);
                    if (inline != settingsPreviewInline) {
                        settingsPreviewInline = inline;
                        placeSettingsPreviewHost();
                    }
                }
                // Rows stay a readable width in a wide window.
                int width = MeasureSpec.getSize(widthMeasureSpec);
                if (settingsShell != null) width -= settingsShell.getPaddingLeft() + settingsShell.getPaddingRight();
                int margin = Math.max(dp(14), (width - dp(620)) / 2);
                if (margin != settingsPageMargin) {
                    settingsPageMargin = margin;
                    applySettingsPageSpacing();
                }
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        };
        panel.setVisibility(View.GONE);
        SettingsKit.noAutofill(panel);
        panel.setBackgroundColor(palette.bg);
        // Touches on empty parts of the panel must not reach the player underneath.
        panel.setOnTouchListener((view, event) -> true);

        LinearLayout shell = settingsKit.vertical();
        settingsShell = shell;
        panel.addView(shell, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout nav = buildSettingsNavBar();
        shell.addView(nav, matchWrap());
        nav.setOnApplyWindowInsetsListener((view, insets) -> {
            int topInset = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? insets.getInsets(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()).top
                    : insets.getSystemWindowInsetTop();
            int left = insets.getSystemWindowInsetLeft();
            int right = insets.getSystemWindowInsetRight();
            int bottom = insets.getSystemWindowInsetBottom();
            int keyboard = 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                left = safe.left;
                right = safe.right;
                bottom = safe.bottom;
                keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom;
            }
            // Pages scroll behind the navigation bar; the keyboard takes its height off the window.
            shell.setPadding(left, 0, right, keyboard);
            settingsPageBottomInset = keyboard > 0 ? 0 : bottom;
            applySettingsPageSpacing();
            view.setPaddingRelative(dp(4), topInset + dp(4), dp(8), dp(4));
            return insets;
        });
        settingsNavDivider = new View(this);
        settingsNavDivider.setBackgroundColor(palette.line);
        settingsNavDivider.setAlpha(0f);
        shell.addView(settingsNavDivider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        settingsPageHost = new FrameLayout(this) {
            /** The new page while a touch that began before it had come in goes on. */
            private ScrollView early;

            /** Such a touch may already scroll the page, but the second half of a double tap must not press a row of it. */
            @Override public boolean dispatchTouchEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    early = event.getEventTime() < settingsPageSettledAt ? settingsScrollView : null;
                }
                return early != null ? early.onTouchEvent(event) : super.dispatchTouchEvent(event);
            }
        };
        shell.addView(settingsPageHost, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        settingsHomePage = buildSettingsHomePage();
        settingsScrollView = settingsPageScroll(settingsHomePage);
        showSettingsRoute(settingsRoute, true);
        applyUiDirection(panel);
        return panel;
    }

    /** One page: it scrolls, keeps its own position and slides in and out as a whole. */
    private LinearLayout newSettingsPage() {
        LinearLayout frame = settingsKit.vertical();
        frame.setVisibility(View.GONE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout page = settingsKit.vertical();
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setOnScrollChangeListener((view, scrollX, scrollY, oldX, oldY) -> {
            if (view == settingsScrollView) onSettingsScrolled(scrollY);
        });
        frame.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        settingsPageHost.addView(frame, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applySettingsPageSpacing(page);
        return page;
    }

    private static ScrollView settingsPageScroll(View page) {
        return page == null ? null : (ScrollView) page.getParent();
    }

    private static ViewGroup settingsPageFrame(View page) {
        return page == null ? null : (ViewGroup) page.getParent().getParent();
    }

    private void applySettingsPageSpacing() {
        applySettingsPageSpacing(settingsHomePage);
        for (LinearLayout page : settingsMenuPages.values()) applySettingsPageSpacing(page);
        if (settingsPreviewHost != null) spaceSettingsPreviewHost();
    }

    private void applySettingsPageSpacing(LinearLayout page) {
        if (page == null) return;
        page.setPadding(settingsPageMargin, dp(2), settingsPageMargin, dp(40) + settingsPageBottomInset);
    }

    /** The page behind a route, built the first time it is shown. */
    private LinearLayout settingsPage(String route) {
        if (SETTINGS_ROUTE_HOME.equals(route)) return settingsHomePage;
        LinearLayout page = settingsMenuPages.get(route);
        if (page != null || settingsPageHost == null) return page;
        boolean embedded = IvLyricsBridge.isEmbedded(this);
        switch (route == null ? "" : route) {
            case SETTINGS_TAB_CURRENT_TRACK: buildCurrentTrackSettingsMenu(); break;
            case SETTINGS_TAB_GENERAL: buildGeneralSettingsMenu(); break;
            case SETTINGS_TAB_PROVIDERS: buildProvidersSettingsMenu(); break;
            case SETTINGS_TAB_AI: buildAiSettingsMenu(); break;
            case SETTINGS_TAB_APPEARANCE: buildAppearanceSettingsMenu(); break;
            case SETTINGS_TAB_LYRICS: buildBehaviorSettingsMenu(); break;
            case SETTINGS_TAB_PLAYER: buildPlayerSettingsMenu(); break;
            case SETTINGS_TAB_VINYL: if (!embedded) buildVinylSettingsMenu(); break;
            case SETTINGS_TAB_SYSTEM: buildSystemSettingsMenu(); break;
            case SETTINGS_ROUTE_LYRICS_PROVIDER: buildLyricsProviderPage(); break;
            case SETTINGS_ROUTE_AI_PROVIDER: buildAiProviderPage(); break;
            default: return null;
        }
        settingsBuildingMenu = "";
        settingsBuildingSection = "";
        page = settingsMenuPages.get(route);
        if (page != null) {
            // Only the new page's own fields: another page may hold text that is still being typed.
            if (SETTINGS_ROUTE_AI_PROVIDER.equals(route)) populateProviderFields();
            if (SETTINGS_TAB_SYSTEM.equals(route)) populateSpotifyCredentialInputs(aiLyricsSettings.snapshot());
            if (SETTINGS_TAB_PROVIDERS.equals(route)) populateLrclibEndpoint();
            if (SETTINGS_TAB_AI.equals(route)) showAiReadiness();
            updateSettingsControls();
            applyUiDirection(settingsPageFrame(page));
        }
        return page;
    }

    /**
     * Builds one page the listener has not opened yet, and the next one a moment later, for as long as the
     * settings are open and nothing on them moves. Opening a page then only has to show it.
     */
    private void prebuildNextSettingsPage() {
        handler.removeCallbacks(settingsPrebuild);
        if (!isSettingsPanelVisible() || settingsPanelClosing) return;
        long wait = SETTINGS_QUIET_MS - (SystemClock.uptimeMillis() - settingsTouchedAtMs);
        if (wait > 0L) {
            handler.postDelayed(settingsPrebuild, wait);
            return;
        }
        for (String menuId : SETTINGS_MENUS) {
            if (settingsMenuPages.containsKey(menuId)) continue;
            LinearLayout page = settingsPage(menuId);
            if (page == null) continue;
            if (settingsPreviewHost == null) placeSettingsPreviewHost(menuId);
            // Laid out once unseen, its text is ready too.
            View frame = settingsPageFrame(page);
            frame.setVisibility(View.INVISIBLE);
            frame.postOnAnimation(() -> frame.post(() -> {
                if (frame.getVisibility() == View.INVISIBLE) frame.setVisibility(View.GONE);
            }));
            handler.postDelayed(settingsPrebuild, 60L);
            return;
        }
    }

    /** A settings search looks through every page, so it needs all of them. */
    private void ensureAllSettingsPages() {
        for (String menuId : SETTINGS_MENUS) settingsPage(menuId);
        settingsPage(SETTINGS_ROUTE_AI_PROVIDER);
    }

    // ------------------------------------------------------------------ settings navigation

    private SettingsKit newSettingsKit(SettingsPalette palette) {
        return new SettingsKit(this, palette, currentUiLanguageTag());
    }

    private SettingsPalette settingsPalette() {
        return SettingsPalette.forTheme(getSharedPreferences(SETTINGS_UI_PREFS, MODE_PRIVATE)
                .getString(KEY_SETTINGS_THEME, SettingsPalette.THEME_DARK));
    }

    private LinearLayout buildSettingsNavBar() {
        SettingsKit kit = settingsKit;
        LinearLayout nav = kit.horizontal();
        nav.setMinimumHeight(dp(56));
        nav.setPaddingRelative(dp(4), statusBarInsetPx() + dp(4), dp(8), dp(4));
        nav.setBackgroundColor(kit.p.bg);
        settingsNavBackButton = kit.iconButton("close", ui("button.close"), 22f);
        makeRemoteFocusable(settingsNavBackButton);
        settingsNavBackButton.setOnClickListener(view -> {
            if (SETTINGS_ROUTE_HOME.equals(settingsRoute)) {
                showSettingsPanel(false);
            } else {
                showSettingsRoute(settingsParentRoute(settingsRoute), true);
            }
        });
        nav.addView(settingsNavBackButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        settingsNavTitle = kit.text("", 19f, kit.p.text, kit.semi);
        settingsNavTitle.setSingleLine(true);
        settingsNavTitle.setEllipsize(TextUtils.TruncateAt.END);
        settingsNavTitle.setAlpha(0f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.setMarginStart(dp(8));
        titleParams.setMarginEnd(dp(8));
        nav.addView(settingsNavTitle, titleParams);
        String themeLabel = ui(kit.p.dark ? "settings.theme_light" : "settings.theme_dark");
        settingsThemeButton = kit.iconButton(kit.p.dark ? "sun" : "moon", themeLabel, 22f);
        makeRemoteFocusable(settingsThemeButton);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settingsThemeButton.setTooltipText(themeLabel);
        settingsThemeButton.setOnClickListener(view -> toggleSettingsTheme());
        nav.addView(settingsThemeButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        return nav;
    }

    private void updateSettingsNavBar() {
        if (settingsNavTitle == null || settingsKit == null) return;
        boolean home = SETTINGS_ROUTE_HOME.equals(settingsRoute);
        settingsNavTitle.setText(home ? ui("settings.title") : settingsTabLabel(settingsRoute));
        String backLabel = home ? ui("button.close") : ui("settings.back");
        settingsNavBackButton.setImageDrawable(settingsKit.icon(home ? "close" : "arrowLeft", settingsKit.p.text, 24f));
        settingsNavBackButton.setContentDescription(backLabel);
        // The theme belongs to the whole screen, so it is offered where the screen starts.
        settingsThemeButton.setVisibility(home ? View.VISIBLE : View.INVISIBLE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settingsNavBackButton.setTooltipText(backLabel);
    }

    /** Shows the home list or one page; each keeps its own scroll position while settings stay open. */
    private void showSettingsRoute(String route, boolean restoreScroll) {
        if (settingsHomePage == null || settingsPageHost == null) return;
        LinearLayout page = settingsPage(route);
        String next = page == null ? SETTINGS_ROUTE_HOME : route;
        if (page == null) page = settingsHomePage;
        // A freshly rebuilt panel (theme or language change) has not been laid out yet:
        // its scroll offset of 0 must not replace the position remembered before the rebuild.
        if (settingsScrollView != null && settingsScrollView.isLaidOut()) rememberSettingsScroll();
        ViewGroup outgoing = settingsPageFrame(settingsScrollView == null ? null : settingsScrollView.getChildAt(0));
        ViewGroup incoming = settingsPageFrame(page);
        boolean changed = !next.equals(settingsRoute);
        String previous = settingsRoute;
        boolean forward = settingsRouteDepth(next) >= settingsRouteDepth(settingsRoute);
        settingsRoute = next;
        settingsScrollView = settingsPageScroll(page);
        updateCurrentTrackSettingsMenu();
        if (SETTINGS_TAB_CURRENT_TRACK.equals(next)) updateLyricsLanguageSettingsUi();
        if (SETTINGS_ROUTE_HOME.equals(next)) updateSettingsHomeSummaries();
        if (SETTINGS_ROUTE_AI_PROVIDER.equals(previous) && SETTINGS_TAB_AI.equals(next)) {
            // A key or an account may have been added on the page that is left.
            updateProviderButtons();
            showAiReadiness();
        }
        if (!SETTINGS_TAB_CURRENT_TRACK.equals(next)) settingsTrackOpener = SETTINGS_ROUTE_HOME;
        updateSettingsNavBar();
        placeSettingsPreviewHost();
        for (int index = 0; index < settingsPageHost.getChildCount(); index++) {
            View frame = settingsPageHost.getChildAt(index);
            if (frame != outgoing && frame != incoming) {
                SettingsMotion.settle(frame);
                frame.setVisibility(View.GONE);
            }
        }
        SettingsMotion.swapPages(outgoing, incoming, forward, settingsKit.p.bg);
        if (changed && forward) settingsPageSettledAt = SystemClock.uptimeMillis() + SettingsMotion.PAGE_MS;
        if (changed && !forward) focusSettingsOpener(previous);
        Integer remembered = settingsScrollMemory.get(next);
        int target = restoreScroll && remembered != null ? remembered : 0;
        ScrollView scroll = settingsScrollView;
        scroll.scrollTo(0, target);
        onSettingsScrolled(scroll.getScrollY());
        scroll.post(() -> {
            if (scroll != settingsScrollView) return;
            scroll.scrollTo(0, target);
            onSettingsScrolled(scroll.getScrollY());
        });
        if (changed && SETTINGS_TAB_SYSTEM.equals(next) && usesLivePlayback()) {
            refreshCreatorPrivacy(false);
        }
    }

    private int settingsRouteDepth(String route) {
        return SETTINGS_ROUTE_HOME.equals(route) ? 0 : 1 + settingsRouteDepth(settingsParentRoute(route));
    }

    /** Leaving a page puts keys and screen readers back on the row that opened it, not at the top. */
    private void focusSettingsOpener(String left) {
        View opener = SETTINGS_ROUTE_LYRICS_PROVIDER.equals(left)
                ? lyricsProviderList == null ? null : lyricsProviderList.opener(settingsLyricsProviderId)
                : SETTINGS_ROUTE_AI_PROVIDER.equals(left)
                ? aiProviderList == null ? null : aiProviderList.opener(settingsAiProviderId)
                : SETTINGS_TAB_AI.equals(settingsRoute) ? aiLanguageLink
                : settingsHomeMenus == null ? null : settingsHomeMenus.findViewWithTag("menu:" + left);
        if (opener == null) return;
        opener.requestFocus();
        // A screen reader cannot go to a row while its page is still transparent.
        opener.postDelayed(() -> {
            if (opener.isShown()) opener.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
        }, SettingsMotion.PAGE_MS);
    }

    private String settingsParentRoute(String route) {
        if (SETTINGS_ROUTE_LYRICS_PROVIDER.equals(route)) return SETTINGS_TAB_PROVIDERS;
        if (SETTINGS_ROUTE_AI_PROVIDER.equals(route)) return SETTINGS_TAB_AI;
        return SETTINGS_TAB_CURRENT_TRACK.equals(route) ? settingsTrackOpener : SETTINGS_ROUTE_HOME;
    }

    private void rememberSettingsScroll() {
        if (settingsScrollView != null && settingsRoute != null) {
            settingsScrollMemory.put(settingsRoute, settingsScrollView.getScrollY());
        }
    }

    /** Kept for remote and test entry points that open one menu (or "home", the menu list) directly. */
    private void switchSettingsTab(String tabId) {
        showSettingsRoute(SETTINGS_ROUTE_HOME.equals(tabId) ? SETTINGS_ROUTE_HOME : normalizeSettingsTab(tabId), true);
    }

    private String normalizeSettingsTab(String tabId) {
        if (SETTINGS_TAB_PROVIDERS.equals(tabId)
                || SETTINGS_TAB_CURRENT_TRACK.equals(tabId)
                || SETTINGS_TAB_LYRICS.equals(tabId)
                || SETTINGS_TAB_APPEARANCE.equals(tabId)
                || SETTINGS_TAB_PLAYER.equals(tabId)
                || SETTINGS_TAB_AI.equals(tabId)
                || SETTINGS_TAB_VINYL.equals(tabId)
                || SETTINGS_TAB_SYSTEM.equals(tabId)) {
            return tabId;
        }
        return SETTINGS_TAB_GENERAL;
    }

    private String settingsTabLabel(String tabId) {
        if (SETTINGS_TAB_CURRENT_TRACK.equals(tabId)) return ui("tab.current_track");
        if (SETTINGS_TAB_PROVIDERS.equals(tabId)) return ui("tab.providers");
        if (SETTINGS_TAB_LYRICS.equals(tabId)) return ui("tab.lyrics");
        if (SETTINGS_TAB_APPEARANCE.equals(tabId)) return ui("tab.appearance");
        if (SETTINGS_TAB_PLAYER.equals(tabId)) return ui("tab.player");
        if (SETTINGS_TAB_VINYL.equals(tabId)) return ui("vinyl.mode");
        if (SETTINGS_TAB_AI.equals(tabId)) return ui("tab.ai");
        if (SETTINGS_TAB_SYSTEM.equals(tabId)) return ui("tab.system");
        if (SETTINGS_ROUTE_LYRICS_PROVIDER.equals(tabId)) {
            for (LyricsProviderSettings.Provider provider : LyricsProviderSettings.PROVIDERS) {
                if (provider.id.equals(settingsLyricsProviderId)) return provider.label;
            }
            return ui("tab.providers");
        }
        if (SETTINGS_ROUTE_AI_PROVIDER.equals(tabId)) {
            AiLyricsSettings.Provider provider = AiLyricsSettings.aiProviderById(settingsAiProviderId);
            return provider == null ? ui("tab.ai") : provider.label;
        }
        return ui("tab.general");
    }

    private String settingsMenuIcon(String menuId) {
        return "menu." + menuId;
    }

    /** Back inside settings: a menu returns home, a search is cleared; false means close settings. */
    private boolean handleSettingsBack() {
        if (!SETTINGS_ROUTE_HOME.equals(settingsRoute)) {
            showSettingsRoute(settingsParentRoute(settingsRoute), true);
            return true;
        }
        if (settingsSearchInput != null && settingsSearchInput.length() > 0) {
            settingsSearchInput.setText("");
            return true;
        }
        return false;
    }

    private void onSettingsScrolled(int scrollY) {
        settingsTouchedAtMs = SystemClock.uptimeMillis();
        if (settingsNavDivider != null) settingsNavDivider.setAlpha(scrollY > dp(2) ? 1f : 0f);
        if (settingsNavTitle != null) {
            LinearLayout page = SETTINGS_ROUTE_HOME.equals(settingsRoute) ? settingsHomePage : settingsMenuPages.get(settingsRoute);
            View largeTitle = page == null || page.getChildCount() == 0 ? null : page.getChildAt(0);
            float target = largeTitle != null && (largeTitle.getVisibility() == View.GONE
                    || largeTitle.isLaidOut() && scrollY > largeTitle.getBottom() - dp(16)) ? 1f : 0f;
            if (settingsNavTitle.getTag() == null || (Float) settingsNavTitle.getTag() != target) {
                settingsNavTitle.setTag(target);
                settingsNavTitle.animate().cancel();
                settingsNavTitle.animate().alpha(target).translationY(target == 1f ? 0f : dp(6))
                        .setDuration(SettingsMotion.STATE_MS).setInterpolator(SettingsMotion.EMPHASIZED).start();
            }
        }
        updateSettingsPreviewKind();
    }

    private void toggleSettingsTheme() {
        boolean dark = settingsKit == null || settingsKit.p.dark;
        getSharedPreferences(SETTINGS_UI_PREFS, MODE_PRIVATE).edit()
                .putString(KEY_SETTINGS_THEME, dark ? SettingsPalette.THEME_LIGHT : SettingsPalette.THEME_DARK)
                .apply();
        rebuildSettingsPanelInPlace();
        if (settingsThemeButton != null) {
            settingsThemeButton.post(() -> {
                if (settingsThemeButton != null) {
                    settingsThemeButton.requestFocus();
                    settingsThemeButton.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
                }
            });
        }
    }

    /** Rebuilds the settings panel (e.g. for a theme change) and returns to the same menu and scroll position. */
    private void rebuildSettingsPanelInPlace() {
        if (settingsPanel == null || !(settingsPanel.getParent() instanceof ViewGroup)) return;
        hideSettingsKeyboard();
        boolean visible = isSettingsPanelVisible();
        String query = textOf(settingsSearchInput);
        rememberSettingsScroll();
        Map<String, Integer> scroll = new HashMap<>(settingsScrollMemory);
        ViewGroup parent = (ViewGroup) settingsPanel.getParent();
        int index = parent.indexOfChild(settingsPanel);
        ViewGroup.LayoutParams params = settingsPanel.getLayoutParams();
        int left = settingsPanel.getPaddingLeft();
        int right = settingsPanel.getPaddingRight();
        int bottom = settingsPanel.getPaddingBottom();
        settingsPanel.animate().cancel();
        settingsPanelClosing = false;
        parent.removeView(settingsPanel);
        settingsScrollMemory.clear();
        settingsScrollMemory.putAll(scroll);
        FrameLayout rebuilt = buildSettingsPanel();
        rebuilt.setPadding(left, 0, right, bottom);
        settingsPanel = rebuilt;
        parent.addView(rebuilt, Math.min(index, parent.getChildCount()), params);
        if (!query.isEmpty() && settingsSearchInput != null) settingsSearchInput.setText(query);
        if (visible) {
            rebuilt.setVisibility(View.VISIBLE);
            rebuilt.setAlpha(1f);
            settingsTouchedAtMs = SystemClock.uptimeMillis();
            prebuildNextSettingsPage();
        }
        rebuilt.requestApplyInsets();
        applySettingsStatusBarAppearance();
    }

    /** Dark status-bar icons while a light settings screen is shown. */
    private void applySettingsStatusBarAppearance() {
        Window window = getWindow();
        if (window == null) return;
        boolean light = (isSettingsPanelVisible() || isSpotifySetupPanelVisible()) && !settingsPalette().dark;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(light ? mask : 0, mask);
            }
        } else {
            View decor = window.getDecorView();
            int flags = decor.getSystemUiVisibility();
            int mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            flags = light ? flags | mask : flags & ~mask;
            decor.setSystemUiVisibility(flags);
        }
    }

    // ------------------------------------------------------------------ live preview
    private SettingsPreviewView newSettingsPreview(int kind) {
        SettingsPreviewView preview = new SettingsPreviewView(this, new SettingsPreviewView.Source() {
            @Override public AiLyricsSettings.Snapshot snapshot() {
                return aiLyricsSettings == null ? null : aiLyricsSettings.snapshot();
            }

            @Override public String text(String key) {
                return ui(key);
            }

            @Override public String backgroundModeLabel(String mode) {
                return BaseLyricsActivity.this.backgroundModeLabel(mode);
            }

            @Override public boolean embedded() {
                return IvLyricsBridge.isEmbedded(BaseLyricsActivity.this);
            }
        });
        preview.setKind(kind);
        return preview;
    }

    /** The pinned preview of a page that changes how the player looks; it folds into one row. */
    private FrameLayout buildSettingsPreviewHost() {
        SettingsKit kit = settingsKit;
        FrameLayout host = new FrameLayout(this);
        settingsPreviewView = newSettingsPreview(SettingsPreviewView.LYRICS);
        host.addView(settingsPreviewView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        settingsPreviewToggle = kit.iconButton("up", ui("settings.preview"), 20f);
        settingsPreviewToggle.setImageDrawable(kit.icon("up", 0xFFFFFFFF, 20f));
        settingsPreviewToggle.setBackground(new android.graphics.drawable.InsetDrawable(
                kit.pressable(kit.rect(0x59000000, 16f), 16f), dp(8)));
        makeRemoteFocusable(settingsPreviewToggle);
        settingsPreviewToggle.setOnClickListener(view -> toggleSettingsPreview());
        SettingsKit.buttonRole(settingsPreviewToggle, () -> true);
        FrameLayout.LayoutParams toggleParams = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.BOTTOM | Gravity.RIGHT);
        toggleParams.setMargins(dp(4), dp(4), dp(4), dp(4));
        host.addView(settingsPreviewToggle, toggleParams);
        settingsPreviewClosed = kit.picker(ui("settings.preview"));
        settingsPreviewClosed.setBackground(kit.pressable(kit.rect(kit.p.surface, 22f), 22f));
        settingsPreviewClosed.setPaddingRelative(dp(20), dp(13), dp(18), dp(13));
        makeRemoteFocusable(settingsPreviewClosed);
        settingsPreviewClosed.setOnClickListener(view -> toggleSettingsPreview());
        SettingsKit.buttonRole(settingsPreviewClosed, () -> false);
        host.addView(settingsPreviewClosed, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return host;
    }

    private void spaceSettingsPreviewHost() {
        boolean inline = settingsPreviewHost.getParent() instanceof View
                && ((View) settingsPreviewHost.getParent()).getParent() instanceof ScrollView;
        settingsPreviewHost.setPadding(inline ? 0 : settingsPageMargin, dp(4), inline ? 0 : settingsPageMargin, dp(12));
    }

    private int settingsMenuPreviewKind(String menuId) {
        return SETTINGS_TAB_APPEARANCE.equals(menuId) ? SettingsPreviewView.LYRICS
                : SETTINGS_TAB_VINYL.equals(menuId) ? SettingsPreviewView.VINYL : -1;
    }

    private boolean settingsPreviewOpen(String menuId) {
        return getSharedPreferences(SETTINGS_UI_PREFS, MODE_PRIVATE)
                .getBoolean(KEY_SETTINGS_PREVIEW_PREFIX + menuId, true);
    }

    private void toggleSettingsPreview() {
        boolean open = !settingsPreviewOpen(settingsRoute);
        getSharedPreferences(SETTINGS_UI_PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_SETTINGS_PREVIEW_PREFIX + settingsRoute, open).apply();
        SettingsMotion.layoutChange(settingsPageFrame(settingsMenuPages.get(settingsRoute)));
        updateSettingsPreviewHost(settingsRoute);
        // The button that was pressed is gone; keys and screen readers go on at the one that undoes it.
        View undo = open ? settingsPreviewToggle : settingsPreviewClosed;
        undo.requestFocus();
        undo.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
    }

    /** Pins the preview above the page's scroll area, or keeps it at the top of the page in a short window. */
    private void placeSettingsPreviewHost() {
        placeSettingsPreviewHost(settingsRoute);
    }

    private void placeSettingsPreviewHost(String route) {
        LinearLayout page = settingsMenuPages.get(route);
        if (page == null || settingsKit == null || settingsMenuPreviewKind(route) < 0) return;
        if (settingsPreviewHost == null) settingsPreviewHost = buildSettingsPreviewHost();
        ViewGroup target = settingsPreviewInline ? page : settingsPageFrame(page);
        if (settingsPreviewHost.getParent() != target) {
            detachFromParent(settingsPreviewHost);
            target.addView(settingsPreviewHost, settingsPreviewInline ? 1 : 0, matchWrap());
        }
        // A pinned preview takes the place of the large title, which the bar shows instead.
        page.getChildAt(0).setVisibility(settingsPreviewInline ? View.VISIBLE : View.GONE);
        spaceSettingsPreviewHost();
        updateSettingsPreviewHost(route);
    }

    private void updateSettingsPreviewHost(String route) {
        if (settingsPreviewHost == null || settingsKit == null) return;
        boolean open = settingsPreviewOpen(route);
        settingsPreviewView.setVisibility(open ? View.VISIBLE : View.GONE);
        settingsPreviewToggle.setVisibility(open ? View.VISIBLE : View.GONE);
        settingsPreviewClosed.setVisibility(open ? View.GONE : View.VISIBLE);
        updateSettingsPreviewKind();
        settingsPreviewView.invalidate();
    }

    /** The pinned preview follows the section in the middle of the screen (lyrics page or main screen). */
    private void updateSettingsPreviewKind() {
        for (SettingsPreviewView preview : settingsSectionPreviews) {
            preview.setVinylAnnotations(culturalAnnotationColumnChoice != null
                    && "vinyl".equals(culturalAnnotationColumnChoice.selected));
        }
        int kind = settingsMenuPreviewKind(settingsRoute);
        if (settingsPreviewView == null || settingsScrollView == null || kind < 0) return;
        int probe = settingsScrollView.getScrollY() + settingsScrollView.getHeight() / 2;
        for (SettingsSection section : settingsSections) {
            if (!section.menuId.equals(settingsRoute) || section.previewKind < 0
                    || section.view.getVisibility() != View.VISIBLE) {
                continue;
            }
            if (settingsContentOffset(section.view) <= probe) kind = section.previewKind;
        }
        if (kind == SETTINGS_PREVIEW_TYPOGRAPHY) {
            kind = typographyGroupChoice != null && "main".equals(typographyGroupChoice.selected)
                    ? SettingsPreviewView.MAIN : SettingsPreviewView.LYRICS;
        }
        settingsPreviewView.setKind(kind);
    }

    /** Redraws the live previews after any settings change. */
    private void onSettingsControlChanged() {
        if (settingsPreviewView != null && settingsPreviewView.isShown()) settingsPreviewView.invalidate();
        for (SettingsPreviewView preview : settingsSectionPreviews) {
            if (preview.isShown()) preview.invalidate();
        }
    }

    private int settingsContentOffset(View view) {
        if (settingsScrollView == null || settingsScrollView.getChildCount() == 0 || view == null) return 0;
        ViewGroup content = (ViewGroup) settingsScrollView.getChildAt(0);
        android.graphics.Rect rect = new android.graphics.Rect();
        view.getDrawingRect(rect);
        try {
            content.offsetDescendantRectToMyCoords(view, rect);
        } catch (IllegalArgumentException notDescendant) {
            return 0;
        }
        return rect.top;
    }

    // ------------------------------------------------------------------ home and search
    private LinearLayout buildSettingsHomePage() {
        SettingsKit kit = settingsKit;
        LinearLayout page = newSettingsPage();
        page.addView(kit.brandTitle(), matchWrap());

        LinearLayout searchBox = kit.horizontal();
        searchBox.setBackground(kit.rect(kit.p.surface, 26f));
        searchBox.setPaddingRelative(dp(18), 0, dp(4), 0);
        searchBox.setMinimumHeight(dp(52));
        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageDrawable(kit.icon("search", kit.p.text3, 20f));
        searchIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchBox.addView(searchIcon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        settingsSearchInput = new EditText(this);
        settingsSearchInput.setBackground(null);
        settingsSearchInput.setHint(ui("settings.search"));
        settingsSearchInput.setHintTextColor(kit.p.text3);
        settingsSearchInput.setTextColor(kit.p.text);
        settingsSearchInput.setTextSize(16f);
        settingsSearchInput.setTypeface(kit.regular);
        settingsSearchInput.setSingleLine(true);
        settingsSearchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        settingsSearchInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        settingsSearchInput.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        settingsSearchInput.setPaddingRelative(dp(12), dp(12), dp(6), dp(12));
        settingsSearchInput.setMinHeight(dp(52));
        settingsSearchInput.setMinimumHeight(dp(52));
        settingsSearchInput.setMinWidth(dp(48));
        settingsSearchInput.setMinimumWidth(dp(48));
        settingsSearchInput.setText("");
        settingsSearchInput.setOnEditorActionListener((view, action, event) -> {
            hideSettingsKeyboard();
            return true;
        });
        settingsSearchInput.setOnFocusChangeListener((view, focused) -> {
            // The keyboard is still on its way: build what the first letter will search.
            if (focused) view.post(this::ensureAllSettingsPages);
        });
        settingsSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable value) { updateSettingsSearch(); }
        });
        searchBox.addView(settingsSearchInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        settingsSearchClearButton = kit.iconButton("close", ui("settings.clear_search"), 18f);
        settingsSearchClearButton.setImageDrawable(kit.icon("close", kit.p.text3, 18f));
        settingsSearchClearButton.setVisibility(View.GONE);
        makeRemoteFocusable(settingsSearchClearButton);
        settingsSearchClearButton.setOnClickListener(view -> {
            settingsSearchInput.setText("");
            settingsSearchInput.requestFocus();
        });
        searchBox.addView(settingsSearchClearButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams boxParams = matchWrap();
        boxParams.bottomMargin = dp(16);
        page.addView(searchBox, boxParams);

        settingsSearchResults = kit.vertical();
        settingsSearchResults.setVisibility(View.GONE);
        page.addView(settingsSearchResults, matchWrap());
        settingsHomeMenus = kit.vertical();
        page.addView(settingsHomeMenus, matchWrap());
        buildSettingsHomeMenus();
        return page;
    }

    /** The menus in four groups. The first row is the playing song itself, with its cover. */
    private void buildSettingsHomeMenus() {
        if (settingsHomeMenus == null) return;
        settingsHomeMenus.removeAllViews();
        settingsHomeSummaries.clear();
        String[][] groups = {
                {SETTINGS_TAB_CURRENT_TRACK},
                {SETTINGS_TAB_GENERAL, SETTINGS_TAB_PROVIDERS, SETTINGS_TAB_AI},
                {SETTINGS_TAB_APPEARANCE, SETTINGS_TAB_LYRICS, SETTINGS_TAB_PLAYER, SETTINGS_TAB_VINYL},
                {SETTINGS_TAB_SYSTEM}
        };
        for (String[] menus : groups) {
            LinearLayout list = settingsKit.group();
            for (String menuId : menus) {
                if (SETTINGS_TAB_VINYL.equals(menuId) && IvLyricsBridge.isEmbedded(this)) continue;
                boolean track = SETTINGS_TAB_CURRENT_TRACK.equals(menuId);
                ImageView lead;
                if (track) {
                    lead = settingsHomeArtwork = new ImageView(this);
                    lead.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    lead.setClipToOutline(true);
                } else {
                    lead = settingsKit.homeIcon(settingsMenuIcon(menuId));
                }
                LinearLayout item = settingsKit.homeItem(lead, track ? 48f : 24f, settingsTabLabel(menuId), " ");
                TextView summary = (TextView) ((ViewGroup) item.getChildAt(1)).getChildAt(1);
                if (track) settingsHomeTrack = summary;
                else settingsHomeSummaries.put(menuId, summary);
                makeRemoteFocusable(item);
                item.setTag("menu:" + menuId);
                item.setOnClickListener(view -> showSettingsRoute(menuId, true));
                list.addView(item, matchWrap());
            }
            LinearLayout.LayoutParams params = matchWrap();
            params.bottomMargin = dp(14);
            settingsHomeMenus.addView(list, params);
        }
        TextView footer = settingsKit.text(IvLyricsBridge.isEmbedded(this) ? "ivLyrics · LSPatch" : "ivLyrics · Android",
                12.5f, settingsKit.p.text3, settingsKit.regular);
        footer.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        settingsHomeMenus.addView(footer, topMargin(matchWrap(), dp(6)));
        updateSettingsHomeSummaries();
    }

    /** What each menu holds; the provider menus name the providers in use instead. */
    private void updateSettingsHomeSummaries() {
        if (settingsHomeMenus == null || settingsKit == null) return;
        if (settingsHomeTrack != null) {
            boolean playing = currentTrack != null && currentTrack.hasUsableMetadata();
            settingsHomeTrack.setText(playing ? currentTrack.title + " · " + currentTrack.artist
                    : ui("status.waiting_current_track"));
        }
        updateSettingsHomeArtwork();
        for (Map.Entry<String, TextView> entry : settingsHomeSummaries.entrySet()) {
            String summary = settingsMenuSummary(entry.getKey());
            entry.getValue().setText(summary);
            View item = (View) entry.getValue().getParent().getParent();
            item.setContentDescription(settingsTabLabel(entry.getKey()) + ", " + summary);
        }
        if (settingsHomeTrack != null) {
            ((View) settingsHomeTrack.getParent().getParent()).setContentDescription(
                    settingsTabLabel(SETTINGS_TAB_CURRENT_TRACK) + ", " + settingsHomeTrack.getText());
        }
    }

    private void updateSettingsHomeArtwork() {
        if (settingsHomeArtwork == null || settingsKit == null) return;
        Bitmap cover = currentArtworkBitmap != null && !currentArtworkBitmap.isRecycled() ? currentArtworkBitmap : null;
        settingsHomeArtwork.setBackground(settingsKit.rect(settingsKit.p.surface2, 12f));
        if (cover != null) {
            settingsHomeArtwork.setPadding(0, 0, 0, 0);
            settingsHomeArtwork.setImageBitmap(cover);
        } else {
            settingsHomeArtwork.setPadding(dp(12), dp(12), dp(12), dp(12));
            settingsHomeArtwork.setImageDrawable(settingsKit.icon("menu.current_track", settingsKit.p.text3, 24f));
        }
    }

    private String settingsMenuSummary(String menuId) {
        List<String> parts = new ArrayList<>();
        boolean embedded = IvLyricsBridge.isEmbedded(this);
        if (SETTINGS_TAB_GENERAL.equals(menuId)) {
            Collections.addAll(parts, ui("section.language"), ui("settings.section.lyrics_display"));
        } else if (SETTINGS_TAB_PROVIDERS.equals(menuId)) {
            if (lyricsProviderSettings != null) {
                LyricsProviderSettings.Snapshot snapshot = lyricsProviderSettings.snapshot();
                for (String providerId : snapshot.order) {
                    LyricsProviderSettings.ProviderConfig config = snapshot.config(providerId);
                    if (config != null && config.enabled) parts.add(config.provider.label);
                }
            }
        } else if (SETTINGS_TAB_AI.equals(menuId)) {
            if (aiLyricsSettings != null) {
                AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
                for (String providerId : snapshot.aiProviderOrder) {
                    AiLyricsSettings.Provider provider = AiLyricsSettings.aiProviderById(providerId);
                    if (provider != null && snapshot.isAiProviderEnabled(providerId)) parts.add(provider.label);
                }
            }
        } else if (SETTINGS_TAB_APPEARANCE.equals(menuId)) {
            Collections.addAll(parts, ui("section.typography"), ui("section.background"), ui("section.speaker_colors"));
        } else if (SETTINGS_TAB_LYRICS.equals(menuId)) {
            Collections.addAll(parts, ui("settings.section.interlude"), ui("settings.section.karaoke"));
        } else if (SETTINGS_TAB_PLAYER.equals(menuId)) {
            if (embedded) Collections.addAll(parts, ui("setting.keep_screen_on"));
            else Collections.addAll(parts, ui("settings.section.landscape"), ui("section.pip"));
        } else if (SETTINGS_TAB_VINYL.equals(menuId)) {
            Collections.addAll(parts, ui("vinyl.settings.record_size"), ui("vinyl.settings.tonearm_title"));
        } else if (SETTINGS_TAB_SYSTEM.equals(menuId)) {
            if (!DistributionChannel.isGooglePlay(this)) parts.add(ui("cloud_sync.section"));
            if (!embedded) parts.add(ui("section.spotify_api"));
            parts.add(ui("section.lyrics_cache"));
        }
        return parts.isEmpty() ? ui("label.off") : TextUtils.join(" · ", parts);
    }

    private void updateSettingsSearch() {
        if (settingsSearchResults == null || settingsKit == null) return;
        String raw = textOf(settingsSearchInput);
        String query = SettingsKit.searchable(raw);
        if (settingsSearchClearButton != null) settingsSearchClearButton.setVisibility(raw.isEmpty() ? View.GONE : View.VISIBLE);
        settingsSearchResults.removeAllViews();
        if (query.isEmpty()) {
            settingsSearchResults.setVisibility(View.GONE);
            if (settingsHomeMenus != null) settingsHomeMenus.setVisibility(View.VISIBLE);
            return;
        }
        // The search box lives on the home page; typing elsewhere (remote, tests) shows the results there.
        if (!SETTINGS_ROUTE_HOME.equals(settingsRoute)) showSettingsRoute(SETTINGS_ROUTE_HOME, false);
        ensureAllSettingsPages();
        if (settingsHomeMenus != null) settingsHomeMenus.setVisibility(View.GONE);
        List<SettingsSearchEntry> matches = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int pass = 0; pass < 2; pass++) {
            for (SettingsSearchEntry entry : settingsSearchEntries) {
                if (entry.target.getVisibility() == View.GONE && !isSettingsConditionalTarget(entry.target)) continue;
                boolean labelMatch = SettingsKit.searchable(entry.label).contains(query);
                boolean otherMatch = !labelMatch && (SettingsKit.searchable(entry.description).contains(query)
                        || SettingsKit.searchable(entry.section).contains(query)
                        || SettingsKit.searchable(settingsTabLabel(entry.menuId)).contains(query));
                if (pass == 0 ? !labelMatch : !otherMatch) continue;
                if (!seen.add(entry.menuId + "\n" + entry.label)) continue;
                matches.add(entry);
            }
        }
        SettingsKit kit = settingsKit;
        if (matches.isEmpty()) {
            LinearLayout empty = kit.vertical();
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(dp(12), dp(28), dp(12), dp(28));
            TextView title = kit.text(ui("settings.no_results"), 16f, kit.p.text, kit.semi);
            title.setGravity(Gravity.CENTER);
            title.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            empty.addView(title, matchWrap());
            TextView hint = kit.text(ui("settings.no_results_hint"), 13.5f, kit.p.text3, kit.regular);
            hint.setGravity(Gravity.CENTER);
            hint.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            empty.addView(hint, topMargin(matchWrap(), dp(6)));
            settingsSearchResults.addView(empty, matchWrap());
            settingsSearchResults.setVisibility(View.VISIBLE);
            return;
        }
        TextView count = kit.text(uiFormat("settings.result_count_format", matches.size()), 13.5f, kit.p.text3, kit.regular);
        count.setPaddingRelative(dp(20), 0, dp(20), dp(12));
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        settingsSearchResults.addView(count, matchWrap());
        for (String menuId : SETTINGS_MENUS) {
            LinearLayout list = null;
            for (SettingsSearchEntry entry : matches) {
                if (!entry.menuId.equals(menuId)) continue;
                if (list == null) {
                    settingsSearchResults.addView(kit.groupLabel(settingsTabLabel(menuId)),
                            topMargin(matchWrap(), settingsSearchResults.getChildCount() > 1 ? dp(20) : 0));
                    list = kit.group();
                    settingsSearchResults.addView(list, matchWrap());
                }
                String subtitle = entry.section.equals(entry.label) ? "" : entry.section;
                LinearLayout result = kit.searchResult(kit.highlight(entry.label, raw), subtitle);
                makeRemoteFocusable(result);
                result.setContentDescription(entry.label + ", " + settingsTabLabel(menuId)
                        + (subtitle.isEmpty() ? "" : ", " + subtitle));
                result.setOnClickListener(view -> revealSettingsEntry(entry));
                list.addView(result, matchWrap());
            }
        }
        settingsSearchResults.setVisibility(View.VISIBLE);
    }

    /** Opens the entry's menu, expands whatever hides it and scrolls it to the middle with a brief highlight. */
    private void revealSettingsEntry(SettingsSearchEntry entry) {
        hideSettingsKeyboard();
        showSettingsRoute(entry.menuId, false);
        if (entry.reveal != null) entry.reveal.run();
        for (SettingsConditionalRow row : settingsConditionalRows) {
            if (isDescendantOrSelf(row.view, entry.target)) {
                row.revealed = true;
            }
        }
        refreshSettingsVisibility();
        settingsScrollView.post(() -> scrollSettingsTo(entry.target, true));
    }

    private void scrollSettingsTo(View target, boolean flash) {
        if (settingsScrollView == null || target == null || !target.isShown()) return;
        int top = settingsContentOffset(target);
        int viewport = settingsScrollView.getHeight();
        int y = Math.max(0, top - Math.max(dp(12), (viewport - target.getHeight()) / 2));
        settingsScrollView.smoothScrollTo(0, y);
        if (flash && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && settingsKit != null) {
            android.graphics.drawable.ColorDrawable highlight =
                    new android.graphics.drawable.ColorDrawable(settingsKit.p.accentSoft);
            target.setForeground(highlight);
            android.animation.ValueAnimator fade = android.animation.ValueAnimator.ofInt(255, 0);
            fade.setStartDelay(500L);
            fade.setDuration(1100L);
            fade.addUpdateListener(animation -> highlight.setAlpha((Integer) animation.getAnimatedValue()));
            fade.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator animation) {
                    target.setForeground(null);
                }
            });
            fade.start();
        }
        target.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
    }

    private static boolean isDescendantOrSelf(View ancestor, View view) {
        for (View current = view; current != null; ) {
            if (current == ancestor) return true;
            current = current.getParent() instanceof View ? (View) current.getParent() : null;
        }
        return false;
    }

    private boolean isSettingsConditionalTarget(View target) {
        for (SettingsConditionalRow row : settingsConditionalRows) {
            if (isDescendantOrSelf(row.view, target)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ sections and rows
    private void buildCurrentTrackSettingsMenu() {
        LinearLayout page = settingsMenuPage(SETTINGS_TAB_CURRENT_TRACK);
        currentTrackSettingsSummary = settingsKit.rowDescription("");
        currentTrackSettingsSummary.setTextSize(15f);
        currentTrackSettingsSummary.setPaddingRelative(dp(20), 0, dp(20), dp(16));
        page.addView(currentTrackSettingsSummary, matchWrap());
        List<String> sections = settingsMenuSections.get(SETTINGS_TAB_CURRENT_TRACK);
        Collections.addAll(sections, ui("lyrics.tab.language"), ui("lyrics.tab.sync"),
                ui("lyrics.tab.video"), ui("lyrics.tab.background"), ui("section.lyrics_providers"));
        // The modes head the track panel below; naming them here lets a settings search find them.
        if (!IvLyricsBridge.isEmbedded(this)) {
            Collections.addAll(sections, ui("pip.open_lyrics"), ui("vinyl.mode"));
        }
        if (MotionPreferences.animationsEnabled(this)) {
            sections.add(ui("motion.mode"));
        }
        registerSetting(currentTrackSettingsSummary, ui("tab.current_track"), TextUtils.join(" · ", sections), null);
        settingsTrackPanel = null;
        attachTrackPanelToSettings();
    }

    /** Puts the panel into its settings page, unless the popup over the lyrics is showing it. */
    private void attachTrackPanelToSettings() {
        LinearLayout page = settingsMenuPages.get(SETTINGS_TAB_CURRENT_TRACK);
        if (page == null || settingsKit == null || isLyricsMetaMenuPopupVisible()) {
            return;
        }
        ensureTrackPanel(settingsKit);
        if (lyricsLanguageSettingsPanel.getParent() == page) {
            return;
        }
        if (settingsTrackPanel != null && settingsTrackPanel != lyricsLanguageSettingsPanel) {
            detachFromParent(settingsTrackPanel);
        }
        detachFromParent(lyricsLanguageSettingsPanel);
        page.addView(lyricsLanguageSettingsPanel, matchWrap());
        settingsTrackPanel = lyricsLanguageSettingsPanel;
        updateCurrentTrackSettingsMenu();
    }

    private void updateCurrentTrackSettingsMenu() {
        if (settingsHomeTrack != null && SETTINGS_ROUTE_HOME.equals(settingsRoute) && isSettingsPanelVisible()) {
            updateSettingsHomeSummaries();
        }
        boolean hasTrack = currentTrack != null && currentTrack.hasUsableMetadata();
        if (aiLanguageLink != null) {
            aiLanguageLink.setVisibility(hasTrack && !aiLyricsSettings.snapshot().enabled() ? View.VISIBLE : View.GONE);
        }
        if (currentTrackSettingsSummary == null) return;
        String summary = hasTrack ? currentTrack.title + " · " + currentTrack.artist : ui("status.waiting_current_track");
        if (!TextUtils.equals(currentTrackSettingsSummary.getText(), summary)) currentTrackSettingsSummary.setText(summary);
        if (lyricsLanguageSettingsPanel != null
                && lyricsLanguageSettingsPanel.getParent() == settingsMenuPages.get(SETTINGS_TAB_CURRENT_TRACK)) {
            lyricsLanguageSettingsPanel.setVisibility(hasTrack && SETTINGS_TAB_CURRENT_TRACK.equals(settingsRoute)
                    ? View.VISIBLE : View.GONE);
        }
    }

    private LinearLayout settingsMenuPage(String menuId) {
        LinearLayout page = newSettingsPage();
        page.addView(settingsKit.largeTitle(settingsTabLabel(menuId)), matchWrap());
        settingsMenuPages.put(menuId, page);
        settingsMenuSections.put(menuId, new ArrayList<>());
        settingsBuildingMenu = menuId;
        settingsBuildingSection = "";
        return page;
    }

    private LinearLayout settingsSection(LinearLayout page, String title, String subtitle, int previewKind) {
        return settingsSection(page, title, subtitle, previewKind, false);
    }

    /**
     * A titled block of a page. {@code explained} shows the subtitle; without it the text only helps the
     * settings search. A section that changes a picture of the player shows that picture first, unless the
     * page already pins one.
     */
    private LinearLayout settingsSection(LinearLayout page, String title, String subtitle, int previewKind, boolean explained) {
        LinearLayout section = settingsKit.vertical();
        View header = settingsKit.sectionHeader(title, explained ? subtitle : null);
        section.addView(header, matchWrap());
        if (title.equals(settingsTabLabel(settingsBuildingMenu))) {
            View heading = ((ViewGroup) header).getChildAt(0);
            heading.setVisibility(View.GONE);
            if (!explained) header.setVisibility(View.GONE);
        }
        List<String> titles = settingsMenuSections.get(settingsBuildingMenu);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = titles == null || titles.isEmpty() ? dp(4) : dp(28);
        page.addView(section, params);
        if (previewKind >= 0 && settingsMenuPreviewKind(settingsBuildingMenu) < 0) {
            SettingsPreviewView preview = newSettingsPreview(previewKind);
            settingsSectionPreviews.add(preview);
            LinearLayout.LayoutParams previewParams = matchWrap();
            previewParams.bottomMargin = dp(10);
            section.addView(preview, previewParams);
        }
        if (titles != null) titles.add(title);
        settingsBuildingSection = title;
        settingsSections.add(new SettingsSection(settingsBuildingMenu, section, previewKind));
        registerSetting(section, title, subtitle, null);
        return section;
    }

    private LinearLayout settingsGroup(LinearLayout section) {
        LinearLayout group = settingsKit.group();
        LinearLayout.LayoutParams params = matchWrap();
        int last = section.getChildCount() - 1;
        params.topMargin = last >= 0 && SettingsKit.GROUP_TAG.equals(section.getChildAt(last).getTag()) ? dp(10) : 0;
        section.addView(group, params);
        return group;
    }

    /** @param explained shows the description under the title; otherwise it only helps the settings search */
    private Switch settingsToggle(LinearLayout group, String title, String description, boolean explained) {
        Switch toggle = settingsKit.toggle(title, explained ? description : null);
        makeRemoteFocusable(toggle);
        group.addView(toggle, matchWrap());
        registerSetting(toggle, title, description, null);
        return toggle;
    }

    /** A setting whose choices open in a sheet, where its description has room. */
    private SettingsKit.ValueRow settingsChoice(LinearLayout group, String label, String description, Runnable open) {
        SettingsKit.ValueRow row = settingsKit.valueRow(label);
        makeRemoteFocusable(row);
        row.setOnClickListener(view -> open.run());
        group.addView(row, matchWrap());
        registerSetting(row, label, description, null);
        return row;
    }

    /** A short set of options beside its label. */
    private View settingsInlineChoice(LinearLayout group, String label, String description, SettingsKit.Choice choice) {
        View row = settingsKit.inlineRow(label, null, choice.view);
        focusableItems(choice);
        group.addView(row, matchWrap());
        registerSetting(row, label, description, null);
        return row;
    }

    private LinearLayout settingsRangeRow(LinearLayout group, String label, String description, SettingsKit.Range range) {
        LinearLayout row = settingsKit.rangeRow(label, null, range);
        group.addView(row, matchWrap());
        registerSetting(row, label, description, null);
        return row;
    }

    private void showSettingsChoiceSheet(String title, String description, List<SettingsKit.Option> options,
                                         String selected, SettingsSheet.ChoiceListener listener) {
        SettingsSheet sheet = new SettingsSheet(this, settingsKit, title, description);
        sheet.setChoices(options, selected, value -> {
            listener.onChoice(value);
            onSettingsControlChanged();
        });
        sheet.show();
    }

    private Switch settingsToggle(LinearLayout group, String title, String description) {
        return settingsToggle(group, title, description, false);
    }

    private LinearLayout settingsStackRow(LinearLayout group, String label, String description, View control) {
        LinearLayout row = settingsKit.stackRow(label, description, control);
        group.addView(row, matchWrap());
        registerSetting(row, label, description, null);
        return row;
    }

    private Button settingsAction(LinearLayout group, String label, String description, int kind, View.OnClickListener listener) {
        Button action = settingsKit.actionRow(label, description, kind);
        makeRemoteFocusable(action);
        action.setOnClickListener(listener);
        group.addView(action, matchWrap());
        registerSetting(action, label, description, null);
        return action;
    }

    private SettingsKit.Range settingsRange(int min, int max, int step, String unit, String label, int standard) {
        SettingsKit.Range range = settingsKit.range(min, max, step, 1, unit, label, standard);
        makeRemoteFocusable(range.seekBar);
        return range;
    }

    private void focusableItems(SettingsKit.Choice choice) {
        if (choice == null) return;
        for (View item : choice.items) makeRemoteFocusable(item);
    }

    private void registerSetting(View target, String label, String description, Runnable reveal) {
        if (target == null || label == null || label.trim().isEmpty()) return;
        settingsSearchEntries.add(new SettingsSearchEntry(settingsBuildingMenu, settingsBuildingSection,
                label.trim(), description == null ? "" : description, target, reveal));
    }

    /**
     * A row that only applies in some states (e.g. video background details). Search can still reveal it
     * while it is hidden; it then shows which setting controls it.
     */
    private View settingsConditional(View row, java.util.function.BooleanSupplier visible, String controller) {
        ViewGroup parent = (ViewGroup) row.getParent();
        int index = parent.indexOfChild(row);
        parent.removeView(row);
        LinearLayout wrapper = settingsKit.vertical();
        wrapper.addView(row, matchWrap());
        TextView note = settingsKit.text(uiFormat("settings.shown_when_format", controller), 13.5f,
                settingsKit.p.info, settingsKit.regular);
        note.setLineSpacing(dp(2), 1f);
        note.setPaddingRelative(dp(20), 0, dp(20), dp(14));
        note.setVisibility(View.GONE);
        wrapper.addView(note, matchWrap());
        parent.addView(wrapper, index, matchWrap());
        settingsConditionalRows.add(new SettingsConditionalRow(wrapper, visible, note));
        return wrapper;
    }

    private void refreshSettingsVisibility() {
        boolean announced = false;
        for (SettingsConditionalRow row : settingsConditionalRows) {
            boolean visible;
            try {
                visible = row.visible.getAsBoolean();
            } catch (RuntimeException error) {
                visible = true;
            }
            if (visible) row.revealed = false;
            boolean shown = visible || row.revealed;
            if (!announced && shown != (row.view.getVisibility() == View.VISIBLE)) {
                // Everything that moves because of this moves together.
                announced = true;
                SettingsMotion.layoutChange(settingsMenuPages.get(settingsRoute));
            }
            row.view.setVisibility(shown ? View.VISIBLE : View.GONE);
            row.view.setAlpha(visible ? 1f : 0.7f);
            row.note.setVisibility(!visible && row.revealed ? View.VISIBLE : View.GONE);
        }
        tidySettingsSections();
    }

    /** Groups and sections whose rows are all hidden disappear with their titles. */
    private void tidySettingsSections() {
        for (SettingsSection section : settingsSections) {
            ViewGroup view = (ViewGroup) section.view;
            boolean any = false;
            for (int index = 1; index < view.getChildCount(); index++) {
                View child = view.getChildAt(index);
                if (SettingsKit.GROUP_TAG.equals(child.getTag()) && child instanceof ViewGroup) {
                    child.setVisibility(hasVisibleChild((ViewGroup) child) ? View.VISIBLE : View.GONE);
                }
                if (child.getVisibility() == View.VISIBLE) any = true;
            }
            view.setVisibility(any ? View.VISIBLE : View.GONE);
        }
    }

    private static boolean hasVisibleChild(ViewGroup group) {
        for (int index = 0; index < group.getChildCount(); index++) {
            if (group.getChildAt(index).getVisibility() == View.VISIBLE) return true;
        }
        return false;
    }

    private void confirmSettingsAction(String title, String message, Runnable action) {
        SettingsSheet.confirm(this, settingsKit, title, message, ui("button.cancel"), true, action);
    }

    // ------------------------------------------------------------------ 일반 (general)
    private void buildGeneralSettingsMenu() {
        LinearLayout page = settingsMenuPage(SETTINGS_TAB_GENERAL);
        LinearLayout section = settingsSection(page, ui("section.language"), ui("section.language_desc"), -1);
        LinearLayout group = settingsGroup(section);
        uiLanguageSelectButton = settingsChoice(group, ui("setting.ui_language"), ui("setting.ui_language_desc"),
                () -> showSettingsUiLanguagePopup(uiLanguageSelectButton));
        outputLanguageSelectButton = settingsChoice(group, ui("setting.pronunciation_language"),
                ui("setting.pronunciation_language_desc"), () -> showSettingsOutputLanguagePopup(outputLanguageSelectButton));
        pronunciationNotationRow = settingsChoice(group, ui("setting.pronunciation_notation"),
                ui("setting.pronunciation_notation_desc"), this::showPronunciationNotationSheet);

        section = settingsSection(page, ui("settings.section.lyrics_display"), null, -1);
        group = settingsGroup(section);
        if (!IvLyricsBridge.isEmbedded(this)) {
            SettingsKit.FlowLayout chips = settingsKit.flow(8f, 0f);
            int[] items = {AiLyricsSettings.PREVIEW_ITEM_ORIGINAL,
                    AiLyricsSettings.PREVIEW_ITEM_PRONUNCIATION, AiLyricsSettings.PREVIEW_ITEM_TRANSLATION};
            String[] labels = {ui("preview.original"), ui("preview.pronunciation"), ui("preview.translation")};
            int[] colors = {settingsKit.p.layerOriginal, settingsKit.p.layerPhonetic, settingsKit.p.layerTranslation};
            for (int index = 0; index < items.length; index++) {
                int item = items[index];
                CheckBox chip = settingsKit.chip(labels[index], settingsKit.layerMark(colors[index], 8f));
                makeRemoteFocusable(chip);
                chip.setTag(item);
                chip.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    if (suppressSettingsEvents || aiLyricsSettings == null) return;
                    // With every item off the main screen shows no lyrics.
                    aiLyricsSettings.setPreviewItems(
                            AiLyricsSettings.normalizePreviewItems(aiLyricsSettings.snapshot().previewItems ^ item));
                    rebuildPreviewModeButtons(aiLyricsSettings.snapshot().previewItems);
                    updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
                    onSettingsControlChanged();
                });
                previewItemChips.add(chip);
                chips.addView(chip);
            }
            settingsStackRow(group, ui("setting.main_preview"), null, chips);
            registerSetting(chips, ui("setting.main_preview"), ui("setting.main_preview_desc"), null);
        }

        metadataTranslationSwitch = settingsToggle(group, ui("setting.metadata_translation"),
                ui("setting.metadata_translation_desc"));
        metadataTranslationSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setMetadataTranslationEnabled(isChecked);
            translatedTrackTitle = "";
            translatedTrackArtist = "";
            updateTrackMetadataTextViews(currentTrack);
            if (isChecked) {
                requestMetadataTranslation(true);
            }
        });

        japaneseFuriganaSwitch = settingsToggle(group, ui("setting.japanese_furigana"), ui("setting.japanese_furigana_desc"));
        japaneseFuriganaSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setJapaneseFuriganaEnabled(isChecked);
            setJapaneseFuriganaOnViews(isChecked);
            if (isChecked) {
                requestJapaneseFurigana(false);
            } else {
                setLyricsSupplementLoading(
                        lyricsSupplementPronunciationLoading,
                        lyricsSupplementTranslationLoading,
                        false
                );
                updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
            }
        });
    }

    private void showPronunciationNotationSheet() {
        if (aiLyricsSettings == null) return;
        List<SettingsKit.Option> options = new ArrayList<>();
        for (LanguageChoice choice : pronunciationNotationChoices()) {
            options.add(new SettingsKit.Option(choice.code, choice.label));
        }
        showSettingsChoiceSheet(ui("setting.pronunciation_notation"), ui("setting.pronunciation_notation_desc"), options,
                AiLyricsSettings.normalizePronunciationNotation(aiLyricsSettings.snapshot().pronunciationNotation), notation -> {
                    aiLyricsSettings.setPronunciationNotation(notation);
                    updatePronunciationNotationSelect(notation);
                    requestAiLyrics(false);
                });
    }

    // ------------------------------------------------------------------ 가사 제공자 (lyrics providers)

    private void buildProvidersSettingsMenu() {
        LinearLayout page = settingsMenuPage(SETTINGS_TAB_PROVIDERS);
        LinearLayout section = settingsSection(page, ui("section.lyrics_providers"), ui("section.lyrics_providers_desc"), -1, true);
        lyricsProviderList = settingsProviderList(true, new SettingsProviderList.Listener() {
            @Override public void onOpen(String id) { openLyricsProviderPage(id); }
            @Override public void onToggle(String id, boolean enabled) { setLyricsProviderEnabledFromSettings(id, enabled); }
            @Override public void onMove(int from, int to) { moveLyricsProviderInSettings(from, to); }
        });
        section.addView(lyricsProviderList.view, matchWrap());
        for (LyricsProviderSettings.Provider provider : LyricsProviderSettings.PROVIDERS) {
            registerSetting(lyricsProviderList.view, provider.label, "", null);
        }

        section = settingsSection(page, ui("settings.section.lookup"), ui("settings.section.lookup_desc"), -1);
        LinearLayout group = settingsGroup(section);
        preferLyricsTypeFirstSwitch = settingsToggle(group, ui("setting.lyrics_type_first"), ui("setting.lyrics_type_first_desc"));
        preferLyricsTypeFirstSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || lyricsProviderSettings == null) {
                return;
            }
            lyricsProviderSettings.setTypeFirst(isChecked);
            onLyricsProviderSettingsChanged(false);
        });
        preferSyncDataProviderSwitch = settingsToggle(group, ui("setting.prefer_sync_data_provider"),
                ui("setting.prefer_sync_data_provider_desc"));
        preferSyncDataProviderSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || lyricsProviderSettings == null) {
                return;
            }
            lyricsProviderSettings.setPreferSyncDataProvider(isChecked);
            onLyricsProviderSettingsChanged(false);
        });
        lyricsLookupChain = settingsKit.rowDescription("");
        lyricsLookupChain.setTextSize(14f);
        lyricsLookupChain.setPaddingRelative(dp(20), dp(15), dp(20), dp(15));
        group.addView(lyricsLookupChain, matchWrap());

        section = settingsSection(page, "LRCLIB", null, -1);
        group = settingsGroup(section);
        lrclibPlaybackEndpointInput = settingsKit.field("https://lrclib.example/api", false, false);
        lrclibPlaybackEndpointInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        lrclibPlaybackEndpointInput.setMinHeight(dp(48));
        lrclibPlaybackEndpointInput.setMinimumHeight(dp(48));
        lrclibPlaybackEndpointInput.setTextDirection(View.TEXT_DIRECTION_LTR);
        lrclibPlaybackEndpointInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        lrclibPlaybackEndpointInput.setContentDescription(ui("setting.lrclib_endpoint"));
        lrclibPlaybackEndpointInput.setText(lyricsProviderSettings.lrclibPlaybackEndpoint());
        settingsStackRow(group, ui("setting.lrclib_endpoint"), ui("setting.lrclib_endpoint_desc"), lrclibPlaybackEndpointInput);
        lrclibPlaybackEndpointInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable value) {
                if (suppressSettingsEvents) return;
                if (pendingLrclibEndpointSave != null) handler.removeCallbacks(pendingLrclibEndpointSave);
                pendingLrclibEndpointSave = null;
                try {
                    LrclibEndpoint.normalize(value.toString());
                    lrclibPlaybackEndpointInput.setError(null);
                    pendingLrclibEndpointSave = () -> {
                        pendingLrclibEndpointSave = null;
                        saveLrclibPlaybackEndpoint();
                    };
                    handler.postDelayed(pendingLrclibEndpointSave, 700L);
                } catch (IllegalArgumentException error) {
                    lrclibPlaybackEndpointInput.setError(ui("setting.lrclib_endpoint_error"));
                }
            }
        });
        lrclibPlaybackEndpointInput.setOnEditorActionListener((view, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            if (pendingLrclibEndpointSave != null) handler.removeCallbacks(pendingLrclibEndpointSave);
            pendingLrclibEndpointSave = null;
            saveLrclibPlaybackEndpoint();
            return false;
        });
    }

    // ------------------------------------------------------------------ AI 제공자 (AI providers)
    private void buildAiSettingsMenu() {
        SettingsKit kit = settingsKit;
        LinearLayout page = settingsMenuPage(SETTINGS_TAB_AI);
        LinearLayout section = settingsSection(page, ui("section.ai_lyrics"), ui("section.ai_lyrics_desc"), -1);
        LinearLayout group = settingsGroup(section);
        aiTranslationOwnerView = aiOwnerRow(group, ui("preview.translation"));
        aiPronunciationOwnerView = aiOwnerRow(group, ui("preview.pronunciation"));
        aiResearchRow = settingsChoice(group, researchKinds(), null, this::chooseResearchProvider);
        aiSettingsStatusView = kit.text("", 14f, kit.p.text2, kit.regular);
        aiSettingsStatusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        group.addView(kit.statusLine(aiSettingsStatusView), matchWrap());
        // Translation is switched on per language, on the page of the song.
        aiLanguageLink = makeRemoteFocusable(kit.actionRow(
                ui("tab.current_track") + " · " + ui("lyrics.tab.language"), null, SettingsKit.ACTION_NORMAL));
        aiLanguageLink.setOnClickListener(view -> {
            switchLyricsPopupTab(LYRICS_POPUP_TAB_LANGUAGE);
            settingsTrackOpener = SETTINGS_TAB_AI;
            showSettingsRoute(SETTINGS_TAB_CURRENT_TRACK, false);
        });
        group.addView(aiLanguageLink, matchWrap());

        section = settingsSection(page, ui("section.provider"), ui("setting.ai_provider_order_desc"), -1, true);
        aiProviderList = settingsProviderList(true, new SettingsProviderList.Listener() {
            @Override public void onOpen(String id) { openAiProviderPage(AiLyricsSettings.aiProviderById(id)); }
            @Override public void onToggle(String id, boolean enabled) {
                setAiProviderEnabledFromSettings(AiLyricsSettings.aiProviderById(id), enabled);
            }
            @Override public void onMove(int from, int to) { moveAiProviderInSettings(from, to); }
        });
        section.addView(aiProviderList.view, matchWrap());
        if (aiLyricsSettings != null) {
            for (String providerId : aiLyricsSettings.snapshot().aiProviderOrder) {
                AiLyricsSettings.Provider provider = AiLyricsSettings.aiProviderById(providerId);
                if (provider != null) registerSetting(aiProviderList.view, provider.label, providerDescription(provider), null);
            }
        }

        section = settingsSection(page, ui("setting.cultural_annotations"), null, SettingsPreviewView.ANNOTATION);
        group = settingsGroup(section);
        culturalAnnotationsSwitch = settingsKit.toggle(ui("setting.cultural_annotations"),
                firstSentence(ui("setting.cultural_annotations_desc")));
        makeRemoteFocusable(culturalAnnotationsSwitch);
        group.addView(culturalAnnotationsSwitch, matchWrap());
        registerSetting(culturalAnnotationsSwitch, ui("setting.cultural_annotations"), ui("setting.cultural_annotations_desc"), null);
        culturalAnnotationsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setCulturalAnnotationsEnabled(isChecked);
            refreshSettingsVisibility();
            if (isChecked) {
                requestCulturalAnnotations(false);
            } else {
                currentCulturalAnnotations = Collections.emptyList();
                currentCulturalAnnotationRequestKey = "";
                setCulturalAnnotationsLoading(false);
                applyCulturalAnnotationsToViews();
            }
        });
        View style = buildCulturalAnnotationStyleControl();
        group.addView(style, matchWrap());
        settingsConditional(style, () -> aiLyricsSettings == null || aiLyricsSettings.snapshot().culturalAnnotationsEnabled,
                ui("setting.cultural_annotations"));
        buildProviderButtons();
    }

    /** The texts that one provider writes alone, without the order of the list. */
    private String researchKinds() {
        return ui("tmi.title") + " · " + ui("setting.cultural_annotations") + " · " + ui("motion.direction_ai");
    }

    private void chooseResearchProvider() {
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        List<SettingsKit.Option> options = new ArrayList<>();
        for (AiLyricsSettings.Snapshot ready : snapshot.researchSnapshots()) {
            options.add(new SettingsKit.Option(ready.provider.id, ready.provider.label, ready.requestModel()));
        }
        showSettingsChoiceSheet(researchKinds(), null, options, snapshot.forResearch().provider.id, id -> {
            aiLyricsSettings.setProvider(id);
            updateProviderButtons();
        });
    }

    /** Which provider answers first: the kind of text at the start, the provider's name at the end. */
    private TextView aiOwnerRow(LinearLayout group, String label) {
        TextView value = settingsKit.text("", 15f, settingsKit.p.text2, settingsKit.regular);
        value.setPaddingRelative(0, dp(8), dp(8), dp(8));
        SettingsKit.AdaptiveRow row = settingsKit.inlineRow(label, null, value);
        row.setMinimumHeight(dp(52));
        group.addView(row, matchWrap());
        return value;
    }

    /** The fields of the provider being edited; one set serves every provider that needs a key. */
    private void buildProviderDetailsContainer() {
        SettingsKit kit = settingsKit;
        providerDetailsContainer = kit.vertical();

        LinearLayout account = kit.group();
        pollinationsAuthGroup = account;
        account.addView(kit.stackRow(ui("pollinations.account"), ui("pollinations.account_desc"),
                buildPollinationsAuthControl()), matchWrap());
        LinearLayout.LayoutParams accountParams = matchWrap();
        accountParams.bottomMargin = dp(10);
        providerDetailsContainer.addView(account, accountParams);

        LinearLayout fields = kit.group();
        providerDetailsContainer.addView(fields, matchWrap());
        apiKeysInput = kit.field("", true, true);
        View apiKeyRow = kit.stackRow(ui("field.api_key"), ui("field.api_key_desc"),
                kit.secretField(apiKeysInput, ui("settings.show_secret"), ui("settings.hide_secret")));
        fields.addView(apiKeyRow, matchWrap());

        LinearLayout modelControls = kit.vertical();
        modelInput = kit.field("", false, false);
        modelControls.addView(modelInput, matchWrap());
        aiModelPickerButton = kit.button(ui("button.choose_model"), SettingsKit.BUTTON_NORMAL, null);
        makeRemoteFocusable(aiModelPickerButton);
        aiModelPickerButton.setOnClickListener(view -> loadAiModels());
        modelControls.addView(aiModelPickerButton, topMargin(matchWrap(), dp(10)));
        providerModelGroup = kit.stackRow(ui("field.model"), null, modelControls);
        fields.addView(providerModelGroup, matchWrap());

        baseUrlInput = kit.field("", false, false);
        baseUrlInput.setTextDirection(View.TEXT_DIRECTION_LTR);
        providerBaseUrlGroup = kit.stackRow(ui("field.base_url"), null, baseUrlInput);
        fields.addView(providerBaseUrlGroup, matchWrap());

        LinearLayout advanced = kit.group();
        maxTokensInput = new EditText(this);
        View maxTokensRow = kit.inlineRow(ui("field.max_tokens"), "",
                kit.stepper(maxTokensInput, 256, 65536, 256, ui("field.max_tokens")));
        advanced.addView(maxTokensRow, matchWrap());
        temperatureRange = kit.range(0, 200, 1, 100, "", ui("field.temperature"), 30);
        makeRemoteFocusable(temperatureRange.seekBar);
        temperatureInput = temperatureRange.input;
        View temperatureRow = kit.rangeRow(ui("field.temperature"), null, temperatureRange);
        advanced.addView(temperatureRow, matchWrap());
        providerAdvancedGroup = advanced;
        providerDetailsContainer.addView(advanced, topMargin(matchWrap(), dp(10)));

        openAIConnectionsContainer = kit.vertical();
        providerDetailsContainer.addView(openAIConnectionsContainer, topMargin(matchWrap(), dp(28)));

        for (EditText field : new EditText[]{apiKeysInput, modelInput, baseUrlInput, maxTokensInput, temperatureInput}) {
            field.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence value, int start, int before, int count) { }
                @Override public void afterTextChanged(Editable value) {
                    if (suppressSettingsEvents || aiLyricsSettings == null) return;
                    AiLyricsSettings.Snapshot current = openProviderSnapshot();
                    aiLyricsSettings.setProviderProfile(current.provider.id, textOf(apiKeysInput), textOf(baseUrlInput),
                            textOf(modelInput), parseInt(textOf(maxTokensInput), current.maxTokens),
                            parseFloat(textOf(temperatureInput), current.temperature));
                }
            });
        }

        LinearLayout actions = kit.group();
        providerDetailsContainer.addView(actions, topMargin(matchWrap(), dp(10)));
        Button keyButton = kit.actionRow(ui("button.get_key"), null, SettingsKit.ACTION_LINK);
        makeRemoteFocusable(keyButton);
        keyButton.setOnClickListener(view -> {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(openProviderSnapshot().provider.apiKeyUrl)));
        });
        actions.addView(keyButton, matchWrap());

        Button connectionTestButton = kit.actionRow(ui("pollinations.test"), null, SettingsKit.ACTION_NORMAL);
        makeRemoteFocusable(connectionTestButton);
        connectionTestButton.setOnClickListener(view -> {
            applyAiSettingsFromUi(false);
            AiLyricsSettings.Snapshot tested = openProviderSnapshot();
            if (!tested.hasApiKey() || (!tested.provider.translationOnly() && tested.model.trim().isEmpty())) {
                showSavedToast(ui(!tested.hasApiKey() ? "status.ai_key_needed" : "status.ai_model_needed"));
                return;
            }
            connectionTestButton.setEnabled(false);
            connectionTestButton.setText(ui("pollinations.status_testing"));
            aiLyricsRepository.testConnection(tested, error -> {
                if (isFinishing() || isDestroyed()) return;
                connectionTestButton.setEnabled(true);
                connectionTestButton.setText(ui("pollinations.test"));
                AiLyricsSettings.Snapshot current = openProviderSnapshot();
                if (!current.provider.id.equals(tested.provider.id)
                        || !textOf(apiKeysInput).equals(tested.apiKeys)
                        || !textOf(modelInput).equals(tested.requestModel())
                        || !textOf(baseUrlInput).equals(tested.baseUrl)
                        || !java.util.Objects.equals(current.pollinationsAccessToken, tested.pollinationsAccessToken)) return;
                showSavedToast(ui(error == null ? "pollinations.status_valid" : "pollinations.status_invalid")
                        + (error == null ? "" : " · " + error));
            });
        });
        actions.addView(connectionTestButton, matchWrap());

        Button applyButton = kit.actionRow(ui("tmi.regenerate"), ui("settings.ai_autosave"), SettingsKit.ACTION_NORMAL);
        makeRemoteFocusable(applyButton);
        applyButton.setOnClickListener(view -> {
            applyAiSettingsFromUi();
            translatedTrackTitle = "";
            translatedTrackArtist = "";
            updateTrackMetadataTextViews(currentTrack);
            requestMetadataTranslation(true);
            requestAiLyrics(true);
        });
        actions.addView(applyButton, matchWrap());

        Runnable reveal = this::revealSelectedAiConnection;
        registerSetting(pollinationsAuthGroup, ui("pollinations.account"), ui("pollinations.account_desc"), reveal);
        registerSetting(providerBaseUrlGroup, ui("field.base_url"), ui("field.base_url_desc"), reveal);
        registerSetting(providerModelGroup, ui("field.model"), ui("field.model_desc"), reveal);
        registerSetting(aiModelPickerButton, ui("button.choose_model"), "", reveal);
        registerSetting(apiKeyRow, ui("field.api_key"), ui("field.api_key_desc"), reveal);
        registerSetting(maxTokensRow, ui("field.max_tokens"), "", reveal);
        registerSetting(temperatureRow, ui("field.temperature"), "", reveal);
        registerSetting(applyButton, ui("tmi.regenerate"), ui("settings.ai_autosave"), reveal);
        registerSetting(keyButton, ui("button.get_key"), "", reveal);
        registerSetting(connectionTestButton, ui("pollinations.test"), "", reveal);
    }

    private void clearAiProviderDetails() {
        if (localAiSettingsView != null) detachFromParent(localAiSettingsView);
        // Rebuilt with the current palette the next time its page opens.
        localAiSettingsView = null;
        providerDetailsContainer = null;
        providerBaseUrlGroup = providerModelGroup = providerAdvancedGroup = null;
        pollinationsAuthGroup = null;
        pollinationsAuthStatusView = pollinationsAuthCodeView = null;
        pollinationsAuthConnectButton = pollinationsAuthOpenButton = pollinationsAuthTestButton = pollinationsAuthDisconnectButton = null;
        apiKeysInput = modelInput = baseUrlInput = maxTokensInput = temperatureInput = null;
        temperatureRange = null;
        aiModelPickerButton = null;
        openAIConnectionsContainer = null;
        openAIConnectionList = null;
    }

    private void buildAiProviderPage() {
        settingsAiProviderBody = settingsKit.vertical();
        settingsMenuPage(SETTINGS_ROUTE_AI_PROVIDER).addView(settingsAiProviderBody, matchWrap());
        // The settings search files these fields under the AI menu.
        settingsBuildingMenu = SETTINGS_TAB_AI;
        settingsBuildingSection = ui("settings.section.connections");
        buildProviderDetailsContainer();
        renderAiProviderPage();
    }

    /** The settings with the profile of the provider whose page is open; its fields belong to that one. */
    private AiLyricsSettings.Snapshot openProviderSnapshot() {
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        AiLyricsSettings.Snapshot open = snapshot.forProvider(settingsAiProviderId);
        return open == null ? snapshot : open;
    }

    private void openAiProviderPage(AiLyricsSettings.Provider provider) {
        if (provider == null || aiLyricsSettings == null) return;
        applyAiSettingsFromUi(false);
        settingsAiProviderId = provider.id;
        settingsPage(SETTINGS_ROUTE_AI_PROVIDER);
        populateAiSettingsUi();
        renderAiProviderPage();
        showSettingsRoute(SETTINGS_ROUTE_AI_PROVIDER, false);
    }

    private void renderAiProviderPage() {
        AiLyricsSettings.Provider provider = AiLyricsSettings.aiProviderById(settingsAiProviderId);
        LinearLayout body = settingsAiProviderBody;
        if (body == null || provider == null || aiLyricsSettings == null) return;
        SettingsKit kit = settingsKit;
        ((TextView) ((ViewGroup) body.getParent()).getChildAt(0)).setText(provider.label);
        if (providerDetailsContainer != null) detachFromParent(providerDetailsContainer);
        if (localAiSettingsView != null) detachFromParent(localAiSettingsView);
        body.removeAllViews();
        TextView description = kit.rowDescription(providerDescription(provider));
        description.setPaddingRelative(dp(20), 0, dp(20), dp(16));
        body.addView(description, matchWrap());
        if (provider.localModel) {
            // Translation runs on the phone itself, so the page says up front that it needs a high-end device.
            LinearLayout.LayoutParams noteParams = matchWrap();
            noteParams.bottomMargin = dp(12);
            body.addView(kit.note(ui("local_ai.performance_note"), SettingsKit.TONE_WARN), noteParams);
        }
        LinearLayout use = kit.group();
        Switch enabled = kit.toggle(ui("lyrics_provider.enabled"), null);
        enabled.setContentDescription(uiFormat("setting.ai_provider_toggle_format", provider.label));
        enabled.setChecked(aiLyricsSettings.snapshot().isAiProviderEnabled(provider.id));
        makeRemoteFocusable(enabled);
        enabled.setOnCheckedChangeListener((button, checked) -> {
            setAiProviderEnabledFromSettings(provider, checked);
            renderAiProviderOrder(use, provider);
        });
        use.addView(enabled, matchWrap());
        renderAiProviderOrder(use, provider);
        LinearLayout.LayoutParams useParams = matchWrap();
        useParams.bottomMargin = dp(10);
        body.addView(use, useParams);
        if (provider.localModel) {
            if (localAiSettingsView == null) localAiSettingsView = new LocalAiSettingsView(this, aiLyricsSettings, kit);
            LinearLayout local = kit.group();
            LinearLayout inset = kit.vertical();
            inset.setPaddingRelative(dp(20), dp(18), dp(20), dp(20));
            inset.addView(localAiSettingsView, matchWrap());
            local.addView(inset, matchWrap());
            body.addView(local, matchWrap());
        } else if (!provider.keyless && providerDetailsContainer != null) {
            body.addView(providerDetailsContainer, matchWrap());
        }
    }

    /** Moving a provider without dragging, for keyboards, remotes and screen readers. */
    private void renderAiProviderOrder(LinearLayout group, AiLyricsSettings.Provider provider) {
        List<String> order = enabledAiProviders();
        int place = order.indexOf(provider.id);
        SettingsMotion.layoutChange(settingsMenuPages.get(settingsRoute));
        while (group.getChildCount() > 1) group.removeViewAt(1);
        if (place < 0 || order.size() < 2) return;
        group.addView(settingsKit.inlineRow(providerPlace(place, order.size()), null,
                providerOrderControls(place, order.size(), provider.label,
                        () -> { moveAiProviderInSettings(place, place - 1); renderAiProviderOrder(group, provider); },
                        () -> { moveAiProviderInSettings(place, place + 1); renderAiProviderOrder(group, provider); })), matchWrap());
    }

    private List<String> enabledAiProviders() {
        List<String> enabled = new ArrayList<>();
        if (aiLyricsSettings == null) return enabled;
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        for (String providerId : snapshot.aiProviderOrder) {
            if (AiLyricsSettings.aiProviderById(providerId) != null && snapshot.isAiProviderEnabled(providerId)) enabled.add(providerId);
        }
        return enabled;
    }

    /** Places are counted among the providers in use; the ones that are off keep their stored order. */
    private void moveAiProviderInSettings(int from, int to) {
        List<String> enabled = enabledAiProviders();
        if (from == to || from < 0 || to < 0 || from >= enabled.size() || to >= enabled.size()) return;
        aiLyricsSettings.moveAiProvider(enabled.get(from), enabled.get(to), to > from);
        buildProviderButtons();
    }

    private void setAiProviderEnabledFromSettings(AiLyricsSettings.Provider provider, boolean enabled) {
        if (suppressSettingsEvents || aiLyricsSettings == null) return;
        aiLyricsSettings.setAiProviderEnabled(provider.id, enabled);
        buildProviderButtons();
        requestAiLyrics(true);
    }

    private void revealSelectedAiConnection() {
        if (aiLyricsSettings != null) openAiProviderPage(aiLyricsSettings.snapshot().provider);
    }

    // ------------------------------------------------------------------ 외관 (appearance)
    /** Pictures of the three alignments; their names are read out instead of shown. */
    private List<SettingsKit.Option> alignmentOptions() {
        List<SettingsKit.Option> options = new ArrayList<>();
        String[][] alignments = {
                {AiLyricsSettings.LYRICS_ALIGN_LEFT, "alignLeft"},
                {AiLyricsSettings.LYRICS_ALIGN_CENTER, "alignCenter"},
                {AiLyricsSettings.LYRICS_ALIGN_RIGHT, "alignRight"}
        };
        for (String[] alignment : alignments) {
            options.add(new SettingsKit.Option(alignment[0], "", lyricsAlignmentLabel(alignment[0]))
                    .icon(settingsKit.icon(alignment[1], settingsKit.p.text3, 20f)));
        }
        return options;
    }

    private void buildAppearanceSettingsMenu() {
        LinearLayout page = settingsMenuPage(SETTINGS_TAB_APPEARANCE);
        boolean embedded = IvLyricsBridge.isEmbedded(this);

        LinearLayout section = settingsSection(page, ui("settings.section.layout"), null, SettingsPreviewView.LYRICS);
        LinearLayout group = settingsGroup(section);
        lyricsAlignmentChoice = settingsKit.segmented(alignmentOptions(), AiLyricsSettings.LYRICS_ALIGN_LEFT, alignment -> {
            if (aiLyricsSettings == null) return;
            aiLyricsSettings.setLyricsTextAlignment(alignment);
            AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
            rebuildLyricsAlignmentButtons(snapshot.lyricsTextAlignment);
            applyLyricsTextAlignmentSetting(snapshot);
        });
        settingsInlineChoice(group, ui("setting.lyrics_alignment"), ui("setting.lyrics_alignment_desc"), lyricsAlignmentChoice);

        section = settingsSection(page, ui("section.background"), ui("section.background_desc"), SettingsPreviewView.LYRICS);
        group = settingsGroup(section);
        List<SettingsKit.Option> modes = new ArrayList<>();
        int solidColor = parseColor(aiLyricsSettings == null ? "#1e3a8a" : aiLyricsSettings.snapshot().background.solidColor,
                Color.rgb(30, 58, 138));
        backgroundSolidModeVisual = null;
        for (AiLyricsSettings.BackgroundMode mode : AiLyricsSettings.BACKGROUND_MODES) {
            View visual = settingsKit.modeVisual(backgroundModeVisual(mode.id), solidColor);
            if (AiLyricsSettings.BACKGROUND_MODE_SOLID.equals(mode.id)) backgroundSolidModeVisual = visual;
            modes.add(new SettingsKit.Option(mode.id, backgroundModeLabel(mode.id), backgroundModeDescription(mode.id)).visual(visual));
        }
        backgroundModeChoice = settingsKit.tiles(modes, AiLyricsSettings.BACKGROUND_MODE_GRADIENT, 4, modeId -> {
            if (aiLyricsSettings == null) return;
            aiLyricsSettings.setBackgroundMode(modeId);
            AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
            updateBackgroundSettingsUi(snapshot, true);
            applyBackgroundSettings(snapshot);
        });
        focusableItems(backgroundModeChoice);
        LinearLayout modeRow = settingsKit.vertical();
        modeRow.setPaddingRelative(dp(12), dp(12), dp(12), dp(8));
        modeRow.addView(backgroundModeChoice.view, matchWrap());
        group.addView(modeRow, matchWrap());
        registerSetting(modeRow, ui("setting.background_mode"), ui("setting.background_mode_desc"), null);
        for (SettingsKit.Option mode : modes) registerSetting(modeRow, mode.label, mode.description, null);

        String backgroundLabel = ui("setting.background_mode");
        videoFallbackChoice = settingsKit.segmented(fallbackOptions(), AiLyricsSettings.BACKGROUND_MODE_GRADIENT,
                value -> applyAppearanceChoice(AppearanceOptions.FALLBACK, value));
        focusableItems(videoFallbackChoice);
        settingsConditional(settingsStackRow(group, ui("appearance.fallback"), null, videoFallbackChoice.view),
                this::isGlobalVideoBackground, backgroundLabel);
        List<SettingsKit.Option> aspects = new ArrayList<>();
        aspects.add(new SettingsKit.Option("fit", ui("appearance.video_fit")));
        aspects.add(new SettingsKit.Option("fill", ui("appearance.video_fill")));
        aspects.add(new SettingsKit.Option("stretch", ui("appearance.video_stretch")));
        videoAspectChoice = settingsKit.segmented(aspects, "fill",
                value -> applyAppearanceChoice(AppearanceOptions.VIDEO_ASPECT, value));
        focusableItems(videoAspectChoice);
        settingsConditional(settingsStackRow(group, ui("appearance.video_aspect"), null, videoAspectChoice.view),
                this::isGlobalVideoBackground, backgroundLabel);
        videoEdgeToEdgeSwitch = settingsToggle(group, ui("appearance.video_edges"), null);
        videoEdgeToEdgeSwitch.setOnCheckedChangeListener((button, value) ->
                applyAppearanceToggle(AppearanceOptions.VIDEO_EDGES, value));
        settingsConditional(videoEdgeToEdgeSwitch, this::isGlobalVideoBackground, backgroundLabel);
        SettingsKit.Range videoScale = settingsRange(100, 180, 1, "%", ui("setting.video_scale"), 100);
        backgroundVideoScaleSeekBar = videoScale.seekBar;
        videoScale.listener = (value, commit) -> {
            if (!commit || suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setBackgroundVideoScale(value);
            AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
            updateBackgroundSettingsUi(snapshot, false);
            applyBackgroundSettings(snapshot);
        };
        backgroundVideoScaleGroup = settingsConditional(
                settingsRangeRow(group, ui("setting.video_scale"), ui("setting.video_scale_desc"), videoScale),
                this::isGlobalVideoBackground, backgroundLabel);
        View solidColorRow = settingsKit.inlineRow(ui("field.solid_color"), null, buildBackgroundSolidColorControl());
        group.addView(solidColorRow, matchWrap());
        registerSetting(solidColorRow, ui("field.solid_color"), ui("field.solid_color_desc"), null);
        backgroundSolidColorGroup = settingsConditional(solidColorRow, this::isGlobalSolidBackground, backgroundLabel);

        SettingsKit.Range brightness = settingsRange(0, 100, 1, "%", ui("setting.brightness"), 30);
        backgroundBrightnessSeekBar = brightness.seekBar;
        brightness.listener = (value, commit) -> {
            if (!commit || suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setBackgroundBrightness(value);
            AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
            updateBackgroundSettingsUi(snapshot, false);
            applyBackgroundSettings(snapshot);
        };
        settingsRangeRow(group, ui("setting.brightness"), ui("setting.brightness_desc"), brightness);
        SettingsKit.Range blur = settingsRange(0, 100, 1, "%", ui("setting.blur"), 20);
        backgroundBlurSeekBar = blur.seekBar;
        blur.listener = (value, commit) -> {
            if (!commit || suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setBackgroundBlur(value);
            AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
            updateBackgroundSettingsUi(snapshot, false);
            applyBackgroundSettings(snapshot);
        };
        settingsRangeRow(group, ui("setting.blur"), ui("setting.blur_desc"), blur);
        backgroundNoiseSwitch = settingsToggle(group, ui("setting.noise"), ui("setting.noise_desc"));
        backgroundNoiseSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setBackgroundNoise(isChecked);
            applyBackgroundSettings(aiLyricsSettings.snapshot());
            onSettingsControlChanged();
        });
        backgroundReduceMotionSwitch = settingsToggle(group, ui("setting.reduce_motion"), ui("setting.reduce_motion_desc"), true);
        backgroundReduceMotionSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setBackgroundReduceMotion(isChecked);
            applyBackgroundSettings(aiLyricsSettings.snapshot());
        });
        backgroundArtworkFixedSwitch = settingsToggle(group, ui("appearance.artwork_fixed"), ui("appearance.artwork_fixed_desc"));
        backgroundArtworkFixedSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) return;
            aiLyricsSettings.setAppearanceToggle(AppearanceOptions.ARTWORK_FIXED, isChecked);
            applyBackgroundSettings(aiLyricsSettings.snapshot());
        });
        if (embedded) {
            playerCardBackgroundSwitch = settingsToggle(group, ui("setting.player_card_background"),
                    ui("setting.player_card_background_desc"));
            playerCardBackgroundSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (suppressSettingsEvents || aiLyricsSettings == null) return;
                aiLyricsSettings.setPlayerCardBackgroundEnabled(isChecked);
            });
        }

        section = settingsSection(page, ui("section.typography"), ui("section.typography_desc"), SETTINGS_PREVIEW_TYPOGRAPHY);
        List<AiLyricsSettings.TypographySlot> mainSlots = new ArrayList<>();
        List<AiLyricsSettings.TypographySlot> lyricsSlots = new ArrayList<>();
        for (AiLyricsSettings.TypographySlot slot : AiLyricsSettings.TYPOGRAPHY_SLOTS) {
            if (slot.id.startsWith("lyrics_")) lyricsSlots.add(slot); else mainSlots.add(slot);
        }
        typographyMainList = null;
        typographyGroupChoice = null;
        if (!embedded) {
            List<SettingsKit.Option> groups = new ArrayList<>();
            groups.add(new SettingsKit.Option("main", ui("settings.typography_main")));
            groups.add(new SettingsKit.Option("lyrics", ui("settings.typography_lyrics")));
            typographyGroupChoice = settingsKit.segmented(groups, "main", this::showTypographyGroup);
            // On the page itself the track needs its own shade: the chosen half is as light as a group.
            typographyGroupChoice.view.setBackground(settingsKit.rect(
                    settingsKit.p.dark ? settingsKit.p.surface : settingsKit.p.surface3, 12f));
            focusableItems(typographyGroupChoice);
            LinearLayout.LayoutParams switchParams = matchWrap();
            switchParams.bottomMargin = dp(10);
            section.addView(typographyGroupChoice.view, switchParams);
            typographyMainList = buildTypographySettingsList(mainSlots);
            // Switched by the segmented control, so it does not take part in empty-group tidying.
            typographyMainList.setTag(null);
            section.addView(typographyMainList, matchWrap());
        }
        typographyLyricsList = buildTypographySettingsList(lyricsSlots);
        if (!embedded) {
            typographyLyricsList.setTag(null);
            typographyLyricsList.setVisibility(View.GONE);
        }
        section.addView(typographyLyricsList, matchWrap());

        section = settingsSection(page, ui("section.speaker_colors"), ui("section.speaker_colors_desc"), SettingsPreviewView.SPEAKERS);
        group = settingsGroup(section);
        useSyncCreatorSpeakerColorsSwitch = settingsToggle(group, ui("setting.creator_speaker_colors"),
                ui("setting.creator_speaker_colors_desc"), true);
        useSyncCreatorSpeakerColorsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setUseSyncCreatorSpeakerColors(isChecked);
            applySpeakerColorSettings(aiLyricsSettings.snapshot());
            onSettingsControlChanged();
        });
        buildSpeakerColorSettingsList(group);

        section = settingsSection(page, ui("settings.section.lyrics_screen"), null, -1);
        group = settingsGroup(section);
        titleTapRow = settingsChoice(group, ui("appearance.title_tap"), null, () -> showSettingsChoiceSheet(
                ui("appearance.title_tap"), null, titleTapOptions(), aiLyricsSettings.titleTapAction(),
                value -> applyAppearanceChoice(AppearanceOptions.TITLE_ACTION, value)));
        landscapeShowOriginalSwitch = settingsToggle(group, ui("appearance.landscape_original"), null);
        landscapeShowOriginalSwitch.setOnCheckedChangeListener((button, value) ->
                applyAppearanceToggle(AppearanceOptions.LANDSCAPE_ORIGINAL, value));
        landscapeShowArtworkSwitch = settingsToggle(group, ui("appearance.landscape_artwork"), null);
        landscapeShowArtworkSwitch.setOnCheckedChangeListener((button, value) ->
                applyAppearanceToggle(AppearanceOptions.LANDSCAPE_ARTWORK, value));
        showLyricsNotFoundSwitch = settingsToggle(group, ui("appearance.empty_notice"), null);
        showLyricsNotFoundSwitch.setOnCheckedChangeListener((button, value) ->
                applyAppearanceToggle(AppearanceOptions.EMPTY_NOTICE, value));
    }

    private List<SettingsKit.Option> titleTapOptions() {
        List<SettingsKit.Option> options = new ArrayList<>();
        options.add(new SettingsKit.Option("player", ui("appearance.title_player")));
        options.add(new SettingsKit.Option("disabled", ui("appearance.title_disabled")));
        options.add(new SettingsKit.Option("album", ui("appearance.title_album")));
        options.add(new SettingsKit.Option("context", ui("appearance.title_context")));
        return options;
    }

    /** The gist of a long description. Languages without sentence marks keep all of it. */
    static String firstSentence(String text) {
        for (int index = 0; index < text.length(); index++) {
            char mark = text.charAt(index);
            boolean spaced = index + 1 < text.length() && text.charAt(index + 1) == ' ';
            if (mark == '。' || mark == '।' || mark == '۔' || (mark == '.' && spaced)) return text.substring(0, index + 1);
        }
        return text;
    }

    private static String optionLabel(List<SettingsKit.Option> options, String value) {
        for (SettingsKit.Option option : options) if (option.value.equals(value)) return option.label;
        return "";
    }

    private List<SettingsKit.Option> fallbackOptions() {
        List<SettingsKit.Option> options = new ArrayList<>();
        for (String mode : new String[]{AiLyricsSettings.BACKGROUND_MODE_GRADIENT,
                AiLyricsSettings.BACKGROUND_MODE_BLUR_GRADIENT, AiLyricsSettings.BACKGROUND_MODE_SOLID}) {
            options.add(new SettingsKit.Option(mode, backgroundModeLabel(mode)));
        }
        return options;
    }

    private int backgroundModeVisual(String mode) {
        String normalized = AiLyricsSettings.normalizeBackgroundMode(mode);
        if (AiLyricsSettings.BACKGROUND_MODE_BLUR_GRADIENT.equals(normalized)) return SettingsKit.VISUAL_BLUR;
        if (AiLyricsSettings.BACKGROUND_MODE_VIDEO.equals(normalized)) return SettingsKit.VISUAL_VIDEO;
        if (AiLyricsSettings.BACKGROUND_MODE_SOLID.equals(normalized)) return SettingsKit.VISUAL_SOLID;
        return SettingsKit.VISUAL_ALBUM;
    }

    private boolean isGlobalVideoBackground() {
        return aiLyricsSettings != null && AiLyricsSettings.BACKGROUND_MODE_VIDEO.equals(
                AiLyricsSettings.normalizeBackgroundMode(aiLyricsSettings.snapshot().background.mode));
    }

    private boolean isGlobalSolidBackground() {
        if (aiLyricsSettings == null) return false;
        String mode = AiLyricsSettings.normalizeBackgroundMode(aiLyricsSettings.snapshot().background.mode);
        return AiLyricsSettings.BACKGROUND_MODE_SOLID.equals(mode)
                || (AiLyricsSettings.BACKGROUND_MODE_VIDEO.equals(mode)
                && AiLyricsSettings.BACKGROUND_MODE_SOLID.equals(aiLyricsSettings.videoFallback()));
    }

    private void applyAppearanceChoice(String key, String value) {
        if (aiLyricsSettings == null) return;
        aiLyricsSettings.setAppearanceChoice(key, value);
        updateBackgroundSettingsUi(aiLyricsSettings.snapshot(), false);
        applyBackgroundSettings(aiLyricsSettings.snapshot());
        syncAppearanceOptionControls();
    }

    private void applyAppearanceToggle(String key, boolean value) {
        if (suppressSettingsEvents || aiLyricsSettings == null) return;
        aiLyricsSettings.setAppearanceToggle(key, value);
        applyMobileAppearance();
    }

    private void syncAppearanceOptionControls() {
        if (aiLyricsSettings == null) return;
        if (videoFallbackChoice != null) videoFallbackChoice.select(aiLyricsSettings.videoFallback());
        if (videoAspectChoice != null) videoAspectChoice.select(aiLyricsSettings.videoAspect());
        if (titleTapRow != null) titleTapRow.setValue(optionLabel(titleTapOptions(), aiLyricsSettings.titleTapAction()));
        boolean previous = suppressSettingsEvents;
        suppressSettingsEvents = true;
        if (videoEdgeToEdgeSwitch != null) videoEdgeToEdgeSwitch.setChecked(aiLyricsSettings.videoEdgeToEdge());
        if (landscapeShowOriginalSwitch != null) landscapeShowOriginalSwitch.setChecked(aiLyricsSettings.landscapeShowOriginal());
        if (landscapeShowArtworkSwitch != null) landscapeShowArtworkSwitch.setChecked(aiLyricsSettings.landscapeShowArtwork());
        if (showLyricsNotFoundSwitch != null) showLyricsNotFoundSwitch.setChecked(aiLyricsSettings.showLyricsNotFound());
        if (backgroundArtworkFixedSwitch != null) backgroundArtworkFixedSwitch.setChecked(aiLyricsSettings.backgroundArtworkFixed());
        suppressSettingsEvents = previous;
    }

    private void showTypographyGroup(String groupId) {
        boolean main = "main".equals(groupId) && typographyMainList != null;
        SettingsMotion.layoutChange(settingsMenuPages.get(settingsRoute));
        if (typographyMainList != null) typographyMainList.setVisibility(main ? View.VISIBLE : View.GONE);
        if (typographyLyricsList != null) typographyLyricsList.setVisibility(main ? View.GONE : View.VISIBLE);
        if (typographyGroupChoice != null && !groupId.equals(typographyGroupChoice.selected)) {
            typographyGroupChoice.select(groupId);
        }
        updateSettingsPreviewKind();
    }

    // ------------------------------------------------------------------ 동작 (behaviour)

    private void buildBehaviorSettingsMenu() {
        LinearLayout page = settingsMenuPage(SETTINGS_TAB_LYRICS);
        LinearLayout section = settingsSection(page, ui("settings.section.interlude"), null, -1);
        LinearLayout group = settingsGroup(section);
        autoInstrumentalBreakSwitch = settingsToggle(group, ui("setting.auto_interlude"), ui("setting.auto_interlude_desc"), true);
        autoInstrumentalBreakSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setAutoInstrumentalBreakEnabled(isChecked);
            setAutoInstrumentalBreakOnViews(isChecked);
        });
        // Labels also apply to explicit ♪ interlude lines, so this stays visible with detection off.
        interludeLabelsSwitch = settingsToggle(group, ui("setting.interlude_labels"), ui("setting.interlude_labels_desc"));
        interludeLabelsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setInterludeLabelsEnabled(isChecked);
            setInterludeLabelsOnViews(isChecked);
            updateLyricPreview(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
        });

        section = settingsSection(page, ui("settings.section.karaoke"), null, -1);
        group = settingsGroup(section);
        syncedLyricsKaraokeSwitch = settingsToggle(group, ui("setting.synced_karaoke_animation"),
                ui("setting.synced_karaoke_animation_desc"), true);
        syncedLyricsKaraokeSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setSyncedLyricsKaraokeAnimationEnabled(isChecked);
            setSyncedLyricsKaraokeAnimationOnViews(isChecked);
        });
        List<SettingsKit.Option> granularities = new ArrayList<>();
        for (String granularity : new String[]{AiLyricsSettings.KARAOKE_DISPLAY_CHARACTER,
                AiLyricsSettings.KARAOKE_DISPLAY_WORD, AiLyricsSettings.KARAOKE_DISPLAY_LINE}) {
            granularities.add(new SettingsKit.Option(granularity, ui("karaoke.display." + granularity)));
        }
        karaokeDisplayGranularityChoice = settingsKit.segmented(granularities, AiLyricsSettings.KARAOKE_DISPLAY_CHARACTER,
                granularity -> {
                    if (aiLyricsSettings == null) return;
                    aiLyricsSettings.setKaraokeDisplayGranularity(granularity);
                    AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
                    rebuildKaraokeDisplayGranularityButtons(snapshot.karaokeDisplayGranularity);
                    setKaraokeDisplayGranularityOnViews(snapshot.karaokeDisplayGranularity);
                });
        settingsInlineChoice(group, ui("setting.karaoke_display_granularity"), ui("setting.karaoke_display_granularity_desc"),
                karaokeDisplayGranularityChoice);
        karaokeBounceSwitch = settingsToggle(group, ui("setting.karaoke_bounce_effect"), ui("setting.karaoke_bounce_effect_desc"), true);
        karaokeBounceSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setKaraokeBounceEffectEnabled(isChecked);
            setKaraokeBounceEffectOnViews(isChecked);
            setKaraokeExpressiveMotionOnViews(aiLyricsSettings.karaokeExpressiveMotionEnabled());
            refreshSettingsVisibility();
        });
        karaokeMotionStyleRow = settingsChoice(group, ui("setting.karaoke_motion_style"), ui("setting.karaoke_motion_style_desc"), () -> {
            List<SettingsKit.Option> styles = new ArrayList<>();
            for (String style : new String[]{AiLyricsSettings.KARAOKE_MOTION_CLASSIC, AiLyricsSettings.KARAOKE_MOTION_EXPRESSIVE}) {
                styles.add(new SettingsKit.Option(style, ui("karaoke.motion." + style)));
            }
            showSettingsChoiceSheet(ui("setting.karaoke_motion_style"), ui("setting.karaoke_motion_style_desc"), styles,
                    aiLyricsSettings.karaokeMotionStyle(), style -> {
                        aiLyricsSettings.setKaraokeMotionStyle(style);
                        setKaraokeExpressiveMotionOnViews(aiLyricsSettings.karaokeExpressiveMotionEnabled());
                        karaokeMotionStyleRow.setValue(ui("karaoke.motion." + style));
                    });
        });
        // Expressive motion is a style of the bounce, so it needs the bounce on.
        settingsConditional(karaokeMotionStyleRow,
                () -> aiLyricsSettings == null || aiLyricsSettings.snapshot().karaokeBounceEffectEnabled,
                ui("setting.karaoke_bounce_effect"));
        syncedPronunciationSwitch = settingsToggle(group, ui("setting.synced_pronunciation"),
                ui("setting.synced_pronunciation_desc"), true);
        syncedPronunciationSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            setSyncedPronunciation(isChecked);
            refreshSettingsVisibility();
        });
        pronunciationFillSwitch = settingsToggle(group, ui("setting.pronunciation_karaoke_fill"),
                ui("setting.pronunciation_karaoke_fill_desc"), true);
        pronunciationFillSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            setPronunciationKaraokeFill(isChecked);
        });
        // The fill splits the pronunciation by sung unit, so it needs synced pronunciation.
        settingsConditional(pronunciationFillSwitch,
                () -> aiLyricsSettings == null || aiLyricsSettings.syncedPronunciationEnabled(),
                ui("setting.synced_pronunciation"));
    }

    // ------------------------------------------------------------------ 플레이어 (player)

    private void buildPlayerSettingsMenu() {
        LinearLayout page = settingsMenuPage(SETTINGS_TAB_PLAYER);
        LinearLayout section = settingsSection(page, ui("section.player"), null, -1);
        LinearLayout group = settingsGroup(section);
        keepScreenOnSwitch = settingsToggle(group, ui("setting.keep_screen_on"), ui("setting.keep_screen_on_desc"));
        keepScreenOnSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setKeepScreenOn(isChecked);
            applyKeepScreenOnSetting(aiLyricsSettings.snapshot());
        });
        // The rest belongs to the app's own player, which Spotify's lyrics sheet does not have.
        if (IvLyricsBridge.isEmbedded(this)) return;
        albumArtOpenLpSwitch = settingsToggle(group, ui("setting.album_art_open_lp"),
                ui("setting.album_art_open_lp_desc"));
        albumArtOpenLpSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) return;
            aiLyricsSettings.setAlbumArtOpenLp(checked);
            updateArtworkTapHint(artworkView);
        });

        section = settingsSection(page, ui("settings.section.landscape"), null, -1);
        group = settingsGroup(section);
        landscapeAutoHideControlsSwitch = settingsToggle(group, ui("setting.landscape_auto_hide"), ui("setting.landscape_auto_hide_desc"));
        landscapeAutoHideControlsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setLandscapeAutoHideControls(isChecked);
            applyLandscapeControlsAutoHideSetting();
        });
        landscapeCenterNoLyricsSwitch = settingsToggle(group, ui("setting.landscape_center_no_lyrics"),
                ui("setting.landscape_center_no_lyrics_desc"));
        landscapeCenterNoLyricsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setLandscapeCenterNoLyrics(isChecked);
            applyLandscapeNoLyricsLayout(true);
        });

        section = settingsSection(page, ui("section.pip"), ui("section.pip_desc"), SettingsPreviewView.PIP);
        group = settingsGroup(section);
        pipShowArtworkSwitch = settingsToggle(group, ui("setting.pip_show_artwork"), ui("setting.pip_show_artwork_desc"));
        pipShowArtworkSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setPipShowArtwork(isChecked);
            rebuildPictureInPictureStageContent();
            updatePictureInPictureParamsIfNeeded();
            onSettingsControlChanged();
        });
        List<SettingsKit.Option> orientations = new ArrayList<>();
        String[][] orientationIcons = {
                {AiLyricsSettings.PIP_ORIENTATION_LANDSCAPE, "landscape"},
                {AiLyricsSettings.PIP_ORIENTATION_PORTRAIT, "portrait"},
                {AiLyricsSettings.PIP_ORIENTATION_SQUARE, "square"}
        };
        for (String[] orientation : orientationIcons) {
            orientations.add(new SettingsKit.Option(orientation[0], "", pipOrientationLabel(orientation[0]))
                    .icon(settingsKit.icon(orientation[1], settingsKit.p.text3, 20f)));
        }
        pipOrientationChoice = settingsKit.segmented(orientations, AiLyricsSettings.PIP_ORIENTATION_SQUARE, orientation -> {
            if (aiLyricsSettings == null) return;
            aiLyricsSettings.setPipOrientation(orientation);
            AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
            rebuildPictureInPictureOrientationButtons(snapshot.pipOrientation);
            rebuildPictureInPictureStageContent();
            updatePictureInPictureParamsIfNeeded();
        });
        settingsInlineChoice(group, ui("setting.pip_orientation"), ui("setting.pip_orientation_desc"), pipOrientationChoice);
        pipLyricsAlignmentChoice = settingsKit.segmented(alignmentOptions(), AiLyricsSettings.LYRICS_ALIGN_CENTER, alignment -> {
            if (aiLyricsSettings == null) return;
            aiLyricsSettings.setPipLyricsTextAlignment(alignment);
            AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
            rebuildPipLyricsAlignmentButtons(snapshot.pipLyricsTextAlignment);
            applyLyricsTextAlignmentSetting(snapshot);
        });
        settingsInlineChoice(group, ui("setting.pip_lyrics_alignment"), ui("setting.pip_lyrics_alignment_desc"),
                pipLyricsAlignmentChoice);
        SettingsKit.Range pipSize = settingsRange(50, 180, 1, "%", ui("setting.pip_lyrics_size"), 150);
        pipLyricsSizeSeekBar = pipSize.seekBar;
        pipSize.listener = (value, commit) -> {
            if (commit || suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            aiLyricsSettings.setPipLyricsSizePercent(value);
            applyTypographySettings(aiLyricsSettings.snapshot());
        };
        settingsRangeRow(group, ui("setting.pip_lyrics_size"), ui("setting.pip_lyrics_size_desc"), pipSize);
    }

    // ------------------------------------------------------------------ LP 모드 (LP mode)

    private void buildVinylSettingsMenu() {
        LinearLayout page = settingsMenuPage(SETTINGS_TAB_VINYL);
        LinearLayout section = settingsSection(page, ui("vinyl.mode"), ui("vinyl.settings.subtitle"), SettingsPreviewView.VINYL);
        LinearLayout group = settingsGroup(section);
        SettingsKit.Range albumSize = settingsRange(70, 140, 1, "%", ui("vinyl.settings.album_size"), 100);
        vinylAlbumSizeSeekBar = albumSize.seekBar;
        albumSize.listener = vinylRangeListener(value -> aiLyricsSettings.setVinylAlbumSizePercent(value));
        settingsRangeRow(group, ui("vinyl.settings.album_size"), ui("vinyl.settings.album_size_desc"), albumSize);
        SettingsKit.Range recordSize = settingsRange(70, 140, 1, "%", ui("vinyl.settings.record_size"), 100);
        vinylRecordSizeSeekBar = recordSize.seekBar;
        recordSize.listener = vinylRangeListener(value -> aiLyricsSettings.setVinylRecordSizePercent(value));
        settingsRangeRow(group, ui("vinyl.settings.record_size"), ui("vinyl.settings.record_size_desc"), recordSize);
        vinylAnimationsSwitch = settingsToggle(group, ui("vinyl.settings.animations"), ui("vinyl.settings.animations_desc"));
        vinylAnimationsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) return;
            aiLyricsSettings.setVinylAnimationsEnabled(isChecked);
            applyVinylSettings(aiLyricsSettings.snapshot());
        });
        vinylTrackChangesSwitch = settingsToggle(group, ui("vinyl.track_changes"), ui("vinyl.track_changes_desc"));
        vinylTrackChangesSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) return;
            aiLyricsSettings.setVinylTrackChanges(checked);
            applyVinylSettings(aiLyricsSettings.snapshot());
        });
        SettingsKit.Range rotationSpeed = settingsRange(25, 200, 1, "%", ui("vinyl.rotation_speed"), 100);
        vinylRotationSpeedSeekBar = rotationSpeed.seekBar;
        rotationSpeed.listener = vinylRangeListener(value -> aiLyricsSettings.setVinylRotationSpeed(value));
        settingsRangeRow(group, ui("vinyl.rotation_speed"), ui("vinyl.rotation_speed_desc"), rotationSpeed);
        vinylCenterRotationSwitch = settingsToggle(group, ui("vinyl.settings.center_rotation"),
                ui("vinyl.settings.center_rotation_desc"), true);
        vinylCenterRotationSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) return;
            aiLyricsSettings.setVinylCenterRotationEnabled(isChecked);
            applyVinylSettings(aiLyricsSettings.snapshot());
        });
        vinylLyricsSwitch = settingsToggle(group, ui("vinyl.settings.lyrics"), ui("vinyl.settings.lyrics_desc"));
        vinylLyricsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) return;
            aiLyricsSettings.setVinylLyricsEnabled(isChecked);
            applyVinylSettings(aiLyricsSettings.snapshot());
            onSettingsControlChanged();
        });
        vinylSimplifiedTitleSwitch = settingsToggle(group, ui("vinyl.simple_title"), ui("vinyl.simple_title_desc"), true);
        vinylSimplifiedTitleSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (suppressSettingsEvents || aiLyricsSettings == null) return;
            aiLyricsSettings.setVinylSimplifiedTitle(checked);
            applyVinylSettings(aiLyricsSettings.snapshot());
        });

        section = settingsSection(page, ui("vinyl.settings.tonearm_title"), ui("vinyl.settings.tonearm_subtitle"),
                SettingsPreviewView.VINYL);
        group = settingsGroup(section);
        List<SettingsKit.Option> styles = new ArrayList<>();
        String[][] arms = {
                {AiLyricsSettings.VINYL_TONEARM_STYLE_S, "arm.s"},
                {AiLyricsSettings.VINYL_TONEARM_STYLE_STRAIGHT, "arm.straight"},
                {AiLyricsSettings.VINYL_TONEARM_STYLE_J, "arm.j"},
                {AiLyricsSettings.VINYL_TONEARM_STYLE_LINEAR, "arm.linear"}
        };
        for (String[] arm : arms) {
            styles.add(new SettingsKit.Option(arm[0], vinylTonearmStyleLabel(arm[0])).visual(settingsKit.armVisual(arm[1])));
        }
        vinylTonearmStyleChoice = settingsKit.tiles(styles, AiLyricsSettings.VINYL_TONEARM_STYLE_S, 4, style -> {
            if (aiLyricsSettings == null) return;
            aiLyricsSettings.setVinylTonearmStyle(style);
            AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
            rebuildVinylTonearmStyleButtons();
            applyVinylSettings(snapshot);
        });
        focusableItems(vinylTonearmStyleChoice);
        LinearLayout styleRow = settingsKit.vertical();
        styleRow.setPaddingRelative(dp(12), dp(12), dp(12), dp(8));
        styleRow.addView(vinylTonearmStyleChoice.view, matchWrap());
        group.addView(styleRow, matchWrap());
        registerSetting(styleRow, ui("vinyl.settings.tonearm_style"), ui("vinyl.settings.tonearm_style_desc"), null);
        List<SettingsKit.Option> finishes = new ArrayList<>();
        String[][] finishColors = {
                {AiLyricsSettings.VINYL_TONEARM_FINISH_WHITE, "#f2f2f2"},
                {AiLyricsSettings.VINYL_TONEARM_FINISH_SILVER, "#b9bec7"},
                {AiLyricsSettings.VINYL_TONEARM_FINISH_BLACK, "#1d1f24"}
        };
        for (String[] finish : finishColors) {
            finishes.add(new SettingsKit.Option(finish[0], vinylTonearmFinishLabel(finish[0]))
                    .icon(settingsKit.swatchMark(Color.parseColor(finish[1]), 14f)));
        }
        vinylTonearmFinishChoice = settingsKit.segmented(finishes, AiLyricsSettings.VINYL_TONEARM_FINISH_WHITE, finish -> {
            if (aiLyricsSettings == null) return;
            aiLyricsSettings.setVinylTonearmFinish(finish);
            AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
            rebuildVinylTonearmFinishButtons();
            applyVinylSettings(snapshot);
        });
        focusableItems(vinylTonearmFinishChoice);
        settingsStackRow(group, ui("vinyl.settings.tonearm_finish"), ui("vinyl.settings.tonearm_finish_desc"),
                vinylTonearmFinishChoice.view);
        SettingsKit.Range tonearmSize = settingsRange(80, 120, 1, "%", ui("vinyl.settings.tonearm_size"), 100);
        vinylTonearmSizeSeekBar = tonearmSize.seekBar;
        tonearmSize.listener = vinylRangeListener(value -> aiLyricsSettings.setVinylTonearmSizePercent(value));
        settingsRangeRow(group, ui("vinyl.settings.tonearm_size"), ui("vinyl.settings.tonearm_size_desc"), tonearmSize);

        section = settingsSection(page, ui("section.typography"), ui("vinyl.settings.typography_desc"), SettingsPreviewView.VINYL);
        section.addView(buildTypographySettingsList(AiLyricsSettings.VINYL_TYPOGRAPHY_SLOTS), matchWrap());
    }

    private interface IntSetting {
        void set(int value);
    }

    /** LP sizes and speed apply while the slider moves. */
    private SettingsKit.RangeListener vinylRangeListener(IntSetting setting) {
        return (value, commit) -> {
            if (commit || suppressSettingsEvents || aiLyricsSettings == null) return;
            setting.set(value);
            applyVinylSettings(aiLyricsSettings.snapshot());
        };
    }

    // ------------------------------------------------------------------ 고급 (advanced)

    private void buildSystemSettingsMenu() {
        LinearLayout page = settingsMenuPage(SETTINGS_TAB_SYSTEM);
        boolean embedded = IvLyricsBridge.isEmbedded(this);
        // The Google Play build has no Discord account (creator privacy, cloud settings), no GitHub
        // updater and no Spotify shortcut; see DistributionChannel.
        boolean googlePlay = DistributionChannel.isGooglePlay(this);
        LinearLayout section;
        if (!googlePlay) {
            section = settingsSection(page, ui("creator_privacy.section"), ui("creator_privacy.section_desc"), -1);
            buildCreatorPrivacyControl(section);

            section = settingsSection(page, ui("cloud_sync.section"), ui("cloud_sync.section_desc"), -1, true);
            buildCloudSettingsControl(section);
        }

        if (!embedded) {
            LinearLayout group;
            if (!googlePlay) {
                section = settingsSection(page, ui("section.app_update"), ui("section.app_update_desc"), -1);
                group = settingsGroup(section);
                updateStatusView = settingsKit.text(ui("update.status_idle"), 14f, settingsKit.p.text2, settingsKit.regular);
                updateStatusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                group.addView(settingsKit.statusLine(updateStatusView), matchWrap());
                settingsAction(group, ui("button.check_updates"), null, SettingsKit.ACTION_NORMAL, view -> checkForUpdates(true));
                settingsAction(group, ui("button.open_release_page"), null, SettingsKit.ACTION_LINK,
                        view -> openExternalUrl("https://github.com/ivLis-Studio/ivLyrics-Android/releases"));

                section = settingsSection(page, ui("section.spotify_shortcut"), ui("section.spotify_shortcut_desc"), -1, true);
                group = settingsGroup(section);
                spotifyDetectionPermissionButton = settingsAction(group, ui("button.open_accessibility_permission"), null,
                        SettingsKit.ACTION_NORMAL, view -> openSpotifyDetectionPermissionSettings());
                overlayPermissionButton = settingsAction(group, ui("button.open_overlay_permission"), null,
                        SettingsKit.ACTION_NORMAL, view -> openOverlayPermissionSettings());
                updateOverlayPermissionButton();
            }

            section = settingsSection(page, ui("section.spotify_api"), ui("section.spotify_api_desc"), -1, true);
            group = settingsGroup(section);
            settingsAction(group, ui("onboarding.spotify_help"), null, SettingsKit.ACTION_NORMAL,
                    view -> showSpotifyGuide(settingsKit));
            spotifyClientIdInput = settingsKit.field("", false, false);
            settingsStackRow(group, "Client ID", null, spotifyClientIdInput);
            spotifyClientSecretInput = settingsKit.field("", false, true);
            settingsStackRow(group, "Client Secret", null,
                    settingsKit.secretField(spotifyClientSecretInput, ui("settings.show_secret"), ui("settings.hide_secret")));
            settingsAction(group, ui("button.spotify_save"), null, SettingsKit.ACTION_NORMAL, view -> applySpotifySettingsFromUi());
        }

        section = settingsSection(page, ui("section.lyrics_cache"), ui("section.lyrics_cache_desc"), -1, true);
        LinearLayout group = settingsGroup(section);
        settingsAction(group, ui("button.ai_cache_clear"), null, SettingsKit.ACTION_NORMAL,
                view -> confirmSettingsAction(ui("button.ai_cache_clear"), ui("settings.confirm_irreversible"),
                        this::clearAiCacheFromSettings));
        settingsAction(group, ui("button.debug_log"), null, SettingsKit.ACTION_NORMAL, view -> {
            showSettingsPanel(false);
            toggleDebugPanel();
        });
        // Destructive actions sit in their own block, apart from everyday actions.
        LinearLayout danger = settingsGroup(section);
        settingsAction(danger, ui("button.clear_current"), null, SettingsKit.ACTION_DANGER,
                view -> clearCurrentLyricsCacheFromSettings());
        settingsAction(danger, ui("button.clear_all"), null, SettingsKit.ACTION_DANGER,
                view -> confirmSettingsAction(ui("button.clear_all"), ui("settings.confirm_irreversible"),
                        this::clearAllLyricsCacheFromSettings));

        // Google Play requires the privacy policy inside the app as well as on the store listing.
        section = settingsSection(page, ui("section.privacy"), ui("section.privacy_desc"), -1);
        settingsAction(settingsGroup(section), ui("button.privacy_policy"), null, SettingsKit.ACTION_LINK,
                view -> openExternalUrl(PRIVACY_POLICY_URL));
    }

    private void clearAiCacheFromSettings() {
        if (aiLyricsRepository != null) {
            aiLyricsRepository.clearCache();
        }
        if (furiganaRepository != null) {
            furiganaRepository.clearCache();
        }
        currentCulturalAnnotations = Collections.emptyList();
        currentCulturalAnnotationRequestKey = "";
        setCulturalAnnotationsLoading(false);
        applyCulturalAnnotationsToViews();
        if (aiSettingsStatusView != null) aiSettingsStatusView.setText(ui("status.ai_cache_cleared"));
        showSavedToast(ui("toast.ai_cache_cleared"));
    }

    private static final class SettingsSearchEntry {
        final String menuId;
        final String section;
        final String label;
        final String description;
        final View target;
        final Runnable reveal;

        SettingsSearchEntry(String menuId, String section, String label, String description, View target, Runnable reveal) {
            this.menuId = menuId;
            this.section = section == null ? "" : section;
            this.label = label;
            this.description = description;
            this.target = target;
            this.reveal = reveal;
        }
    }

    private static final class SettingsSection {
        final String menuId;
        final View view;
        final int previewKind;

        SettingsSection(String menuId, View view, int previewKind) {
            this.menuId = menuId;
            this.view = view;
            this.previewKind = previewKind;
        }
    }

    private static final class SettingsConditionalRow {
        final View view;
        final java.util.function.BooleanSupplier visible;
        final TextView note;
        boolean revealed;

        SettingsConditionalRow(View view, java.util.function.BooleanSupplier visible, TextView note) {
            this.view = view;
            this.visible = visible;
            this.note = note;
        }
    }

    private FrameLayout buildSpotifySetupPanel() {
        rememberSpotifySetupDraft();
        onboardingKit = newSettingsKit(settingsPalette());
        SettingsKit kit = onboardingKit;
        FrameLayout panel = new FrameLayout(this);
        SettingsKit.noAutofill(panel);
        panel.setBackgroundColor(kit.p.bg);
        panel.setVisibility(isInitialSetupComplete() ? View.GONE : View.VISIBLE);
        panel.setOnTouchListener((view, event) -> true);

        ScrollView scrollView = new ScrollView(this);
        spotifySetupScrollView = scrollView;
        scrollView.setFillViewport(true);
        // Scrolled form controls must stay out of the system bars, cutout and keyboard insets.
        scrollView.setClipToPadding(true);
        scrollView.setPadding(dp(8), dp(8), dp(8), dp(16));
        scrollView.setOnApplyWindowInsetsListener((view, insets) -> {
            int left = insets.getSystemWindowInsetLeft();
            int right = insets.getSystemWindowInsetRight();
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                left = safe.left;
                right = safe.right;
                top = safe.top;
                bottom = safe.bottom;
            }
            scrollView.setPadding(left + dp(8), top + dp(8), right + dp(8), bottom + dp(16));
            return insets;
        });
        panel.addView(scrollView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        FrameLayout columnHost = new FrameLayout(this);
        scrollView.addView(columnHost, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout outer = new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = Math.min(View.MeasureSpec.getSize(widthSpec), dp(520) + getPaddingLeft() + getPaddingRight());
                super.onMeasure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), heightSpec);
            }
        };
        outer.setOrientation(LinearLayout.VERTICAL);
        // Together with the scroll view's own padding this keeps the form 20dp from the edges.
        outer.setPadding(dp(12), 0, dp(12), 0);
        outer.setClipToPadding(false);
        columnHost.addView(outer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        LinearLayout bar = kit.horizontal();
        bar.setMinimumHeight(dp(56));
        onboardingBackButton = kit.iconButton("arrowLeft", ui("button.previous"), 24f);
        makeRemoteFocusable(onboardingBackButton);
        onboardingBackButton.setOnClickListener(view -> showOnboardingStep(onboardingStep - 1));
        bar.addView(onboardingBackButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        onboardingBrand = kit.brandTitle();
        onboardingBrand.setTextSize(20f);
        onboardingBrand.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams brandParams = SettingsKit.wrap();
        brandParams.setMarginStart(dp(12));
        bar.addView(onboardingBrand, brandParams);
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        onboardingStepLabel = kit.text("", 14f, kit.p.text3, kit.regular);
        onboardingStepLabel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        bar.addView(onboardingStepLabel, SettingsKit.wrap());
        // The arrow, not its touch target, stands in line with the text below. The bar reaches into the
        // padding for that, because a button that sticks out of its parent is not touchable there.
        LinearLayout.LayoutParams barParams = matchWrap();
        barParams.setMarginStart(dp(-12));
        outer.addView(bar, barParams);
        LinearLayout progress = kit.horizontal();
        onboardingProgress = new View[ONBOARDING_STEP_COUNT];
        for (int index = 0; index < ONBOARDING_STEP_COUNT; index++) {
            View segment = new View(this);
            onboardingProgress[index] = segment;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(4), 1f);
            if (index > 0) params.setMarginStart(dp(6));
            progress.addView(segment, params);
        }
        progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        outer.addView(progress, topMargin(matchWrap(), dp(6)));

        onboardingBody = kit.vertical();
        outer.addView(onboardingBody, topMargin(matchWrap(), dp(32)));

        // The actions stand at the bottom while there is room and scroll with a form that is taller than the window.
        outer.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        LinearLayout actionRow = kit.vertical();
        outer.addView(actionRow, topMargin(matchWrap(), dp(28)));
        onboardingNextButton = kit.button(ui("button.next"), SettingsKit.BUTTON_PRIMARY, null);
        onboardingNextButton.setTextSize(16f);
        onboardingNextButton.setMinHeight(dp(54));
        onboardingNextButton.setMinimumHeight(dp(54));
        makeRemoteFocusable(onboardingNextButton);
        onboardingNextButton.setOnClickListener(view -> handleOnboardingNextAction());
        actionRow.addView(onboardingNextButton, matchWrap());
        if (!IvLyricsBridge.isEmbedded(this)) {
            // Spotify is optional: every step can leave setup for lyrics search.
            Button withoutSpotify = kit.button(ui("onboarding.without_spotify"), SettingsKit.BUTTON_TEXT, null);
            makeRemoteFocusable(withoutSpotify);
            withoutSpotify.setTag("onboarding-without-spotify");
            withoutSpotify.setOnClickListener(view -> continueWithoutSpotify());
            actionRow.addView(withoutSpotify, topMargin(matchWrap(), dp(6)));
            TextView withoutSpotifyNote = kit.text(ui("onboarding.without_spotify_desc"), 13f, kit.p.text3, kit.regular);
            withoutSpotifyNote.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            withoutSpotifyNote.setLineSpacing(dp(2), 1f);
            actionRow.addView(withoutSpotifyNote, matchWrap());
        }

        showOnboardingStep(initialOnboardingStep());
        applyUiDirection(panel);
        return panel;
    }

    private int initialOnboardingStep() {
        if (onboardingStep >= 0) return onboardingStep;
        if (isSpotifyApiConfigured() && !NowPlayingService.isNotificationAccessEnabled(this)) {
            return 1;
        }
        return 0;
    }

    private void showOnboardingStep(int step) {
        rememberSpotifySetupDraft();
        int previousStep = onboardingBody == null || onboardingBody.getChildCount() == 0 ? -1 : onboardingStep;
        int nextStep = Math.max(0, Math.min(ONBOARDING_STEP_COUNT - 1, step));
        if (onboardingGreetingRotation != null) {
            // Leaving welcome settles in the selected UI language for the rest of this flow.
            // Background/focus pauses continue to use the resumable setActive(false) path.
            if (nextStep > 0) onboardingGreetingRotation.interactWithLanguage(aiLyricsSettings.snapshot().uiLang);
            onboardingGreetingRotation.setActive(false);
        }
        onboardingGreetingView = null;
        onboardingGreetingEnglish = null;
        onboardingGreetingKorean = null;
        onboardingStep = nextStep;
        if (onboardingBody == null) {
            return;
        }
        onboardingBody.removeAllViews();
        if (onboardingStepLabel != null) {
            onboardingStepLabel.setText(uiFormat("onboarding.step_format", onboardingStep + 1, ONBOARDING_STEP_COUNT));
        }
        if (onboardingProgress != null) {
            for (int index = 0; index < onboardingProgress.length; index++) {
                onboardingProgress[index].setBackground(onboardingKit.rect(
                        index <= onboardingStep ? onboardingKit.p.ink : onboardingKit.p.surface4, 2f));
            }
        }
        if (onboardingBackButton != null) {
            onboardingBackButton.setVisibility(onboardingStep > 0 ? View.VISIBLE : View.GONE);
            onboardingBrand.setVisibility(onboardingStep > 0 ? View.GONE : View.VISIBLE);
        }

        onboardingUiLanguageSelectButton = null;
        onboardingPermissionStatusView = null;
        onboardingPermissionHint = null;
        spotifySetupClientIdInput = null;
        spotifySetupClientSecretInput = null;
        spotifySetupStatusView = null;
        if (onboardingStep == 0) {
            buildOnboardingWelcomeStep(onboardingBody);
        } else if (onboardingStep == 1) {
            buildOnboardingPermissionStep(onboardingBody);
        } else {
            buildOnboardingSpotifyStep(onboardingBody);
        }
        applyUiDirection(onboardingBody);
        if (previousStep >= 0 && previousStep != onboardingStep) {
            SettingsMotion.enterPage(onboardingBody, onboardingStep > previousStep);
        }
        updateOnboardingActionState();
        if (spotifySetupScrollView != null) spotifySetupScrollView.post(() -> spotifySetupScrollView.scrollTo(0, 0));
        requestDefaultRemoteFocus(true);
    }

    private void handleOnboardingNextAction() {
        if (onboardingStep == ONBOARDING_STEP_COUNT - 1) {
            applySpotifySetupFromRequiredPanel();
            return;
        }
        if (onboardingStep == 1 && !NowPlayingService.isNotificationAccessEnabled(this)) {
            openMediaPermissionSettings();
            return;
        }
        showOnboardingStep(onboardingStep + 1);
    }

    private String onboardingNextButtonText() {
        if (onboardingStep == 1) {
            return NowPlayingService.isNotificationAccessEnabled(this)
                    ? ui("button.next")
                    : ui("button.open_permission");
        }
        if (onboardingStep >= ONBOARDING_STEP_COUNT - 1) {
            return ui(spotifyCredentialsValidationInFlight ? "toast.spotify_checking" : "button.save_start");
        }
        return ui("button.next");
    }

    private void buildOnboardingWelcomeStep(LinearLayout body) {
        SettingsKit kit = onboardingKit;
        onboardingGreetingView = new FrameLayout(this) {
            private final android.view.ViewTreeObserver.OnScrollChangedListener scrollListener =
                    BaseLyricsActivity.this::updateOnboardingGreetingActivity;

            @Override protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                getViewTreeObserver().addOnScrollChangedListener(scrollListener);
                updateOnboardingGreetingActivity();
            }
            @Override protected void onDetachedFromWindow() {
                getViewTreeObserver().removeOnScrollChangedListener(scrollListener);
                onboardingGreetingRotation.setActive(false);
                super.onDetachedFromWindow();
            }
            @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                updateOnboardingGreetingActivity();
            }
            @Override protected void onVisibilityChanged(View changedView, int visibility) {
                super.onVisibilityChanged(changedView, visibility);
                updateOnboardingGreetingActivity();
            }
            @Override protected void onWindowVisibilityChanged(int visibility) {
                super.onWindowVisibilityChanged(visibility);
                updateOnboardingGreetingActivity();
            }
        };
        // Both labels participate in measurement, so a crossfade never moves the form.
        onboardingGreetingEnglish = onboardingTitle("Hello");
        onboardingGreetingKorean = onboardingTitle("안녕하세요");
        onboardingGreetingEnglish.setTextLocale(Locale.ENGLISH);
        onboardingGreetingKorean.setTextLocale(Locale.KOREAN);
        onboardingGreetingEnglish.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        onboardingGreetingKorean.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        onboardingGreetingView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        if (Build.VERSION.SDK_INT >= 28) onboardingGreetingView.setAccessibilityHeading(true);
        onboardingGreetingView.addView(onboardingGreetingEnglish, new FrameLayout.LayoutParams(-1, -2));
        onboardingGreetingView.addView(onboardingGreetingKorean, new FrameLayout.LayoutParams(-1, -2));
        renderOnboardingGreeting(onboardingGreetingRotation.isKorean(), false);
        body.addView(onboardingGreetingView, matchWrap());
        TextView description = kit.text(ui("onboarding.welcome_desc"), 15f, kit.p.text2, kit.regular);
        description.setLineSpacing(dp(4), 1f);
        body.addView(description, matchWrap());
        LinearLayout display = kit.group();
        display.addView(buildOnboardingUiLanguageSelect(), matchWrap());
        Switch darkMode = kit.toggle(ui("onboarding.dark_mode"), null);
        darkMode.setChecked(kit.p.dark);
        darkMode.setOnCheckedChangeListener((button, checked) -> {
            getSharedPreferences(SETTINGS_UI_PREFS, MODE_PRIVATE).edit()
                    .putString(KEY_SETTINGS_THEME, checked ? SettingsPalette.THEME_DARK : SettingsPalette.THEME_LIGHT).apply();
            rebuildSettingsPanelInPlace();
            rebuildSpotifySetupPanel();
        });
        makeRemoteFocusable(darkMode);
        display.addView(darkMode, matchWrap());
        body.addView(display, topMargin(matchWrap(), dp(28)));
    }

    private void renderOnboardingGreeting(boolean korean, boolean animate) {
        if (onboardingGreetingView == null) return;
        onboardingGreetingView.setContentDescription(korean ? "안녕하세요" : "Hello");
        onboardingGreetingEnglish.animate().cancel();
        onboardingGreetingKorean.animate().cancel();
        if (animate) {
            onboardingGreetingEnglish.animate().alpha(korean ? 0f : 1f).setDuration(300L).start();
            onboardingGreetingKorean.animate().alpha(korean ? 1f : 0f).setDuration(300L).start();
        } else {
            onboardingGreetingEnglish.setAlpha(korean ? 0f : 1f);
            onboardingGreetingKorean.setAlpha(korean ? 1f : 0f);
        }
    }

    private void updateOnboardingGreetingActivity() {
        if (onboardingGreetingRotation == null) return;
        boolean screenReader = onboardingAccessibilityManager != null
                && (onboardingAccessibilityManager.isTouchExplorationEnabled()
                || !onboardingAccessibilityManager.getEnabledAccessibilityServiceList(
                        AccessibilityServiceInfo.FEEDBACK_SPOKEN).isEmpty());
        boolean visible = onboardingResumed && onboardingStep == 0 && !isInitialSetupComplete() && hasWindowFocus()
                && onboardingGreetingView != null && onboardingGreetingView.isShown()
                && onboardingGreetingView.getWindowVisibility() == View.VISIBLE
                && onboardingGreetingView.getGlobalVisibleRect(new Rect());
        onboardingGreetingRotation.setActive(visible && !screenReader && ValueAnimator.areAnimatorsEnabled()
                && Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
                && !aiLyricsSettings.snapshot().background.reduceMotion);
    }

    private View buildOnboardingUiLanguageSelect() {
        onboardingUiLanguageSelectButton = onboardingKit.valueRow(ui("onboarding.app_language_native"));
        makeRemoteFocusable(onboardingUiLanguageSelectButton);
        onboardingUiLanguageSelectButton.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                onboardingGreetingRotation.interactWithLanguage(aiLyricsSettings.snapshot().uiLang);
            }
            return false;
        });
        onboardingUiLanguageSelectButton.setOnClickListener(view -> showOnboardingUiLanguagePopup(onboardingUiLanguageSelectButton));
        updateOnboardingUiLanguageSelect();
        return onboardingUiLanguageSelectButton;
    }

    private void buildOnboardingPermissionStep(LinearLayout body) {
        SettingsKit kit = onboardingKit;
        addOnboardingHeading(body, "onboarding.permission_title", "onboarding.permission_desc");
        LinearLayout group = kit.group();
        onboardingPermissionStatusView = kit.text("", 16f, kit.p.text, kit.semi);
        onboardingPermissionStatusView.setGravity(Gravity.CENTER_VERTICAL);
        onboardingPermissionStatusView.setLineSpacing(dp(4), 1f);
        onboardingPermissionStatusView.setCompoundDrawablePadding(dp(12));
        onboardingPermissionStatusView.setMinHeight(dp(64));
        onboardingPermissionStatusView.setPaddingRelative(dp(20), dp(14), dp(20), dp(14));
        onboardingPermissionStatusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        group.addView(onboardingPermissionStatusView, matchWrap());
        body.addView(group, topMargin(matchWrap(), dp(28)));
        onboardingPermissionHint = kit.text(ui("onboarding.permission_hint"), 14f, kit.p.text2, kit.regular);
        onboardingPermissionHint.setLineSpacing(dp(4), 1f);
        body.addView(onboardingPermissionHint, topMargin(matchWrap(), dp(16)));
        updateOnboardingPermissionState();
    }

    private void buildOnboardingSpotifyStep(LinearLayout body) {
        SettingsKit kit = onboardingKit;
        addOnboardingHeading(body, "onboarding.spotify_title", "onboarding.spotify_desc");
        LinearLayout fields = kit.group();
        body.addView(fields, topMargin(matchWrap(), dp(28)));
        Button help = kit.actionRow(ui("onboarding.spotify_help"), null, SettingsKit.ACTION_NORMAL);
        help.setTag("onboarding-spotify-help");
        makeRemoteFocusable(help);
        help.setOnClickListener(view -> showSpotifyGuide(kit));
        fields.addView(help, matchWrap());
        spotifySetupClientIdInput = kit.field("", false, false);
        spotifySetupClientIdInput.setSaveEnabled(false);
        attachSpotifySetupKeyboardScroll(spotifySetupClientIdInput);
        fields.addView(kit.stackRow("Client ID", null, spotifySetupClientIdInput), matchWrap());
        spotifySetupClientSecretInput = kit.field("", false, true);
        spotifySetupClientSecretInput.setSaveEnabled(false);
        attachSpotifySetupKeyboardScroll(spotifySetupClientSecretInput);
        fields.addView(kit.stackRow("Client Secret", null,
                kit.secretField(spotifySetupClientSecretInput, ui("settings.show_secret"), ui("settings.hide_secret"))), matchWrap());

        spotifySetupStatusView = kit.text("", 14f, kit.p.text2, kit.regular);
        spotifySetupStatusView.setLineSpacing(dp(3), 1f);
        spotifySetupStatusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(spotifySetupStatusView, topMargin(matchWrap(), dp(12)));

        populateSpotifyCredentialInputs(aiLyricsSettings == null ? null : aiLyricsSettings.snapshot());
    }

    private void addOnboardingHeading(LinearLayout body, String titleKey, String descriptionKey) {
        SettingsKit kit = onboardingKit;
        body.addView(onboardingTitle(ui(titleKey)), matchWrap());
        TextView description = kit.text(ui(descriptionKey), 15f, kit.p.text2, kit.regular);
        description.setLineSpacing(dp(4), 1f);
        body.addView(description, matchWrap());
    }

    /** A title in line with the edge of the form. */
    private TextView onboardingTitle(String value) {
        TextView title = onboardingKit.largeTitle(value);
        title.setPaddingRelative(0, 0, 0, dp(12));
        return title;
    }

    private void rememberSpotifySetupDraft() {
        if (spotifySetupClientIdInput != null) onboardingClientIdDraft = spotifySetupClientIdInput.getText().toString();
        if (spotifySetupClientSecretInput != null) onboardingClientSecretDraft = spotifySetupClientSecretInput.getText().toString();
    }

    private void updateOnboardingActionState() {
        boolean checking = onboardingStep == ONBOARDING_STEP_COUNT - 1 && spotifyCredentialsValidationInFlight;
        if (onboardingNextButton != null) {
            onboardingNextButton.setText(onboardingNextButtonText());
            onboardingNextButton.setEnabled(!checking);
            onboardingNextButton.setAlpha(checking ? 0.5f : 1f);
        }
        if (spotifySetupClientIdInput != null) spotifySetupClientIdInput.setEnabled(!checking);
        if (spotifySetupClientSecretInput != null) spotifySetupClientSecretInput.setEnabled(!checking);
    }

    private void rebuildSpotifySetupPanel() {
        if (spotifySetupPanel == null || !(spotifySetupPanel.getParent() instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) spotifySetupPanel.getParent();
        int index = parent.indexOfChild(spotifySetupPanel);
        parent.removeView(spotifySetupPanel);
        spotifySetupPanel = buildSpotifySetupPanel();
        parent.addView(spotifySetupPanel, index, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        spotifySetupPanel.requestApplyInsets();
        applySystemBarsForOrientation();
    }

    private void attachSpotifySetupKeyboardScroll(EditText input) {
        if (input == null) {
            return;
        }
        input.setOnFocusChangeListener((view, hasFocus) -> {
            if (hasFocus) {
                scrollSpotifySetupInputIntoView(view);
            }
        });
        input.setOnClickListener(this::scrollSpotifySetupInputIntoView);
    }

    private void scrollSpotifySetupInputIntoView(View target) {
        if (spotifySetupScrollView == null || target == null) {
            return;
        }
        target.postDelayed(() -> scrollSpotifySetupInputIntoViewNow(target), 180L);
        target.postDelayed(() -> scrollSpotifySetupInputIntoViewNow(target), 420L);
    }

    private void scrollSpotifySetupInputIntoViewNow(View target) {
        if (spotifySetupScrollView == null || target == null || target.getWindowToken() == null) {
            return;
        }

        int scrollY = spotifySetupScrollView.getScrollY();
        int targetTop = verticalOffsetInSpotifySetupScroll(target);
        int targetBottom = targetTop + target.getHeight();
        int visibleBottom = scrollY + spotifySetupScrollView.getHeight() - spotifySetupScrollView.getPaddingBottom();
        int topTarget = Math.max(0, targetTop - dp(28));
        int bottomTarget = targetBottom + dp(110);

        if (bottomTarget > visibleBottom) {
            spotifySetupScrollView.smoothScrollTo(0, Math.max(0, bottomTarget - spotifySetupScrollView.getHeight()));
        } else if (topTarget < scrollY) {
            spotifySetupScrollView.smoothScrollTo(0, topTarget);
        }
    }

    private int verticalOffsetInSpotifySetupScroll(View target) {
        int top = 0;
        View current = target;
        while (current != null && current != spotifySetupScrollView) {
            top += current.getTop();
            Object parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        return top;
    }

    private void updateOnboardingUiLanguageSelect() {
        if (onboardingUiLanguageSelectButton == null || aiLyricsSettings == null) {
            return;
        }
        String lang = aiLyricsSettings.snapshot().uiLang;
        onboardingUiLanguageSelectButton.setValue(nativeLanguageName(AppI18n.label(lang)));
    }

    private void showOnboardingUiLanguagePopup(View anchor) {
        if (anchor == null || aiLyricsSettings == null) {
            return;
        }
        String selected = aiLyricsSettings.snapshot().uiLang;
        onboardingGreetingRotation.interactWithLanguage(selected);
        SettingsSheet sheet = new SettingsSheet(this, onboardingKit, ui("setting.ui_language"), null);
        sheet.setChoices(sheetOptions(uiLanguageChoices()), selected, code -> {
            onboardingGreetingRotation.interactWithLanguage(code);
            aiLyricsSettings.setUiLang(code);
            applyUiLanguageChange();
        });
        sheet.show();
    }

    private void applyUiLanguageChange() {
        boolean wasSettingsVisible = isSettingsPanelVisible();
        boolean wasDebugVisible = isDebugPanelVisible();
        boolean wasLyricsVisible = lyricsPageVisible;
        // The language is changed from a settings menu: come back to it at the same scroll position.
        String previousSettingsRoute = settingsRoute;
        rememberSettingsScroll();
        Map<String, Integer> previousSettingsScroll = new HashMap<>(settingsScrollMemory);
        int previousOnboardingStep = onboardingStep;
        TrackSnapshot snapshot = currentTrack;
        LyricsResult lyricsResult = currentLyricsResult;
        Bitmap artwork = currentArtworkBitmap;
        String artworkKey = currentArtworkKey;
        boolean artworkFromSpotify = currentArtworkFromSpotify;

        destroyInAppBrowserWebView();
        inAppBrowserVisible = false;
        inAppBrowserInitialUrl = "";
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.release();
        }
        // The new lyrics page is closed until it is shown again below.
        lyricsPageVisible = false;
        setContentView(buildContentView());
        settingsScrollMemory.putAll(previousSettingsScroll);
        settingsRoute = previousSettingsRoute;
        showSettingsRoute(settingsRoute, true);
        applySystemBarsForOrientation();
        AiLyricsSettings.Snapshot settingsSnapshot = aiLyricsSettings.snapshot();
        applyKeepScreenOnSetting(settingsSnapshot);
        applyBackgroundSettings(settingsSnapshot);
        applyTypographySettings(settingsSnapshot);
        applySpeakerColorSettings(settingsSnapshot);
        updatePermissionState();

        currentTrack = snapshot;
        currentLyricsResult = lyricsResult == null ? LyricsResult.empty(ui("status.lyrics_waiting")) : lyricsResult;
        currentArtworkKey = artworkKey == null ? "" : artworkKey;
        currentArtworkFromSpotify = artworkFromSpotify;
        updateArtwork(artwork, currentArtworkKey);
        restoreNowPlayingViewsAfterUiLanguageChange();
        syncYouTubeBackgroundState();

        if (!isSetupFinished()) {
            onboardingStep = Math.max(0, Math.min(ONBOARDING_STEP_COUNT - 1, previousOnboardingStep));
            showOnboardingStep(onboardingStep);
            updateSpotifySetupGate(false);
        } else {
            updateSpotifySetupGate(false);
            if (wasSettingsVisible) {
                showSettingsPanel(true, false);
            }
            if (wasDebugVisible && debugPanel != null) {
                debugPanel.setVisibility(View.VISIBLE);
            }
            if (wasLyricsVisible) {
                showLyricsPage(true);
            }
        }
        applyLandscapeControlsAutoHideSetting();
        requestDefaultRemoteFocus(false);
    }

    private void rebuildContentViewAfterConfigurationChange() {
        // Opening motion lyrics from settings closes them and turns the window in the same moment.
        boolean wasSettingsVisible = isSettingsPanelVisible() && !settingsPanelClosing;
        boolean wasDebugVisible = isDebugPanelVisible();
        boolean wasLyricsVisible = lyricsPageVisible;
        int previousOnboardingStep = onboardingStep;
        dismissLyricsMetaTip();
        cancelLyricsMetaLongPress();

        rebuildOrientationSensitivePages();
        attachTrackPanelToSettings();
        applySystemBarsForOrientation();
        AiLyricsSettings.Snapshot settingsSnapshot = aiLyricsSettings.snapshot();
        applyKeepScreenOnSetting(settingsSnapshot);
        applyBackgroundSettings(settingsSnapshot);
        applyTypographySettings(settingsSnapshot);
        applySpeakerColorSettings(settingsSnapshot);
        updatePermissionState();
        updateArtwork(currentArtworkBitmap, currentArtworkKey);
        restoreNowPlayingViewsAfterUiLanguageChange();
        if (currentLyricsResult != null && currentTrack != null && currentTrack.hasUsableMetadata()) {
            sourceView.setText(currentLyricsResult.providerLabel);
            statusView.setText(currentLyricsResult.detail);
        }
        syncYouTubeBackgroundState();

        if (!isSetupFinished()) {
            onboardingStep = Math.max(0, Math.min(ONBOARDING_STEP_COUNT - 1, previousOnboardingStep));
            showOnboardingStep(onboardingStep);
            updateSpotifySetupGate(false);
        } else {
            updateSpotifySetupGate(false);
            if (wasSettingsVisible) {
                showSettingsPanel(true, false);
            }
            if (wasDebugVisible && debugPanel != null) {
                debugPanel.setVisibility(View.VISIBLE);
            }
            if (wasLyricsVisible && !isLandscapeLayout()) {
                showLyricsPage(true);
            } else if (isLandscapeLayout()) {
                lyricsPageVisible = false;
            }
            reopenLyricsPageAfterMotionMode();
        }
        applyLandscapeControlsAutoHideSetting();
        requestDefaultRemoteFocus(false);
    }

    private void rebuildOrientationSensitivePages() {
        if (rootView == null || mainPage == null || lyricsPage == null) {
            setContentView(buildContentView());
            return;
        }
        int mainIndex = rootView.indexOfChild(mainPage);
        if (mainIndex < 0) {
            mainIndex = Math.min(2, rootView.getChildCount());
        }
        rootView.removeView(mainPage);
        rootView.removeView(lyricsPage);

        coveredMainPage = null;
        mainPage = buildMainPage();
        rootView.addView(mainPage, Math.min(mainIndex, rootView.getChildCount()), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        lyricsPage = buildLyricsPage();
        lyricsPage.setVisibility(View.GONE);
        lyricsPageVisible = false;
        stopLyricsPageSlide();
        rootView.addView(lyricsPage, Math.min(mainIndex + 1, rootView.getChildCount()), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        if (vinylModeVisible) {
            mainPage.setVisibility(View.INVISIBLE);
            lyricsPage.setVisibility(View.INVISIBLE);
            if (vinylPlayerModeView != null) {
                vinylPlayerModeView.bringToFront();
            }
        }
        // Motion lyrics turns a phone to landscape as it opens, which rebuilds these pages under it.
        if (motionModeVisible) {
            mainPage.setVisibility(View.INVISIBLE);
            lyricsPage.setVisibility(View.INVISIBLE);
        }
    }

    private void restoreNowPlayingViewsAfterUiLanguageChange() {
        if (currentTrack == null || !currentTrack.hasUsableMetadata()) {
            if (titleView != null) titleView.setText("ivLyrics");
            if (artistView != null) artistView.setText(ui("status.waiting_spotify"));
            lyricsTitleView.setText("ivLyrics");
            lyricsArtistView.setText(ui("status.waiting_spotify"));
            updatePictureInPictureMetadataText("ivLyrics", ui("status.waiting_spotify"));
            sourceView.setText("");
            statusView.setText("");
            debugProgressView.setText("0:00 / 0:00");
            setLyricsTrackDurationOnViews(0L);
            setLyricsResultOnViews(currentLyricsResult);
            setLyricsSupplementLoading(false, false);
            updateLyricPreview(0L);
            return;
        }
        updateTrackMetadataTextViews(currentTrack);
        long playerPosition = currentPlaybackPosition(currentTrack);
        updateProgressViews(playerPosition, currentTrack.durationMs);
        long lyricsPosition = lyricsPlaybackPosition(playerPosition, currentTrack.durationMs);
        setLyricsTrackDurationOnViews(currentTrack.durationMs);
        setLyricsPlaybackPositionOnViews(lyricsPosition);
        setLyricsResultOnViews(currentLyricsResult);
        setLyricsSupplementLoading(lyricsSupplementPronunciationLoading, lyricsSupplementTranslationLoading, lyricsSupplementFuriganaLoading);
        updateLyricPreview(lyricsPosition);
        if (playPauseButton != null) playPauseButton.setPlaying(currentTrack.playing);
        updateLyricsLanguageSettingsUi();
        updateLyricsSyncSettingsUi();
        updateVideoSyncSettingsUi();
    }

    private List<LanguageChoice> uiLanguageChoices() {
        List<LanguageChoice> choices = new ArrayList<>();
        addLanguages(choices, AppI18n.UI_LANGUAGES);
        return choices;
    }

    /** Languages in their own words, then in those of the app. The English name finds them too. */
    private void addLanguages(List<LanguageChoice> choices, List<AiLyricsSettings.Language> languages) {
        ULocale app = ULocale.forLanguageTag(aiLyricsSettings.snapshot().uiLang);
        LocaleDisplayNames names = LocaleDisplayNames.getInstance(app,
                DisplayContext.CAPITALIZATION_FOR_UI_LIST_OR_MENU, DisplayContext.DIALECT_NAMES);
        for (AiLyricsSettings.Language language : languages) {
            // The two kinds of Chinese differ in their script. Their countries would not name it.
            String id = "zh-CN".equals(language.code) ? "zh_Hans" : "zh-TW".equals(language.code) ? "zh_Hant" : language.code;
            String name = "en".equals(app.getLanguage()) ? language.name : names.localeDisplayName(id);
            choices.add(new LanguageChoice(language.code, language.nativeName + " · " + name, language.name));
        }
    }

    private SettingsProviderList settingsProviderList(boolean separate, SettingsProviderList.Listener listener) {
        return new SettingsProviderList(this, settingsKit, separate, ui("label.off"),
                ui("accessibility.move_up"), ui("accessibility.move_down"), listener);
    }

    private void rebuildLyricsProviderSettingsUi() {
        if (lyricsProviderList == null || lyricsProviderSettings == null) {
            return;
        }
        LyricsProviderSettings.Snapshot snapshot = lyricsProviderSettings.snapshot();
        List<SettingsProviderList.Item> items = new ArrayList<>();
        for (String providerId : snapshot.order) {
            LyricsProviderSettings.ProviderConfig config = snapshot.config(providerId);
            if (config == null) continue;
            items.add(new SettingsProviderList.Item(config.provider.id, config.provider.label, lyricsProviderTypes(config),
                    false, config.enabled, config.provider.label + ", " + ui("lyrics_provider.enabled")));
        }
        lyricsProviderList.show(items, settingsMenuPages.get(SETTINGS_TAB_PROVIDERS));
        updateLyricsLookupChain();
    }

    /** The kinds of lyrics a provider may return. */
    private String lyricsProviderTypes(LyricsProviderSettings.ProviderConfig config) {
        List<String> types = new ArrayList<>();
        for (String[] type : lyricsProviderTypeLabels()) if (config.allows(type[0])) types.add(type[1]);
        return types.isEmpty() ? ui("settings.owner_none") : TextUtils.join(" · ", types);
    }

    private String[][] lyricsProviderTypeLabels() {
        String[][] types = {
                {LyricsProviderSettings.TYPE_KARAOKE, ui("lyrics_provider.karaoke")},
                {LyricsProviderSettings.TYPE_SYNCED, ui("lyrics_provider.synced")},
                {LyricsProviderSettings.TYPE_PLAIN, ui("lyrics_provider.plain")}
        };
        // The names carry their English term in brackets, which a list row has no room for.
        for (String[] type : types) type[1] = type[1].replaceAll("\\s*\\([^)]*\\)", "");
        return types;
    }

    private void setLyricsProviderEnabledFromSettings(String providerId, boolean enabled) {
        if (suppressSettingsEvents || lyricsProviderSettings == null) return;
        lyricsProviderSettings.setProviderEnabled(providerId, enabled);
        onLyricsProviderSettingsChanged(true);
    }

    private List<String> enabledLyricsProviders() {
        List<String> enabled = new ArrayList<>();
        if (lyricsProviderSettings == null) return enabled;
        LyricsProviderSettings.Snapshot snapshot = lyricsProviderSettings.snapshot();
        for (String providerId : snapshot.order) {
            LyricsProviderSettings.ProviderConfig config = snapshot.config(providerId);
            if (config != null && config.enabled) enabled.add(providerId);
        }
        return enabled;
    }

    /** Places are counted among the providers in use; the ones that are off keep their stored order. */
    private void moveLyricsProviderInSettings(int from, int to) {
        List<String> enabled = enabledLyricsProviders();
        if (from == to || from < 0 || to < 0 || from >= enabled.size() || to >= enabled.size()) return;
        lyricsProviderSettings.moveProvider(enabled.get(from), enabled.get(to), to > from);
        onLyricsProviderSettingsChanged(true);
    }

    private void openLyricsProviderPage(String providerId) {
        settingsLyricsProviderId = providerId;
        settingsPage(SETTINGS_ROUTE_LYRICS_PROVIDER);
        renderLyricsProviderPage();
        showSettingsRoute(SETTINGS_ROUTE_LYRICS_PROVIDER, false);
    }

    private void buildLyricsProviderPage() {
        settingsLyricsProviderBody = settingsKit.vertical();
        settingsMenuPage(SETTINGS_ROUTE_LYRICS_PROVIDER).addView(settingsLyricsProviderBody, matchWrap());
    }

    private void renderLyricsProviderPage() {
        LinearLayout body = settingsLyricsProviderBody;
        LyricsProviderSettings.ProviderConfig config = lyricsProviderSettings == null ? null
                : lyricsProviderSettings.snapshot().config(settingsLyricsProviderId);
        if (body == null || config == null) return;
        SettingsKit kit = settingsKit;
        LyricsProviderSettings.Provider provider = config.provider;
        ((TextView) ((ViewGroup) body.getParent()).getChildAt(0)).setText(provider.label);
        SettingsMotion.layoutChange(settingsMenuPages.get(settingsRoute));
        body.removeAllViews();
        LinearLayout use = kit.group();
        Switch enabled = kit.toggle(ui("lyrics_provider.enabled"), null);
        enabled.setChecked(config.enabled);
        makeRemoteFocusable(enabled);
        enabled.setOnCheckedChangeListener((button, checked) -> {
            setLyricsProviderEnabledFromSettings(provider.id, checked);
            renderLyricsProviderPage();
        });
        use.addView(enabled, matchWrap());
        List<String> order = enabledLyricsProviders();
        int place = order.indexOf(provider.id);
        if (place >= 0 && order.size() > 1) {
            use.addView(kit.inlineRow(providerPlace(place, order.size()), null,
                    providerOrderControls(place, order.size(), provider.label,
                            () -> { moveLyricsProviderInSettings(place, place - 1); renderLyricsProviderPage(); },
                            () -> { moveLyricsProviderInSettings(place, place + 1); renderLyricsProviderPage(); })), matchWrap());
        }
        body.addView(use, matchWrap());
        LinearLayout types = kit.group();
        for (String[] type : lyricsProviderTypeLabels()) {
            Switch allowed = kit.toggle(type[1], null);
            allowed.setContentDescription(provider.label + ", " + type[1]);
            allowed.setChecked(config.allows(type[0]));
            allowed.setEnabled(config.enabled);
            makeRemoteFocusable(allowed);
            allowed.setOnCheckedChangeListener((button, checked) -> {
                if (suppressSettingsEvents || lyricsProviderSettings == null) return;
                lyricsProviderSettings.setTypeAllowed(provider.id, type[0], checked);
                onLyricsProviderSettingsChanged(true);
            });
            types.addView(allowed, matchWrap());
        }
        body.addView(kit.sectionHeader(ui("lyrics_provider.types"), null), topMargin(matchWrap(), dp(28)));
        body.addView(types, matchWrap());
        LinearLayout links = kit.group();
        Button project = kit.actionRow(ui("lyrics_provider.project"), null, SettingsKit.ACTION_LINK);
        makeRemoteFocusable(project);
        project.setOnClickListener(view -> openExternalUrl(provider.projectUrl));
        links.addView(project, matchWrap());
        body.addView(links, topMargin(matchWrap(), dp(10)));
    }

    private String providerPlace(int index, int total) {
        return ui("section.provider") + " " + (index + 1) + " / " + total;
    }

    private LinearLayout providerOrderControls(int index, int total, String providerName, Runnable moveUp, Runnable moveDown) {
        LinearLayout order = settingsKit.horizontal();
        ImageButton up = providerOrderButton("up", ui("lyrics_provider.move_up"), providerName, index > 0, moveUp);
        ImageButton down = providerOrderButton("down", ui("lyrics_provider.move_down"), providerName, index < total - 1, moveDown);
        order.addView(up, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams downParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        downParams.setMarginStart(dp(8));
        order.addView(down, downParams);
        return order;
    }

    private ImageButton providerOrderButton(String icon, String action, String providerName, boolean enabled, Runnable callback) {
        ImageButton button = settingsKit.iconButton(icon, providerName + ", " + action, 20f);
        button.setBackground(settingsKit.pressable(settingsKit.rect(settingsKit.p.surface2, 14f), 14f));
        makeRemoteFocusable(button);
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.3f);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) button.setTooltipText(action);
        button.setOnClickListener(view -> callback.run());
        return button;
    }

    /** The resulting lookup order in words: ivLyrics Sync first when preferred, then lyric types or providers. */
    private void updateLyricsLookupChain() {
        if (lyricsLookupChain == null || lyricsProviderSettings == null) return;
        LyricsProviderSettings.Snapshot snapshot = lyricsProviderSettings.snapshot();
        List<String> steps = new ArrayList<>();
        if (snapshot.preferSyncDataProvider) steps.add("ivLyrics Sync");
        if (snapshot.typeFirst) {
            for (String[] type : lyricsProviderTypeLabels()) steps.add(type[1]);
        } else {
            for (String providerId : enabledLyricsProviders()) steps.add(snapshot.config(providerId).provider.label);
        }
        lyricsLookupChain.setText(settingsKit.steps(steps));
        lyricsLookupChain.setContentDescription(TextUtils.join(", ", steps));
    }

    private void onLyricsProviderSettingsChanged(boolean rebuildProviderCards) {
        if (rebuildProviderCards) {
            rebuildLyricsProviderSettingsUi();
        } else {
            updateLyricsLookupChain();
        }
        if (lyricsRepository != null) {
            lyricsRepository.invalidateProviderSelection();
        }
        if (pendingLyricsProviderReload != null) {
            handler.removeCallbacks(pendingLyricsProviderReload);
        }
        pendingLyricsProviderReload = () -> {
            pendingLyricsProviderReload = null;
            TrackSnapshot snapshot = currentTrack;
            if (snapshot != null && snapshot.hasUsableMetadata() && lyricsRepository != null) {
                lyricsRepository.clearCacheForTrack(snapshot.stableKey());
            }
            reloadCurrentLyricsFromSettings();
        };
        handler.postDelayed(pendingLyricsProviderReload, 250L);
    }

    private void saveLrclibPlaybackEndpoint() {
        if (lrclibPlaybackEndpointInput == null || lyricsProviderSettings == null || suppressSettingsEvents) return;
        try {
            if (lyricsProviderSettings.setLrclibPlaybackEndpoint(textOf(lrclibPlaybackEndpointInput))) {
                if (lyricsRepository != null) lyricsRepository.onLrclibPlaybackEndpointChanged();
                onLyricsProviderSettingsChanged(false);
            }
        } catch (IllegalArgumentException error) {
            lrclibPlaybackEndpointInput.setError(ui("setting.lrclib_endpoint_error"));
        }
    }

    /** How to register an app on Spotify's dashboard: numbered steps with the values to copy. */
    private void showSpotifyGuide(SettingsKit kit) {
        if (spotifyGuideSheet != null) return;
        String[][] values = {{"Dashboard URL", SPOTIFY_DASHBOARD_URL}, {"App name", "trackinfo"},
                {"App description", "trackinfo"}, {"Redirect URIs", "https://localhost/"}, null, null};
        SettingsSheet sheet = new SettingsSheet(this, kit, ui("onboarding.spotify_help"), null);
        LinearLayout list = sheet.body();
        list.setPaddingRelative(dp(24), dp(4), dp(24), dp(8));
        for (int step = 0; step < values.length; step++) {
            LinearLayout row = kit.horizontal();
            row.setGravity(Gravity.TOP);
            row.addView(kit.text(String.valueOf(step + 1), 15.5f, kit.p.accentText, kit.semi),
                    new LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout texts = kit.vertical();
            TextView title = kit.text(ui("spotify.step" + step + ".title"), 15.5f, kit.p.text, kit.semi);
            title.setLineSpacing(dp(3), 1f);
            texts.addView(title, matchWrap());
            TextView description = kit.text(ui("spotify.step" + step + ".desc"), 14f, kit.p.text2, kit.regular);
            description.setLineSpacing(dp(4), 1f);
            texts.addView(description, topMargin(matchWrap(), dp(6)));
            if (values[step] != null) {
                texts.addView(copyRow(kit, values[step][0], values[step][1]), topMargin(matchWrap(), dp(10)));
            }
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            list.addView(row, topMargin(matchWrap(), dp(step == 0 ? 0 : 24)));
        }
        makeRemoteFocusable(sheet.addAction(ui("button.open_browser"), SettingsKit.BUTTON_PRIMARY,
                () -> openExternalUrl(SPOTIFY_DASHBOARD_URL)));
        spotifyGuideSheet = sheet;
        sheet.setOnDismissListener(ignored -> {
            if (spotifyGuideSheet == sheet) spotifyGuideSheet = null;
        });
        sheet.show();
    }

    /** A value to paste elsewhere; pressing anywhere on it copies it. */
    private View copyRow(SettingsKit kit, String title, String value) {
        Button row = kit.actionRow(value, null, SettingsKit.ACTION_NORMAL);
        row.setTextSize(14.5f);
        row.setTypeface(Typeface.MONOSPACE);
        row.setTextColor(kit.p.text);
        row.setPaddingRelative(dp(16), dp(10), dp(14), dp(10));
        row.setMinHeight(dp(48));
        row.setMinimumHeight(dp(48));
        row.setBackground(kit.pressable(kit.rect(kit.p.surface2, 14f), 14f));
        row.setCompoundDrawablePadding(dp(12));
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, kit.icon("copy", kit.p.text3, 20f), null);
        row.setContentDescription(ui("button.copy") + ", " + title + ", " + value);
        makeRemoteFocusable(row);
        row.setOnClickListener(view -> copyTextToClipboard(title, value));
        return row;
    }

    private void copyTextToClipboard(String label, String value) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, value));
            showSavedToast(uiFormat("toast.copied_format", value));
        }
    }

    private void buildCloudSettingsControl(LinearLayout section) {
        LinearLayout group = settingsGroup(section);
        cloudSettingsStatusView = settingsKit.text("", 14f, settingsKit.p.text2, settingsKit.regular);
        cloudSettingsStatusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        group.addView(settingsKit.statusLine(cloudSettingsStatusView), matchWrap());
        cloudSettingsRefreshButton = settingsAction(group, ui("cloud_sync.refresh"), null, SettingsKit.ACTION_NORMAL,
                view -> refreshCloudSettings());
        cloudSettingsUploadButton = settingsAction(group, ui("cloud_sync.upload"), null, SettingsKit.ACTION_NORMAL,
                view -> uploadCloudSettings());
        cloudSettingsApplyButton = settingsAction(group, ui("cloud_sync.apply"), null, SettingsKit.ACTION_NORMAL,
                view -> confirmApplyCloudSettings());
        // Deleting the cloud copy sits apart from the everyday actions.
        LinearLayout danger = settingsGroup(section);
        cloudSettingsDeleteButton = settingsAction(danger, ui("cloud_sync.delete"), null, SettingsKit.ACTION_DANGER,
                view -> confirmDeleteCloudSettings());
        updateCloudSettingsControls();
    }

    private void updateCloudSettingsControls() {
        if (cloudSettingsRepository == null || creatorPrivacyRepository == null) return;
        boolean authenticated = creatorPrivacyRepository.hasAuthenticatedSession();
        if (cloudSettingsStatusView != null) {
            String status;
            if (cloudSettingsRequestInFlight) {
                status = ui("cloud_sync.status_working");
            } else if (!authenticated) {
                status = ui("cloud_sync.login_required");
            } else if (!cloudSettingsStatusOverride.isEmpty()) {
                status = ui(cloudSettingsStatusOverride);
            } else if (!cloudSettingsLoaded) {
                status = ui("cloud_sync.status_not_loaded");
            } else if (!cloudSettingsRecord.exists) {
                status = ui("cloud_sync.status_empty");
            } else {
                Locale locale = Locale.forLanguageTag(currentUiLanguageTag());
                String updated = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
                        .format(new Date(cloudSettingsRecord.updatedAt * 1000L));
                status = uiFormat("cloud_sync.status_found_format", cloudSettingsRecord.revision, updated);
            }
            cloudSettingsStatusView.setText(status);
            SettingsKit.setBusy(cloudSettingsStatusView, cloudSettingsRequestInFlight);
        }
        boolean enabled = authenticated && !cloudSettingsRequestInFlight;
        boolean canApply = enabled && cloudSettingsLoaded && cloudSettingsRecord.exists;
        showSettingsAccountAction(cloudSettingsRefreshButton, authenticated, enabled);
        showSettingsAccountAction(cloudSettingsUploadButton, authenticated, enabled);
        showSettingsAccountAction(cloudSettingsApplyButton, authenticated, canApply);
        showSettingsAccountAction(cloudSettingsDeleteButton, authenticated, enabled);
        tidySettingsSections();
    }

    private void showSettingsAccountAction(View action, boolean shown, boolean enabled) {
        if (action == null) return;
        action.setVisibility(shown ? View.VISIBLE : View.GONE);
        action.setEnabled(enabled);
        action.setAlpha(enabled ? 1f : 0.45f);
    }

    private void refreshCloudSettings() {
        runCloudSettingsOperation("refresh", () -> cloudSettingsRepository.load(currentUiLanguageTag()));
    }

    private void uploadCloudSettings() {
        if (!prepareCloudSettingsOperation()) return;
        cloudSettingsStatusOverride = "";
        cloudSettingsRequestInFlight = true;
        updateCloudSettingsControls();
        String languageTag = currentUiLanguageTag();
        creatorPrivacyExecutor.execute(() -> {
            try {
                requireMonthlyCloudSupport();
                CloudSettingsRepository.CloudRecord current = cloudSettingsRepository.load(languageTag);
                CloudSettingsRepository.CloudRecord saved = cloudSettingsRepository.save(current.revision, languageTag);
                handler.post(() -> {
                    cloudSettingsRequestInFlight = false;
                    cloudSettingsLoaded = true;
                    cloudSettingsRecord = saved;
                    cloudSettingsStatusOverride = "";
                    updateCloudSettingsControls();
                    showSavedToast(ui("cloud_sync.uploaded"));
                });
            } catch (Exception error) {
                handler.post(() -> finishCloudSettingsFailure(error));
            }
        });
    }

    private void confirmApplyCloudSettings() {
        if (!cloudSettingsLoaded || !cloudSettingsRecord.exists) return;
        SettingsSheet.confirm(this, settingsKit, ui("cloud_sync.apply"), ui("cloud_sync.confirm_apply"),
                ui("button.cancel"), false, this::applyCloudSettings);
    }

    private void applyCloudSettings() {
        if (!prepareCloudSettingsOperation()) return;
        cloudSettingsStatusOverride = "";
        cloudSettingsRequestInFlight = true;
        updateCloudSettingsControls();
        String languageTag = currentUiLanguageTag();
        creatorPrivacyExecutor.execute(() -> {
            try {
                requireMonthlyCloudSupport();
                CloudSettingsRepository.CloudRecord record = cloudSettingsRepository.load(languageTag);
                cloudSettingsRepository.apply(record);
                handler.post(() -> {
                    cloudSettingsRequestInFlight = false;
                    cloudSettingsLoaded = true;
                    cloudSettingsRecord = record;
                    cloudSettingsStatusOverride = "";
                    showSavedToast(ui("cloud_sync.applied"));
                    recreate();
                });
            } catch (Exception error) {
                handler.post(() -> finishCloudSettingsFailure(error));
            }
        });
    }

    private void confirmDeleteCloudSettings() {
        if (!prepareCloudSettingsOperation()) return;
        SettingsSheet.confirm(this, settingsKit, ui("cloud_sync.delete"), ui("cloud_sync.confirm_delete"),
                ui("button.cancel"), true, this::deleteCloudSettings);
    }

    private void deleteCloudSettings() {
        if (!prepareCloudSettingsOperation()) return;
        cloudSettingsStatusOverride = "";
        cloudSettingsRequestInFlight = true;
        updateCloudSettingsControls();
        String languageTag = currentUiLanguageTag();
        creatorPrivacyExecutor.execute(() -> {
            try {
                cloudSettingsRepository.delete(languageTag);
                handler.post(() -> {
                    cloudSettingsRequestInFlight = false;
                    cloudSettingsLoaded = true;
                    cloudSettingsRecord = CloudSettingsRepository.CloudRecord.empty();
                    cloudSettingsStatusOverride = "";
                    updateCloudSettingsControls();
                    showSavedToast(ui("cloud_sync.deleted"));
                });
            } catch (Exception error) {
                handler.post(() -> finishCloudSettingsFailure(error));
            }
        });
    }

    private interface CloudRecordOperation {
        CloudSettingsRepository.CloudRecord run() throws Exception;
    }

    private void runCloudSettingsOperation(String label, CloudRecordOperation operation) {
        if (!prepareCloudSettingsOperation()) return;
        cloudSettingsStatusOverride = "";
        cloudSettingsRequestInFlight = true;
        updateCloudSettingsControls();
        creatorPrivacyExecutor.execute(() -> {
            try {
                requireMonthlyCloudSupport();
                CloudSettingsRepository.CloudRecord record = operation.run();
                handler.post(() -> {
                    cloudSettingsRequestInFlight = false;
                    cloudSettingsLoaded = true;
                    cloudSettingsRecord = record;
                    cloudSettingsStatusOverride = "";
                    updateCloudSettingsControls();
                });
            } catch (Exception error) {
                appendLog("cloud settings " + label + " failed: " + error.getMessage());
                handler.post(() -> finishCloudSettingsFailure(error));
            }
        });
    }

    private boolean prepareCloudSettingsOperation() {
        if (cloudSettingsRepository == null || creatorPrivacyRepository == null || cloudSettingsRequestInFlight) {
            return false;
        }
        if (!creatorPrivacyRepository.hasAuthenticatedSession()) {
            showSavedToast(ui("cloud_sync.login_required"));
            beginCreatorPrivacyLogin();
            return false;
        }
        return true;
    }

    private void requireMonthlyCloudSupport() throws Exception {
        if (creatorSupportRepository == null || creatorPrivacyRepository == null) {
            throw new IOException("Supporter role lookup is unavailable");
        }
        String userHash = creatorPrivacyRepository.authenticatedUserHash();
        String tier = creatorSupportRepository.refreshTierForUser(userHash);
        if (!"monthly".equals(tier)) {
            throw new CloudSettingsRepository.CloudSaveException(
                    "Cloud sync is available to Monthly Supporters only",
                    "monthly_supporter_required",
                    403
            );
        }
    }

    private void finishCloudSettingsFailure(Exception error) {
        cloudSettingsRequestInFlight = false;
        String key = "cloud_sync.failed";
        if (error instanceof CreatorPrivacyRepository.AuthenticationException) {
            key = "cloud_sync.login_required";
        } else if (error instanceof CloudSettingsRepository.CloudSaveException) {
            String code = ((CloudSettingsRepository.CloudSaveException) error).code;
            if ("monthly_supporter_required".equals(code)) {
                key = "cloud_sync.monthly_required";
            } else if ("revision_conflict".equals(code)) {
                key = "cloud_sync.conflict";
            } else if ("discord_login_required".equals(code)) {
                key = "cloud_sync.login_required";
            }
        }
        cloudSettingsStatusOverride = key;
        updateCloudSettingsControls();
        appendLog("cloud settings failed: " + error.getMessage());
        if ("cloud_sync.monthly_required".equals(key) && !isFinishing() && settingsKit != null) {
            SettingsSheet sheet = new SettingsSheet(this, settingsKit, ui("cloud_sync.section"), ui(key));
            sheet.addAction(ui("button.ok"), SettingsKit.BUTTON_PRIMARY, sheet::dismiss);
            sheet.show();
        } else {
            showSavedToast(ui(key));
        }
    }

    private void buildCreatorPrivacyControl(LinearLayout section) {
        LinearLayout group = settingsGroup(section);
        creatorPrivacyStatusView = settingsKit.text("", 14f, settingsKit.p.text2, settingsKit.regular);
        creatorPrivacyStatusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        group.addView(settingsKit.statusLine(creatorPrivacyStatusView), matchWrap());

        creatorPrivacyAccountButton = settingsAction(group, ui("creator_privacy.login"), null, SettingsKit.ACTION_NORMAL, view -> {
            if (creatorPrivacyRepository == null || creatorPrivacyRequestInFlight) {
                return;
            }
            if (creatorPrivacyRepository.hasAuthenticatedSession()) {
                disconnectCreatorPrivacyAccount();
                return;
            }
            beginCreatorPrivacyLogin();
        });
        registerSetting(creatorPrivacyAccountButton, ui("creator_privacy.disconnect"), null, null);
        creatorPrivacyRefreshButton = settingsAction(group, ui("creator_privacy.refresh"), null, SettingsKit.ACTION_NORMAL,
                view -> refreshCreatorPrivacy(true));

        creatorProfilePrivacySwitch = settingsToggle(group, ui("creator_privacy.private_title"), ui("creator_privacy.private_desc"), true);
        creatorProfilePrivacySwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSettingsEvents || creatorPrivacyRepository == null) {
                return;
            }
            if (!creatorPrivacyRepository.hasAuthenticatedSession()) {
                setCreatorPrivacySwitchChecked(false);
                showSavedToast(ui("creator_privacy.login_required"));
                beginCreatorPrivacyLogin();
                return;
            }
            updateCreatorPrivacy(isChecked);
        });
        updateCreatorPrivacyControls();
    }

    private void updateCreatorPrivacyControls() {
        if (creatorPrivacyRepository == null) {
            return;
        }
        boolean authenticated = creatorPrivacyRepository.hasAuthenticatedSession();
        boolean controlsEnabled = authenticated && creatorPrivacyLoaded && !creatorPrivacyRequestInFlight;
        if (creatorProfilePrivacySwitch != null) {
            setCreatorPrivacySwitchChecked(authenticated && creatorPrivacyLoaded && creatorProfilePrivate);
            creatorProfilePrivacySwitch.setEnabled(controlsEnabled);
            creatorProfilePrivacySwitch.setVisibility(authenticated ? View.VISIBLE : View.GONE);
        }
        if (creatorPrivacyStatusView != null) {
            String status;
            if (creatorPrivacyRequestInFlight) {
                status = ui("creator_privacy.status_loading");
            } else if (!authenticated) {
                status = ui("creator_privacy.status_signed_out");
            } else if (!creatorPrivacyLoaded) {
                status = ui("creator_privacy.status_not_loaded");
            } else {
                status = creatorProfilePrivate
                        ? ui("creator_privacy.status_private")
                        : ui("creator_privacy.status_public");
            }
            creatorPrivacyStatusView.setText(status);
            SettingsKit.setBusy(creatorPrivacyStatusView, creatorPrivacyRequestInFlight);
        }
        if (creatorPrivacyAccountButton != null) {
            creatorPrivacyAccountButton.setText(authenticated
                    ? ui("creator_privacy.disconnect")
                    : ui("creator_privacy.login"));
            creatorPrivacyAccountButton.setEnabled(!creatorPrivacyRequestInFlight);
            creatorPrivacyAccountButton.setAlpha(creatorPrivacyRequestInFlight ? 0.55f : 1f);
        }
        if (creatorPrivacyRefreshButton != null) {
            boolean enabled = authenticated && !creatorPrivacyRequestInFlight;
            creatorPrivacyRefreshButton.setVisibility(authenticated ? View.VISIBLE : View.GONE);
            creatorPrivacyRefreshButton.setEnabled(enabled);
            creatorPrivacyRefreshButton.setAlpha(enabled ? 1f : 0.45f);
        }
        updateCloudSettingsControls();
    }

    private void setCreatorPrivacySwitchChecked(boolean checked) {
        if (creatorProfilePrivacySwitch == null || creatorProfilePrivacySwitch.isChecked() == checked) {
            return;
        }
        boolean previousSuppression = suppressSettingsEvents;
        suppressSettingsEvents = true;
        creatorProfilePrivacySwitch.setChecked(checked);
        suppressSettingsEvents = previousSuppression;
    }

    private void refreshCreatorPrivacy(boolean announceFailure) {
        // The Google Play build has no Discord account, so it never refreshes a creator session.
        if (creatorPrivacyRepository == null || creatorPrivacyRequestInFlight || DistributionChannel.isGooglePlay(this)) {
            return;
        }
        if (!creatorPrivacyRepository.hasAuthenticatedSession()) {
            creatorPrivacyLoaded = false;
            creatorProfilePrivate = false;
            updateCreatorPrivacyControls();
            return;
        }
        creatorPrivacyRequestInFlight = true;
        updateCreatorPrivacyControls();
        String languageTag = currentUiLanguageTag();
        creatorPrivacyExecutor.execute(() -> {
            try {
                CreatorPrivacyRepository.Privacy privacy = creatorPrivacyRepository.getPrivacy(languageTag);
                handler.post(() -> {
                    boolean visibilityChanged = !creatorPrivacyLoaded
                            || creatorProfilePrivate != privacy.isPrivate;
                    creatorPrivacyRequestInFlight = false;
                    creatorPrivacyLoaded = true;
                    creatorProfilePrivate = privacy.isPrivate;
                    updateCreatorPrivacyControls();
                    if (visibilityChanged) {
                        clearCreatorIdentityCachesAndReload();
                    }
                });
            } catch (Exception error) {
                handler.post(() -> {
                    creatorPrivacyRequestInFlight = false;
                    creatorPrivacyLoaded = false;
                    updateCreatorPrivacyControls();
                    appendLog("creator privacy load failed: " + error.getMessage());
                    if (announceFailure) {
                        showSavedToast(error instanceof CreatorPrivacyRepository.AuthenticationException
                                ? ui("creator_privacy.login_required")
                                : ui("creator_privacy.load_failed"));
                    }
                });
            }
        });
    }

    private void updateCreatorPrivacy(boolean isPrivate) {
        if (creatorPrivacyRepository == null || creatorPrivacyRequestInFlight) {
            return;
        }
        boolean previousValue = creatorProfilePrivate;
        creatorPrivacyRequestInFlight = true;
        creatorProfilePrivate = isPrivate;
        updateCreatorPrivacyControls();
        String languageTag = currentUiLanguageTag();
        creatorPrivacyExecutor.execute(() -> {
            try {
                CreatorPrivacyRepository.Privacy privacy = creatorPrivacyRepository.setPrivacy(isPrivate, languageTag);
                handler.post(() -> {
                    creatorPrivacyRequestInFlight = false;
                    creatorPrivacyLoaded = true;
                    creatorProfilePrivate = privacy.isPrivate;
                    updateCreatorPrivacyControls();
                    clearCreatorIdentityCachesAndReload();
                    showSavedToast(privacy.isPrivate
                            ? ui("creator_privacy.saved_private")
                            : ui("creator_privacy.saved_public"));
                });
            } catch (Exception error) {
                handler.post(() -> {
                    creatorPrivacyRequestInFlight = false;
                    creatorProfilePrivate = previousValue;
                    creatorPrivacyLoaded = creatorPrivacyRepository.hasAuthenticatedSession();
                    updateCreatorPrivacyControls();
                    appendLog("creator privacy update failed: " + error.getMessage());
                    showSavedToast(error instanceof CreatorPrivacyRepository.AuthenticationException
                            ? ui("creator_privacy.login_required")
                            : ui("creator_privacy.save_failed"));
                });
            }
        });
    }

    private void beginCreatorPrivacyLogin() {
        if (creatorPrivacyRepository == null || creatorPrivacyRequestInFlight || creatorPrivacyLoginInProgress
                || DistributionChannel.isGooglePlay(this)) {
            return;
        }
        creatorPrivacyRequestInFlight = true;
        updateCreatorPrivacyControls();
        String languageTag = currentUiLanguageTag();
        creatorPrivacyExecutor.execute(() -> {
            try {
                CreatorPrivacyRepository.LoginStart start = creatorPrivacyRepository.startDiscordLogin(languageTag);
                handler.post(() -> {
                    creatorPrivacyRequestInFlight = false;
                    creatorPrivacyLoginInProgress = true;
                    updateCreatorPrivacyControls();
                    openInAppBrowser(start.authorizeUrl);
                });
            } catch (Exception error) {
                handler.post(() -> {
                    creatorPrivacyRequestInFlight = false;
                    creatorPrivacyLoginInProgress = false;
                    updateCreatorPrivacyControls();
                    appendLog("creator privacy login start failed: " + error.getMessage());
                    showSavedToast(ui("creator_privacy.login_failed"));
                });
            }
        });
    }

    private void disconnectCreatorPrivacyAccount() {
        if (creatorPrivacyRepository == null || creatorPrivacyRequestInFlight) {
            return;
        }
        creatorPrivacyRequestInFlight = true;
        updateCreatorPrivacyControls();
        String languageTag = currentUiLanguageTag();
        creatorPrivacyExecutor.execute(() -> {
            try {
                creatorPrivacyRepository.logout(languageTag);
                handler.post(() -> {
                    creatorPrivacyRequestInFlight = false;
                    creatorPrivacyLoaded = false;
                    creatorProfilePrivate = false;
                    updateCreatorPrivacyControls();
                    showSavedToast(ui("creator_privacy.disconnected"));
                });
            } catch (Exception error) {
                handler.post(() -> {
                    creatorPrivacyRequestInFlight = false;
                    updateCreatorPrivacyControls();
                    appendLog("creator privacy logout failed: " + error.getMessage());
                    showSavedToast(ui("creator_privacy.logout_failed"));
                });
            }
        });
    }

    private void finishCreatorPrivacyLogin(String loginToken) {
        if (creatorPrivacyRepository == null || creatorPrivacyRequestInFlight) {
            return;
        }
        creatorPrivacyRequestInFlight = true;
        updateCreatorPrivacyControls();
        String languageTag = currentUiLanguageTag();
        creatorPrivacyExecutor.execute(() -> {
            try {
                creatorPrivacyRepository.finishDiscordLogin(loginToken, languageTag);
                handler.post(() -> {
                    creatorPrivacyLoginInProgress = false;
                    creatorPrivacyRequestInFlight = false;
                    creatorPrivacyLoaded = false;
                    showInAppBrowser(false);
                    updateCreatorPrivacyControls();
                    showSavedToast(ui("creator_privacy.login_success"));
                    refreshCreatorPrivacy(false);
                });
            } catch (Exception error) {
                handler.post(() -> {
                    creatorPrivacyRequestInFlight = false;
                    creatorPrivacyLoginInProgress = false;
                    showInAppBrowser(false);
                    updateCreatorPrivacyControls();
                    appendLog("creator privacy login finish failed: " + error.getMessage());
                    showSavedToast(ui("creator_privacy.login_failed"));
                });
            }
        });
    }

    private void clearCreatorIdentityCachesAndReload() {
        if (lyricsRepository != null) {
            lyricsRepository.clearCache();
        }
        if (aiLyricsRepository != null) {
            aiLyricsRepository.clearCache();
        }
        if (furiganaRepository != null) {
            furiganaRepository.clearCache();
        }
        reloadCurrentLyricsFromSettings();
    }

    private String currentUiLanguageTag() {
        return aiLyricsSettings == null ? "en" : aiLyricsSettings.snapshot().uiLang;
    }

    private LinearLayout buildPollinationsAuthControl() {
        SettingsKit kit = settingsKit;
        LinearLayout container = kit.vertical();
        pollinationsAuthStatusView = kit.text("", 13.5f, kit.p.text2, kit.regular);
        pollinationsAuthStatusView.setLineSpacing(dp(3), 1f);
        pollinationsAuthStatusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        container.addView(pollinationsAuthStatusView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        pollinationsAuthCodeView = kit.text("", 20f, kit.p.text, kit.bold);
        pollinationsAuthCodeView.setGravity(Gravity.CENTER);
        pollinationsAuthCodeView.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        pollinationsAuthCodeView.setLetterSpacing(0.08f);
        pollinationsAuthCodeView.setPadding(dp(12), dp(10), dp(12), dp(10));
        pollinationsAuthCodeView.setBackground(kit.rect(kit.p.surface2, 8f, kit.p.line2, 1f));
        pollinationsAuthCodeView.setTextIsSelectable(true);
        pollinationsAuthCodeView.setVisibility(View.GONE);
        container.addView(pollinationsAuthCodeView, topMargin(matchWrap(), dp(10)));

        SettingsKit.FlowLayout actions = kit.flow(8f, 8f);
        pollinationsAuthConnectButton = kit.button(ui("pollinations.connect"), SettingsKit.BUTTON_PRIMARY, null);
        makeRemoteFocusable(pollinationsAuthConnectButton);
        pollinationsAuthConnectButton.setOnClickListener(view -> startPollinationsLogin());
        actions.addView(pollinationsAuthConnectButton);

        pollinationsAuthOpenButton = kit.button(ui("pollinations.open_login"), SettingsKit.BUTTON_NORMAL, "external");
        makeRemoteFocusable(pollinationsAuthOpenButton);
        pollinationsAuthOpenButton.setOnClickListener(view -> openPollinationsLoginPage());
        actions.addView(pollinationsAuthOpenButton);

        pollinationsAuthTestButton = kit.button(ui("pollinations.test"), SettingsKit.BUTTON_NORMAL, null);
        makeRemoteFocusable(pollinationsAuthTestButton);
        pollinationsAuthTestButton.setOnClickListener(view -> testPollinationsToken());
        actions.addView(pollinationsAuthTestButton);

        pollinationsAuthDisconnectButton = kit.button(ui("pollinations.disconnect"), SettingsKit.BUTTON_DANGER, null);
        makeRemoteFocusable(pollinationsAuthDisconnectButton);
        pollinationsAuthDisconnectButton.setOnClickListener(view -> disconnectPollinationsLogin());
        actions.addView(pollinationsAuthDisconnectButton);
        container.addView(actions, topMargin(matchWrap(), dp(12)));
        return container;
    }

    private LinearLayout buildTypographySettingsList(List<AiLyricsSettings.TypographySlot> slots) {
        LinearLayout list = settingsKit.group();
        for (AiLyricsSettings.TypographySlot slot : slots) {
            if (IvLyricsBridge.isEmbedded(this) && !slot.id.startsWith("lyrics_")) continue;
            list.addView(buildTypographySlotControl(slot), matchWrap());
        }
        return list;
    }

    /** Vocal colours by voice (Normal, Duet, Male, Female), each a round swatch that opens the picker. */
    private void buildSpeakerColorSettingsList(LinearLayout group) {
        SettingsKit kit = settingsKit;
        speakerColorSwatches.clear();
        AiLyricsSettings.SpeakerColorSettings settings = aiLyricsSettings == null
                ? AiLyricsSettings.SpeakerColorSettings.defaults() : aiLyricsSettings.snapshot().speakerColors;
        String category = "";
        LinearLayout swatches = null;
        for (AiLyricsSettings.SpeakerColorSlot slot : AiLyricsSettings.SPEAKER_COLOR_SLOTS) {
            if (!slot.titleKey.equals(category) || swatches == null) {
                category = slot.titleKey;
                swatches = kit.horizontal();
                group.addView(kit.inlineRow(ui(slot.titleKey), null, swatches), matchWrap());
            }
            String color = settings.hex(slot.id);
            FrameLayout cell = new FrameLayout(this);
            cell.setBackground(kit.pressable(kit.rect(0x00000000, 24f), 24f));
            cell.setClickable(true);
            SettingsKit.buttonRole(cell);
            makeRemoteFocusable(cell);
            View swatch = new View(this);
            swatch.setBackground(speakerSwatchDrawable(color, slot));
            swatch.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cell.addView(swatch, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
            cell.setContentDescription(speakerColorSlotLabel(slot) + ", " + color);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                cell.setTooltipText(speakerColorSlotLabel(slot) + " · " + color);
            }
            cell.setOnClickListener(view -> showSpeakerColorPicker(slot));
            swatches.addView(cell, new LinearLayout.LayoutParams(dp(48), dp(48)));
            speakerColorSwatches.put(slot.id, cell);
            registerSetting(cell, speakerColorSlotLabel(slot), null, null);
        }
        Button reset = kit.actionRow(ui("button.reset_colors"), null, SettingsKit.ACTION_NORMAL);
        makeRemoteFocusable(reset);
        reset.setOnClickListener(view -> resetSpeakerColorSettingsFromUi());
        group.addView(reset, matchWrap());
        registerSetting(reset, ui("button.reset_colors"), ui("section.speaker_colors"), null);
    }

    private android.graphics.drawable.Drawable speakerSwatchDrawable(String color, AiLyricsSettings.SpeakerColorSlot slot) {
        GradientDrawable swatch = roundDrawable(parseColor(color, slot == null ? Color.WHITE : slot.defaultColorInt()), dp(15));
        // Keeps white on white and black on black visible.
        swatch.setStroke(Math.max(1, dp(1)), 0x33808080);
        return swatch;
    }

    private GradientDrawable solidSwatchDrawable(String color) {
        GradientDrawable swatch = roundDrawable(parseColor(color, Color.rgb(30, 58, 138)), dp(14));
        swatch.setStroke(Math.max(1, dp(1)), 0x33808080);
        return swatch;
    }

    private View buildBackgroundSolidColorControl() {
        SettingsKit kit = settingsKit;
        String color = aiLyricsSettings == null
                ? "#1e3a8a"
                : aiLyricsSettings.snapshot().background.solidColor;
        LinearLayout button = kit.horizontal();
        button.setPaddingRelative(dp(10), dp(8), dp(14), dp(8));
        button.setMinimumHeight(dp(48));
        button.setBackground(kit.pressable(kit.rect(kit.p.surface2, 14f), 14f));
        button.setClickable(true);
        SettingsKit.buttonRole(button);
        makeRemoteFocusable(button);
        backgroundSolidColorSwatch = new View(this);
        backgroundSolidColorSwatch.setBackground(solidSwatchDrawable(color));
        button.addView(backgroundSolidColorSwatch, new LinearLayout.LayoutParams(dp(28), dp(28)));
        backgroundSolidColorValueView = kit.text(color.toUpperCase(Locale.ROOT), 14f, kit.p.text2, Typeface.MONOSPACE);
        LinearLayout.LayoutParams valueParams = SettingsKit.wrap();
        valueParams.setMarginStart(dp(10));
        button.addView(backgroundSolidColorValueView, valueParams);
        button.setContentDescription(ui("field.solid_color") + ", " + color);
        button.setOnClickListener(view -> showBackgroundSolidColorPicker());
        return button;
    }

    private View buildLyricsBackgroundSolidColorControl() {
        SettingsKit kit = trackPanelKit;
        AiLyricsSettings.BackgroundSettings background = editableTrackBackgroundSettings();
        String color = background == null ? "#1e3a8a" : background.solidColor;
        LinearLayout button = kit.horizontal();
        button.setPaddingRelative(dp(10), dp(8), dp(14), dp(8));
        button.setMinimumHeight(dp(48));
        button.setBackground(kit.pressable(kit.rect(kit.p.surface2, 14f), 14f));
        button.setClickable(true);
        SettingsKit.buttonRole(button);
        makeRemoteFocusable(button);
        lyricsBackgroundSolidColorSwatch = new View(this);
        lyricsBackgroundSolidColorSwatch.setBackground(solidSwatchDrawable(color));
        button.addView(lyricsBackgroundSolidColorSwatch, new LinearLayout.LayoutParams(dp(28), dp(28)));
        lyricsBackgroundSolidColorValueView = kit.text(color.toUpperCase(Locale.ROOT), 14f, kit.p.text2, Typeface.MONOSPACE);
        LinearLayout.LayoutParams valueParams = SettingsKit.wrap();
        valueParams.setMarginStart(dp(10));
        button.addView(lyricsBackgroundSolidColorValueView, valueParams);
        button.setContentDescription(ui("field.solid_color"));
        button.setOnClickListener(view -> showLyricsBackgroundSolidColorPicker());
        return button;
    }

    private void showSpeakerColorPicker(AiLyricsSettings.SpeakerColorSlot slot) {
        if (aiLyricsSettings == null || slot == null) {
            return;
        }
        String color = aiLyricsSettings.snapshot().speakerColors.hex(slot.id);
        showColorPickerDialog(
                speakerColorSlotLabel(slot),
                color,
                slot.defaultColorInt(),
                selectedColor -> saveSpeakerColor(slot, hexColor(selectedColor))
        );
    }

    private void showBackgroundSolidColorPicker() {
        if (aiLyricsSettings == null) {
            return;
        }
        String color = aiLyricsSettings.snapshot().background.solidColor;
        showColorPickerDialog(
                ui("field.solid_color"),
                color,
                Color.rgb(30, 58, 138),
                selectedColor -> {
                    aiLyricsSettings.setBackgroundSolidColor(hexColor(selectedColor));
                    AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
                    updateBackgroundSettingsUi(snapshot, false);
                    applyBackgroundSettings(snapshot);
                    onSettingsControlChanged();
                }
        );
    }

    private void showLyricsBackgroundSolidColorPicker() {
        if (aiLyricsSettings == null) {
            return;
        }
        AiLyricsSettings.BackgroundSettings current = editableTrackBackgroundSettings();
        if (current == null) {
            return;
        }
        showColorPickerDialog(
                ui("field.solid_color"),
                current.solidColor,
                Color.rgb(30, 58, 138),
                selectedColor -> {
                    AiLyricsSettings.BackgroundSettings latest = editableTrackBackgroundSettings();
                    if (latest == null) {
                        return;
                    }
                    saveCurrentTrackBackgroundSettings(new AiLyricsSettings.BackgroundSettings(
                            latest.mode,
                            latest.brightness,
                            latest.blur,
                            latest.noise,
                            latest.reduceMotion,
                            hexColor(selectedColor),
                            latest.videoScale
                    ), false);
                }
        );
    }

    private void showColorPickerDialog(String title, String initialHex, int fallbackColor, ColorPickedCallback callback) {
        SettingsKit kit = settingsKit == null || isLyricsMetaMenuPopupVisible() ? trackPanelKit : settingsKit;
        int initialColor = parseColor(initialHex, fallbackColor);
        SettingsSheet sheet = new SettingsSheet(this, kit, title, null);
        LinearLayout content = kit.vertical();
        content.setPaddingRelative(dp(16), 0, dp(16), dp(8));
        ColorPickerView picker = new ColorPickerView(this);
        picker.setColor(initialColor);
        content.addView(picker, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(isLandscapeLayout() ? 180 : 260)));

        LinearLayout previewRow = kit.horizontal();
        previewRow.setPaddingRelative(dp(8), dp(8), dp(8), 0);
        View swatch = new View(this);
        swatch.setBackground(roundDrawable(initialColor, dp(14)));
        previewRow.addView(swatch, new LinearLayout.LayoutParams(dp(50), dp(50)));
        EditText value = kit.field("#000000", false, false);
        value.setSelectAllOnFocus(true);
        value.setText(hexColor(initialColor));
        value.setTypeface(Typeface.MONOSPACE);
        value.setTextDirection(View.TEXT_DIRECTION_LTR);
        value.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        value.setContentDescription(title);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        valueParams.setMarginStart(dp(12));
        previewRow.addView(value, valueParams);
        content.addView(previewRow, matchWrap());
        sheet.body().addView(content, matchWrap());

        final boolean[] updatingColorInput = {false};
        picker.setOnColorChangedListener(color -> {
            swatch.setBackground(roundDrawable(color, dp(14)));
            updatingColorInput[0] = true;
            value.setText(hexColor(color));
            value.setSelection(value.getText().length());
            value.setTextColor(kit.p.text);
            updatingColorInput[0] = false;
        });
        value.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence sequence, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence sequence, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                if (updatingColorInput[0]) {
                    return;
                }
                String normalized = normalizeColorInput(editable == null ? "" : editable.toString());
                if (normalized == null) {
                    value.setTextColor(editable == null || editable.toString().trim().isEmpty() ? kit.p.text : kit.p.danger);
                    return;
                }
                int color = parseColor(normalized, fallbackColor);
                picker.setColor(color);
                swatch.setBackground(roundDrawable(color, dp(14)));
                value.setTextColor(kit.p.text);
            }
        });
        sheet.setActions(ui("button.close"), ui("button.apply_colors"), false, () -> {
            String normalized = normalizeColorInput(value.getText().toString());
            if (normalized == null) {
                value.setTextColor(kit.p.danger);
                showSavedToast(uiFormat("toast.invalid_color_format", title));
                return;
            }
            if (callback != null) {
                callback.onColorPicked(parseColor(normalized, fallbackColor));
            }
            sheet.dismiss();
        });
        sheet.show();
    }

    private interface ColorPickedCallback {
        void onColorPicked(int color);
    }

    private void saveSpeakerColor(AiLyricsSettings.SpeakerColorSlot changedSlot, String color) {
        if (aiLyricsSettings == null || changedSlot == null) {
            return;
        }
        AiLyricsSettings.Snapshot current = aiLyricsSettings.snapshot();
        Map<String, String> colors = new LinkedHashMap<>();
        for (AiLyricsSettings.SpeakerColorSlot slot : AiLyricsSettings.SPEAKER_COLOR_SLOTS) {
            String value = slot.id.equals(changedSlot.id) ? color : current.speakerColors.hex(slot.id);
            colors.put(slot.id, AiLyricsSettings.isHexColor(value) ? value : slot.defaultColor);
        }
        aiLyricsSettings.setSpeakerColors(colors);
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        updateSpeakerColorSettingsUi(snapshot);
        applySpeakerColorSettings(snapshot);
        onSettingsControlChanged();
    }

    private void resetSpeakerColorSettingsFromUi() {
        if (aiLyricsSettings == null) {
            return;
        }
        aiLyricsSettings.resetSpeakerColors();
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        updateSpeakerColorSettingsUi(snapshot);
        applySpeakerColorSettings(snapshot);
        showSavedToast(ui("toast.speaker_colors_reset"));
    }

    private void updateSpeakerColorSettingsUi(AiLyricsSettings.Snapshot snapshot) {
        AiLyricsSettings.SpeakerColorSettings settings = snapshot == null
                ? AiLyricsSettings.SpeakerColorSettings.defaults()
                : snapshot.speakerColors;
        if (useSyncCreatorSpeakerColorsSwitch != null) {
            suppressSettingsEvents = true;
            useSyncCreatorSpeakerColorsSwitch.setChecked(snapshot == null || snapshot.useSyncCreatorSpeakerColors);
            suppressSettingsEvents = false;
        }
        for (AiLyricsSettings.SpeakerColorSlot slot : AiLyricsSettings.SPEAKER_COLOR_SLOTS) {
            String color = settings.hex(slot.id);
            updateSpeakerColorSwatch(slot.id, color);
        }
    }

    private void updateSpeakerColorSwatch(String slotId, String color) {
        View cell = speakerColorSwatches.get(slotId);
        if (cell == null) {
            return;
        }
        AiLyricsSettings.SpeakerColorSlot slot = AiLyricsSettings.speakerColorSlotById(slotId);
        View swatch = cell instanceof ViewGroup && ((ViewGroup) cell).getChildCount() > 0
                ? ((ViewGroup) cell).getChildAt(0) : cell;
        swatch.setBackground(speakerSwatchDrawable(color, slot));
        cell.setContentDescription(speakerColorSlotLabel(slot) + ", " + color);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            cell.setTooltipText(speakerColorSlotLabel(slot) + " · " + color);
        }
    }

    private String speakerColorSlotLabel(AiLyricsSettings.SpeakerColorSlot slot) {
        if (slot == null) {
            return "";
        }
        if (AiLyricsSettings.SPEAKER_COLOR_NORMAL.equals(slot.id)) {
            return ui(slot.titleKey);
        }
        int number = trailingNumber(slot.id);
        return number > 0 ? ui(slot.titleKey) + " " + number : ui(slot.titleKey);
    }

    private int trailingNumber(String value) {
        String text = value == null ? "" : value.trim();
        int end = text.length();
        int start = end;
        while (start > 0 && Character.isDigit(text.charAt(start - 1))) {
            start--;
        }
        if (start >= end) {
            return -1;
        }
        try {
            return Integer.parseInt(text.substring(start, end));
        } catch (Exception ignored) {
            return -1;
        }
    }

    private int parseColor(String color, int fallback) {
        try {
            return Color.parseColor(color);
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private String hexColor(int color) {
        return String.format(Locale.ROOT, "#%06x", color & 0x00ffffff);
    }

    private String normalizeColorInput(String color) {
        String value = color == null ? "" : color.trim();
        if (!AiLyricsSettings.isHexColor(value)) {
            return null;
        }
        return (value.startsWith("#") ? value : "#" + value).toLowerCase(Locale.ROOT);
    }

    /** One typography item: a header with its layer colour and current values, and the size and weight under it. */
    private View buildTypographySlotControl(AiLyricsSettings.TypographySlot slot) {
        SettingsKit kit = settingsKit;
        LinearLayout row = kit.vertical();
        LinearLayout head = kit.horizontal();
        head.setPaddingRelative(dp(20), dp(12), dp(18), dp(12));
        head.setMinimumHeight(dp(60));
        head.setClickable(true);
        head.setBackground(kit.rowPress());
        makeRemoteFocusable(head);
        View mark = new View(this);
        mark.setBackground(kit.oval(typographyRoleColor(slot.id), dp(8)));
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(mark, new LinearLayout.LayoutParams(dp(8), dp(8)));
        SettingsKit.AdaptiveRow texts = new SettingsKit.AdaptiveRow(this, dp(96), dp(8));
        TextView title = kit.rowLabel(ui(slot.titleKey));
        texts.addView(title);
        TextView value = kit.text("", 14f, kit.p.accentText, kit.regular);
        texts.addView(value);
        typographyValueViews.put(slot.id, value);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textParams.setMarginStart(dp(14));
        textParams.setMarginEnd(dp(10));
        head.addView(texts, textParams);
        ImageView chevron = new ImageView(this);
        chevron.setImageDrawable(kit.icon("down", kit.p.text3, 20f));
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(chevron, new LinearLayout.LayoutParams(dp(20), dp(20)));
        head.setOnClickListener(view -> openTypographyRow(row.getChildAt(1).getVisibility() == View.VISIBLE ? null : slot.id));
        SettingsKit.buttonRole(head, () -> row.getChildAt(1).getVisibility() == View.VISIBLE);
        row.addView(head, matchWrap());
        typographyRows.put(slot.id, row);

        LinearLayout details = kit.vertical();
        details.setVisibility(View.GONE);
        details.setPadding(0, 0, 0, dp(6));
        AiLyricsSettings.TypographyStyle initial = aiLyricsSettings.snapshot().typography.style(slot.id);
        SettingsKit.Range size = settingsRange(70, 160, 1, "%", ui(slot.titleKey) + ", " + ui("typography.size"),
                slot.defaultStyle().sizePercent);
        size.setValue(initial.sizePercent);
        size.listener = (sizePercent, commit) -> {
            if (commit || suppressSettingsEvents || aiLyricsSettings == null) {
                return;
            }
            AiLyricsSettings.TypographyStyle current = aiLyricsSettings.snapshot().typography.style(slot.id);
            aiLyricsSettings.setTypographyStyle(slot.id, sizePercent, current.weight);
            applyTypographySettings(aiLyricsSettings.snapshot());
            updateTypographyValue(slot.id);
        };
        typographySizeRanges.put(slot.id, size);
        details.addView(kit.rangeRow(ui("typography.size"), null, size), matchWrap());

        String[] weights = {
                AiLyricsSettings.TYPO_WEIGHT_REGULAR,
                AiLyricsSettings.TYPO_WEIGHT_SEMIBOLD,
                AiLyricsSettings.TYPO_WEIGHT_BOLD
        };
        List<SettingsKit.Option> options = new ArrayList<>();
        for (String weight : weights) {
            options.add(new SettingsKit.Option(weight, typographyWeightLabel(weight),
                    ui(slot.titleKey) + ", " + typographyWeightLabel(weight)));
        }
        SettingsKit.Choice weightChoice = kit.segmented(options, AiLyricsSettings.normalizeTypographyWeight(initial.weight), weight -> {
            if (aiLyricsSettings == null) return;
            AiLyricsSettings.TypographyStyle current = aiLyricsSettings.snapshot().typography.style(slot.id);
            aiLyricsSettings.setTypographyStyle(slot.id, current.sizePercent, weight);
            applyTypographySettings(aiLyricsSettings.snapshot());
            updateTypographyValue(slot.id);
        });
        focusableItems(weightChoice);
        typographyWeightChoices.put(slot.id, weightChoice);
        LinearLayout weightRow = kit.vertical();
        weightRow.setPaddingRelative(dp(20), dp(4), dp(20), dp(12));
        weightRow.addView(weightChoice.view, matchWrap());
        details.addView(weightRow, matchWrap());
        row.addView(details, matchWrap());
        updateTypographyValue(slot.id);
        registerSetting(row, ui(slot.titleKey), ui(slot.descriptionKey), () -> {
            if (!slot.id.startsWith("vinyl_")) showTypographyGroup(slot.id.startsWith("lyrics_") ? "lyrics" : "main");
            openTypographyRow(slot.id);
        });
        return row;
    }

    /** Opens one item's controls and closes the others; null closes them all. */
    private void openTypographyRow(String slotId) {
        SettingsMotion.layoutChange(settingsMenuPages.get(settingsRoute));
        for (Map.Entry<String, LinearLayout> entry : typographyRows.entrySet()) {
            boolean open = entry.getKey().equals(slotId);
            LinearLayout row = entry.getValue();
            row.getChildAt(1).setVisibility(open ? View.VISIBLE : View.GONE);
            ViewGroup head = (ViewGroup) row.getChildAt(0);
            head.getChildAt(head.getChildCount() - 1).animate().rotation(open ? 180f : 0f)
                    .setDuration(SettingsMotion.EXPAND_MS).setInterpolator(SettingsMotion.EMPHASIZED).start();
        }
    }

    private int typographyRoleColor(String slotId) {
        if (slotId.endsWith("_title")) return settingsKit.p.text3;
        if (slotId.endsWith("_artist")) return settingsKit.p.text4;
        if (slotId.contains("pronunciation")) return settingsKit.p.layerPhonetic;
        if (slotId.contains("translation")) return settingsKit.p.layerTranslation;
        return settingsKit.p.layerOriginal;
    }

    private void updateTypographyValue(String slotId) {
        TextView value = typographyValueViews.get(slotId);
        if (value == null || aiLyricsSettings == null) return;
        AiLyricsSettings.TypographyStyle style = aiLyricsSettings.snapshot().typography.style(slotId);
        value.setText(style.sizePercent + "% · " + typographyWeightLabel(style.weight));
    }

    private void syncTypographyControls(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null) return;
        for (Map.Entry<String, SettingsKit.Range> entry : typographySizeRanges.entrySet()) {
            AiLyricsSettings.TypographyStyle style = snapshot.typography.style(entry.getKey());
            entry.getValue().setValue(style.sizePercent);
            SettingsKit.Choice weight = typographyWeightChoices.get(entry.getKey());
            if (weight != null) weight.select(AiLyricsSettings.normalizeTypographyWeight(style.weight));
            updateTypographyValue(entry.getKey());
        }
    }

    /** Explanation style for the standard lyrics view and, in the app, LP mode. */
    private View buildCulturalAnnotationStyleControl() {
        SettingsKit kit = settingsKit;
        LinearLayout body = kit.vertical();
        boolean embedded = IvLyricsBridge.isEmbedded(this);
        culturalAnnotationColumnChoice = null;
        if (!embedded) {
            List<SettingsKit.Option> columns = new ArrayList<>();
            columns.add(new SettingsKit.Option("standard", ui("settings.annotation_standard")));
            columns.add(new SettingsKit.Option("vinyl", ui("vinyl.mode")));
            culturalAnnotationColumnChoice = kit.segmented(columns, "standard", this::showCulturalAnnotationColumn);
            focusableItems(culturalAnnotationColumnChoice);
            LinearLayout switchRow = kit.vertical();
            switchRow.setPaddingRelative(dp(20), dp(14), dp(20), dp(2));
            switchRow.addView(culturalAnnotationColumnChoice.view, matchWrap());
            body.addView(switchRow, matchWrap());
        }
        culturalAnnotationStandardColumn = buildCulturalAnnotationColumn(false);
        body.addView(culturalAnnotationStandardColumn, matchWrap());
        culturalAnnotationVinylColumn = null;
        if (!embedded) {
            culturalAnnotationVinylColumn = buildCulturalAnnotationColumn(true);
            culturalAnnotationVinylColumn.setVisibility(View.GONE);
            body.addView(culturalAnnotationVinylColumn, matchWrap());
        }
        return body;
    }

    private LinearLayout buildCulturalAnnotationColumn(boolean vinyl) {
        SettingsKit kit = settingsKit;
        LinearLayout column = kit.dividedList();
        String prefix = vinyl ? ui("vinyl.mode") + " · " : "";
        Runnable reveal = vinyl ? () -> showCulturalAnnotationColumn("vinyl") : () -> showCulturalAnnotationColumn("standard");
        SettingsKit.ValueRow font = kit.valueRow(ui("setting.cultural_font_family"));
        makeRemoteFocusable(font);
        font.setOnClickListener(view -> showCulturalFontSheet(vinyl));
        if (vinyl) culturalAnnotationVinylFontRow = font; else culturalAnnotationFontRow = font;
        column.addView(font, matchWrap());
        registerSetting(font, prefix + ui("setting.cultural_font_family"), null, reveal);

        SettingsKit.Range size = settingsRange(10, 28, 1, "px", prefix + ui("setting.cultural_font_size"), vinyl ? 12 : 14);
        size.listener = (value, commit) -> {
            if (commit || suppressSettingsEvents || aiLyricsSettings == null) return;
            if (vinyl) {
                aiLyricsSettings.setCulturalAnnotationsVinylFontSize(value);
                applyCulturalAnnotationsToVinylView();
            } else {
                aiLyricsSettings.setCulturalAnnotationsFontSize(value);
                applyCulturalAnnotationsToViews();
            }
        };
        if (vinyl) culturalAnnotationVinylFontSizeSeekBar = size.seekBar; else culturalAnnotationFontSizeSeekBar = size.seekBar;
        LinearLayout sizeRow = kit.rangeRow(ui("setting.cultural_font_size"), null, size);
        column.addView(sizeRow, matchWrap());
        registerSetting(sizeRow, prefix + ui("setting.cultural_font_size"), null, reveal);

        SettingsKit.Range weight = settingsRange(100, 900, 100, "", prefix + ui("setting.cultural_font_weight"), 300);
        weight.listener = (value, commit) -> {
            if (commit || suppressSettingsEvents || aiLyricsSettings == null) return;
            if (vinyl) {
                aiLyricsSettings.setCulturalAnnotationsVinylFontWeight(value);
                applyCulturalAnnotationsToVinylView();
            } else {
                aiLyricsSettings.setCulturalAnnotationsFontWeight(value);
                applyCulturalAnnotationsToViews();
            }
        };
        if (vinyl) culturalAnnotationVinylFontWeightSeekBar = weight.seekBar; else culturalAnnotationFontWeightSeekBar = weight.seekBar;
        LinearLayout weightRow = kit.rangeRow(ui("setting.cultural_font_weight"), null, weight);
        column.addView(weightRow, matchWrap());
        registerSetting(weightRow, prefix + ui("setting.cultural_font_weight"), null, reveal);

        SettingsKit.Range opacity = settingsRange(20, 100, 1, "%", prefix + ui("setting.cultural_opacity"), 60);
        opacity.listener = (value, commit) -> {
            if (commit || suppressSettingsEvents || aiLyricsSettings == null) return;
            if (vinyl) {
                aiLyricsSettings.setCulturalAnnotationsVinylOpacity(value);
                applyCulturalAnnotationsToVinylView();
            } else {
                aiLyricsSettings.setCulturalAnnotationsOpacity(value);
                applyCulturalAnnotationsToViews();
            }
        };
        if (vinyl) culturalAnnotationVinylOpacitySeekBar = opacity.seekBar; else culturalAnnotationOpacitySeekBar = opacity.seekBar;
        LinearLayout opacityRow = kit.rangeRow(ui("setting.cultural_opacity"), null, opacity);
        column.addView(opacityRow, matchWrap());
        registerSetting(opacityRow, prefix + ui("setting.cultural_opacity"), null, reveal);
        return column;
    }

    private List<SettingsKit.Option> culturalFontOptions() {
        List<SettingsKit.Option> options = new ArrayList<>();
        options.add(new SettingsKit.Option(AiLyricsSettings.CULTURAL_FONT_PRETENDARD, ui("font.pretendard")));
        options.add(new SettingsKit.Option(AiLyricsSettings.CULTURAL_FONT_SYSTEM, ui("font.system")));
        options.add(new SettingsKit.Option(AiLyricsSettings.CULTURAL_FONT_SERIF, ui("font.serif")));
        options.add(new SettingsKit.Option(AiLyricsSettings.CULTURAL_FONT_MONOSPACE, ui("font.monospace")));
        return options;
    }

    private void showCulturalFontSheet(boolean vinyl) {
        if (aiLyricsSettings == null) return;
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        showSettingsChoiceSheet(ui("setting.cultural_font_family"), null, culturalFontOptions(),
                AiLyricsSettings.normalizeCulturalFontFamily(vinyl
                        ? snapshot.culturalAnnotationsVinylFontFamily : snapshot.culturalAnnotationsFontFamily), family -> {
                    if (vinyl) {
                        aiLyricsSettings.setCulturalAnnotationsVinylFontFamily(family);
                        applyCulturalAnnotationsToVinylView();
                        rebuildCulturalAnnotationVinylFontButtons();
                    } else {
                        aiLyricsSettings.setCulturalAnnotationsFontFamily(family);
                        applyCulturalAnnotationsToViews();
                        rebuildCulturalAnnotationFontButtons();
                    }
                });
    }

    private void showCulturalAnnotationColumn(String column) {
        boolean vinyl = "vinyl".equals(column) && culturalAnnotationVinylColumn != null;
        SettingsMotion.layoutChange(settingsMenuPages.get(settingsRoute));
        if (culturalAnnotationStandardColumn != null) culturalAnnotationStandardColumn.setVisibility(vinyl ? View.GONE : View.VISIBLE);
        if (culturalAnnotationVinylColumn != null) culturalAnnotationVinylColumn.setVisibility(vinyl ? View.VISIBLE : View.GONE);
        if (culturalAnnotationColumnChoice != null && !column.equals(culturalAnnotationColumnChoice.selected)) {
            culturalAnnotationColumnChoice.select(column);
        }
        updateSettingsPreviewKind();
    }

    private void rebuildCulturalAnnotationFontButtons() {
        if (culturalAnnotationFontRow == null || aiLyricsSettings == null) {
            return;
        }
        culturalAnnotationFontRow.setValue(optionLabel(culturalFontOptions(), AiLyricsSettings.normalizeCulturalFontFamily(
                aiLyricsSettings.snapshot().culturalAnnotationsFontFamily)));
    }

    private void rebuildCulturalAnnotationVinylFontButtons() {
        if (culturalAnnotationVinylFontRow == null || aiLyricsSettings == null) {
            return;
        }
        culturalAnnotationVinylFontRow.setValue(optionLabel(culturalFontOptions(), AiLyricsSettings.normalizeCulturalFontFamily(
                aiLyricsSettings.snapshot().culturalAnnotationsVinylFontFamily)));
    }

    private String typographyWeightLabel(String weight) {
        String normalized = AiLyricsSettings.normalizeTypographyWeight(weight);
        if (AiLyricsSettings.TYPO_WEIGHT_REGULAR.equals(normalized)) {
            return ui("typography.weight.regular");
        }
        if (AiLyricsSettings.TYPO_WEIGHT_BOLD.equals(normalized)) {
            return ui("typography.weight.bold");
        }
        return ui("typography.weight.semibold");
    }

    /** Brings the provider list and the open provider's fields in line with the settings. */
    private void buildProviderButtons() {
        if (aiLyricsSettings == null || settingsKit == null) {
            return;
        }
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        updateAiProviderOwners(snapshot);
        if (aiProviderList != null) {
            List<SettingsProviderList.Item> items = new ArrayList<>();
            for (String providerId : snapshot.aiProviderOrder) {
                AiLyricsSettings.Provider provider = AiLyricsSettings.aiProviderById(providerId);
                if (provider == null) {
                    continue;
                }
                boolean enabled = snapshot.isAiProviderEnabled(provider.id);
                String missing = enabled ? aiProviderMissing(provider, snapshot) : null;
                items.add(new SettingsProviderList.Item(provider.id, provider.label,
                        missing == null ? aiProviderAbilities(provider) : missing, missing != null, enabled,
                        uiFormat("setting.ai_provider_toggle_format", provider.label)));
            }
            aiProviderList.show(items, settingsMenuPages.get(SETTINGS_TAB_AI));
        }
        AiLyricsSettings.Snapshot open = openProviderSnapshot();
        int aiControlsVisibility = open.provider.translationOnly() ? View.GONE : View.VISIBLE;
        if (providerBaseUrlGroup != null) providerBaseUrlGroup.setVisibility(aiControlsVisibility);
        if (providerModelGroup != null) providerModelGroup.setVisibility(aiControlsVisibility);
        if (providerAdvancedGroup != null) providerAdvancedGroup.setVisibility(aiControlsVisibility);
        updatePollinationsAuthUi();
        updateAiModelPickerUi(open);
        rebuildOpenAIConnectionsUi();
    }

    /** What keeps a provider in use from answering, or null when it is ready. */
    private String aiProviderMissing(AiLyricsSettings.Provider provider, AiLyricsSettings.Snapshot snapshot) {
        AiLyricsSettings.Snapshot own = snapshot.forProvider(provider.id);
        if (own == null) return null;
        if (!own.hasApiKey()) return ui("status.ai_key_needed");
        return provider.translationOnly() || own.hasModel() ? null : ui("status.ai_model_needed");
    }

    private String aiProviderAbilities(AiLyricsSettings.Provider provider) {
        List<String> abilities = new ArrayList<>();
        if (provider.canTranslate()) abilities.add(ui("preview.translation"));
        if (provider.canPronounce()) abilities.add(ui("preview.pronunciation"));
        return TextUtils.join(" · ", abilities);
    }

    /** The provider that answers first for each kind of text: in use, able to write it, and ready. */
    private void updateAiProviderOwners(AiLyricsSettings.Snapshot snapshot) {
        if (aiTranslationOwnerView == null || aiPronunciationOwnerView == null) return;
        AiLyricsSettings.Provider translation = null;
        AiLyricsSettings.Provider pronunciation = null;
        for (String providerId : enabledAiProviders()) {
            AiLyricsSettings.Provider provider = AiLyricsSettings.aiProviderById(providerId);
            if (aiProviderMissing(provider, snapshot) != null) continue;
            if (translation == null && provider.canTranslate()) translation = provider;
            if (pronunciation == null && provider.canPronounce()) pronunciation = provider;
        }
        aiTranslationOwnerView.setText(translation == null ? ui("settings.owner_none") : translation.label);
        aiPronunciationOwnerView.setText(pronunciation == null ? ui("settings.owner_none") : pronunciation.label);
        List<AiLyricsSettings.Snapshot> research = snapshot.researchSnapshots();
        aiResearchRow.setValue(research.isEmpty() ? ui("settings.owner_none") : snapshot.forResearch().provider.label);
        aiResearchRow.setChoosable(research.size() > 1);
    }

    private void updateProviderButtons() {
        if (aiProviderList == null && providerDetailsContainer == null) {
            return;
        }
        buildProviderButtons();
    }

    private void updateAiModelPickerUi(AiLyricsSettings.Snapshot snapshot) {
        if (aiModelPickerButton == null) return;
        aiModelPickerButton.setVisibility(snapshot.provider.translationOnly() ? View.GONE : View.VISIBLE);
        // One button serves every provider; a request for this one's models goes on.
        if (snapshot.provider.id.equals(aiModelPickerButton.getTag())) return;
        aiModelPickerButton.setTag(snapshot.provider.id);
        aiModelRequestId++;
        aiModelPickerButton.setEnabled(true);
        aiModelPickerButton.setText(ui("button.choose_model"));
    }

    private boolean isCurrentModelRequest(int requestId, AiLyricsSettings.Snapshot snapshot) {
        if (isFinishing() || isDestroyed() || requestId != aiModelRequestId) return false;
        AiLyricsSettings.Snapshot current = openProviderSnapshot();
        String baseUrl = textOf(baseUrlInput);
        if (baseUrl.isEmpty()) baseUrl = current.provider.defaultBaseUrl;
        return current.provider.id.equals(snapshot.provider.id)
                && baseUrl.equals(snapshot.baseUrl)
                && textOf(apiKeysInput).equals(snapshot.apiKeys)
                && java.util.Objects.equals(current.pollinationsAccessToken, snapshot.pollinationsAccessToken);
    }

    private void loadAiModels() {
        if (aiLyricsSettings == null || aiModelPickerButton == null) return;
        applyAiSettingsFromUi(false);
        AiLyricsSettings.Snapshot snapshot = openProviderSnapshot();
        if (snapshot.provider.translationOnly()) return;
        String accessToken = snapshot.pollinationsAccessToken == null ? "" : snapshot.pollinationsAccessToken.trim();
        String apiKey = "pollinations".equals(snapshot.provider.id) && !accessToken.isEmpty()
                ? accessToken : firstApiKey(snapshot.apiKeys);
        final int requestId = ++aiModelRequestId;
        aiModelPickerButton.setEnabled(false);
        aiModelPickerButton.setText(ui("status.model_loading"));
        aiModelExecutor.execute(() -> {
            AiProviderModels.Catalog catalog = null;
            Exception failure = null;
            try {
                catalog = AiProviderModels.fetch(snapshot.provider.id, snapshot.baseUrl, apiKey);
            } catch (Exception error) {
                failure = error;
            }
            AiProviderModels.Catalog loaded = catalog;
            Exception loadFailure = failure;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || requestId != aiModelRequestId) return;
                aiModelPickerButton.setEnabled(true);
                aiModelPickerButton.setText(ui("button.choose_model"));
                if (!isCurrentModelRequest(requestId, snapshot)) return;
                if (loadFailure != null) {
                    appendLog(snapshot.provider.id + " model list error: " + loadFailure.getMessage());
                    showSavedToast(ui("toast.model_load_failed"));
                    return;
                }
                if (loaded.models.isEmpty()) {
                    showSavedToast(ui("toast.model_empty"));
                    return;
                }
                showAiModelDialog(loaded.models, requestId, snapshot);
            });
        });
    }

    private void showAiModelDialog(List<AiProviderModels.Model> models, int requestId, AiLyricsSettings.Snapshot snapshot) {
        if (models == null || models.isEmpty() || isFinishing()) return;
        SettingsSheet sheet = new SettingsSheet(this, settingsKit, ui("dialog.select_model"), null);
        sheet.setChoices(modelOptions(models), textOf(modelInput), modelId -> {
            if (!isCurrentModelRequest(requestId, snapshot)) return;
            modelInput.setText(modelId);
            modelInput.setSelection(modelId.length());
            if (aiSettingsStatusView != null) aiSettingsStatusView.setText(ui("toast.settings_saved"));
            buildProviderButtons();
        });
        sheet.show();
    }

    private List<SettingsKit.Option> modelOptions(List<AiProviderModels.Model> models) {
        List<SettingsKit.Option> options = new ArrayList<>();
        for (AiProviderModels.Model model : models) {
            String label = model.displayLabel();
            options.add(new SettingsKit.Option(model.id, label, label.equals(model.id) ? null : model.id));
        }
        return options;
    }

    private String firstApiKey(String rawValue) {
        String value = rawValue == null ? "" : rawValue.trim();
        if (value.isEmpty()) return "";
        if (value.startsWith("[")) {
            try {
                org.json.JSONArray array = new org.json.JSONArray(value);
                for (int index = 0; index < array.length(); index++) {
                    String key = array.optString(index, "").trim();
                    if (!key.isEmpty()) return key;
                }
            } catch (Exception ignored) {
                // Fall through to newline/comma parsing.
            }
        }
        for (String item : value.split("[\\n,]")) {
            String key = item.trim();
            if (!key.isEmpty()) return key;
        }
        return "";
    }

    private void saveOpenAIConnections(List<OpenAIConnection> connections) {
        aiLyricsSettings.setOpenAIConnections(connections);
        rebuildOpenAIConnectionsUi();
    }

    private void rebuildOpenAIConnectionsUi() {
        if (openAIConnectionsContainer == null || aiLyricsSettings == null || settingsKit == null) return;
        boolean visible = "chatgpt".equals(openProviderSnapshot().provider.id);
        openAIConnectionsContainer.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible) return;
        SettingsKit kit = settingsKit;
        if (openAIConnectionList == null) {
            openAIConnectionList = settingsProviderList(false, new SettingsProviderList.Listener() {
                @Override public void onOpen(String id) {
                    for (OpenAIConnection connection : aiLyricsSettings.openAIConnections()) {
                        if (connection.id.equals(id)) editOpenAIConnection(connection);
                    }
                }

                @Override public void onToggle(String id, boolean enabled) {
                    List<OpenAIConnection> next = new ArrayList<>(aiLyricsSettings.openAIConnections());
                    next.replaceAll(entry -> !entry.id.equals(id) ? entry : new OpenAIConnection(entry.id, entry.name,
                            entry.baseUrl, entry.apiKeys, entry.model, enabled));
                    saveOpenAIConnections(next);
                }

                @Override public void onMove(int from, int to) {
                    List<OpenAIConnection> next = new ArrayList<>(aiLyricsSettings.openAIConnections());
                    if (from < 0 || to < 0 || from >= next.size() || to >= next.size()) return;
                    next.add(to, next.remove(from));
                    saveOpenAIConnections(next);
                }
            });
            openAIConnectionsContainer.removeAllViews();
            openAIConnectionsContainer.addView(kit.sectionHeader(ui("openai.connections"), ui("openai.connections_desc")), matchWrap());
            openAIConnectionsContainer.addView(openAIConnectionList.view, matchWrap());
            Button add = kit.actionRow(ui("openai.add_connection"), null, SettingsKit.ACTION_NORMAL);
            makeRemoteFocusable(add);
            add.setOnClickListener(view -> editOpenAIConnection(new OpenAIConnection("", "API", "", "", "", true)));
            LinearLayout addGroup = kit.group();
            addGroup.addView(add, matchWrap());
            openAIConnectionsContainer.addView(addGroup, topMargin(matchWrap(), dp(10)));
        }
        List<SettingsProviderList.Item> items = new ArrayList<>();
        for (OpenAIConnection connection : aiLyricsSettings.openAIConnections()) {
            String name = connection.name.isEmpty() ? "API" : connection.name;
            items.add(new SettingsProviderList.Item(connection.id, name,
                    connection.model.isEmpty() ? ui("status.ai_model_needed") : connection.model,
                    connection.enabled && !connection.isReady(), connection.enabled, name));
        }
        openAIConnectionList.show(items, settingsMenuPages.get(SETTINGS_ROUTE_AI_PROVIDER));
    }

    private void editOpenAIConnection(OpenAIConnection connection) {
        applyAiSettingsFromUi(false);
        SettingsKit kit = settingsKit;
        SettingsSheet editor = new SettingsSheet(this, kit, ui("openai.connection"), null);
        LinearLayout form = editor.body();
        EditText name = kit.field("API", false, false);
        name.setText(connection.name);
        form.addView(sheetField(ui("openai.connection_name"), name), matchWrap());
        EditText baseUrl = kit.field("https://api.openai.com/v1", false, false);
        baseUrl.setTextDirection(View.TEXT_DIRECTION_LTR);
        baseUrl.setText(connection.baseUrl);
        form.addView(sheetField(ui("field.base_url"), baseUrl), matchWrap());
        EditText keys = kit.field("", true, true);
        keys.setText(connection.apiKeys);
        form.addView(sheetField(ui("field.api_key"), keys), matchWrap());
        EditText model = kit.field("", false, false);
        model.setText(connection.model);
        LinearLayout modelField = sheetField(ui("field.model"), model);
        Button choose = kit.button(ui("button.choose_model"), SettingsKit.BUTTON_NORMAL, null);
        makeRemoteFocusable(choose);
        modelField.addView(choose, topMargin(matchWrap(), dp(10)));
        form.addView(modelField, matchWrap());
        boolean existing = aiLyricsSettings.openAIConnections().stream().anyMatch(entry -> entry.id.equals(connection.id));
        if (existing) {
            Button remove = kit.button(ui("openai.remove_connection"), SettingsKit.BUTTON_DANGER, null);
            makeRemoteFocusable(remove);
            remove.setOnClickListener(view -> {
                List<OpenAIConnection> next = new ArrayList<>(aiLyricsSettings.openAIConnections());
                next.removeIf(entry -> entry.id.equals(connection.id));
                saveOpenAIConnections(next);
                editor.dismiss();
            });
            LinearLayout removeRow = kit.vertical();
            removeRow.setPaddingRelative(dp(24), dp(12), dp(24), dp(8));
            removeRow.addView(remove, matchWrap());
            form.addView(removeRow, matchWrap());
        }
        editor.setActions(ui("button.close"), ui("openai.save_connection"), false, () -> {
            OpenAIConnection saved = new OpenAIConnection(connection.id, textOf(name), textOf(baseUrl),
                    textOf(keys), textOf(model), connection.enabled);
            List<OpenAIConnection> next = new ArrayList<>(aiLyricsSettings.openAIConnections());
            int place = -1;
            for (int i = 0; i < next.size(); i++) if (next.get(i).id.equals(saved.id)) place = i;
            if (place >= 0) next.set(place, saved); else next.add(saved);
            saveOpenAIConnections(next);
            editor.dismiss();
        });
        choose.setOnClickListener(view -> {
            String requestBase = textOf(baseUrl).isEmpty() ? "https://api.openai.com/v1" : textOf(baseUrl);
            String requestKeys = textOf(keys);
            choose.setEnabled(false);
            choose.setText(ui("status.model_loading"));
            aiModelExecutor.execute(() -> {
                AiProviderModels.Catalog catalog = null;
                try { catalog = AiProviderModels.fetch("chatgpt", requestBase, firstApiKey(requestKeys)); }
                catch (Exception ignored) { }
                AiProviderModels.Catalog loaded = catalog;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !editor.isShowing()) return;
                    choose.setEnabled(true);
                    choose.setText(ui("button.choose_model"));
                    String currentBase = textOf(baseUrl).isEmpty() ? "https://api.openai.com/v1" : textOf(baseUrl);
                    if (!currentBase.equals(requestBase) || !textOf(keys).equals(requestKeys)) return;
                    if (loaded == null || loaded.models.isEmpty()) { showSavedToast(ui("toast.model_load_failed")); return; }
                    SettingsSheet models = new SettingsSheet(this, kit, ui("dialog.select_model"), null);
                    models.setChoices(modelOptions(loaded.models), textOf(model), modelId -> {
                        if (editor.isShowing()) model.setText(modelId);
                    });
                    models.show();
                });
            });
        });
        editor.show();
    }

    private LinearLayout sheetField(String title, EditText input) {
        LinearLayout field = settingsKit.vertical();
        field.setPaddingRelative(dp(24), dp(8), dp(24), dp(8));
        TextView label = settingsKit.text(title, 14f, settingsKit.p.text2, settingsKit.regular);
        if (input.getId() == View.NO_ID) input.setId(View.generateViewId());
        label.setLabelFor(input.getId());
        field.addView(label, matchWrap());
        field.addView(input, topMargin(matchWrap(), dp(8)));
        return field;
    }

    private String providerDescription(AiLyricsSettings.Provider provider) {
        if (provider == null) {
            return "";
        }
        if (KeylessTranslationProviders.BING_ID.equals(provider.id)) {
            return ui("setting.bing_translate_provider_desc");
        }
        if (KeylessTranslationProviders.GOOGLE_ID.equals(provider.id)) {
            return ui("setting.google_translate_provider_desc");
        }
        if ("deepl".equals(provider.id)) return provider.description;
        return ui("provider.desc." + provider.id);
    }

    private String backgroundModeLabel(String modeId) {
        String normalized = AiLyricsSettings.normalizeBackgroundMode(modeId);
        if (AiLyricsSettings.BACKGROUND_MODE_BLUR_GRADIENT.equals(normalized)) {
            return ui("background.mode.blur_gradient");
        }
        if (AiLyricsSettings.BACKGROUND_MODE_VIDEO.equals(normalized)) {
            return ui("background.mode.video");
        }
        if (AiLyricsSettings.BACKGROUND_MODE_SOLID.equals(normalized)) {
            return ui("background.mode.solid");
        }
        return ui("background.mode.gradient");
    }

    private String backgroundModeDescription(String modeId) {
        String normalized = AiLyricsSettings.normalizeBackgroundMode(modeId);
        if (AiLyricsSettings.BACKGROUND_MODE_BLUR_GRADIENT.equals(normalized)) {
            return ui("background.mode.blur_gradient_desc");
        }
        if (AiLyricsSettings.BACKGROUND_MODE_VIDEO.equals(normalized)) {
            return ui("background.mode.video_desc");
        }
        if (AiLyricsSettings.BACKGROUND_MODE_SOLID.equals(normalized)) {
            return ui("background.mode.solid_desc");
        }
        return ui("background.mode.gradient_desc");
    }

    private String currentBackgroundTrackKey() {
        if (currentLyricsKey != null && !currentLyricsKey.trim().isEmpty()) {
            return currentLyricsKey.trim();
        }
        return currentTrack == null || !currentTrack.hasUsableMetadata()
                ? ""
                : currentTrack.stableKey();
    }

    private AiLyricsSettings.BackgroundSettings effectiveBackgroundSettings(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null) {
            return null;
        }
        if (aiLyricsSettings == null) {
            return snapshot.background;
        }
        AiLyricsSettings.BackgroundSettings trackSettings = aiLyricsSettings.trackBackgroundSettings(currentBackgroundTrackKey());
        return trackSettings == null ? snapshot.background : trackSettings;
    }

    private AiLyricsSettings.BackgroundSettings editableTrackBackgroundSettings() {
        if (aiLyricsSettings == null) {
            return null;
        }
        return editableTrackBackgroundSettings(aiLyricsSettings.snapshot());
    }

    private AiLyricsSettings.BackgroundSettings editableTrackBackgroundSettings(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null) {
            return null;
        }
        AiLyricsSettings.BackgroundSettings trackSettings = aiLyricsSettings == null
                ? null
                : aiLyricsSettings.trackBackgroundSettings(currentBackgroundTrackKey());
        return trackSettings == null ? snapshot.background : trackSettings;
    }

    private boolean currentTrackHasBackgroundOverride() {
        return aiLyricsSettings != null
                && aiLyricsSettings.trackBackgroundSettings(currentBackgroundTrackKey()) != null;
    }

    private void saveCurrentTrackBackgroundSettings(AiLyricsSettings.BackgroundSettings settings, boolean rebuildModes) {
        if (aiLyricsSettings == null || settings == null) {
            return;
        }
        String trackKey = currentBackgroundTrackKey();
        if (trackKey.isEmpty()) {
            showSavedToast(ui("toast.current_track_missing"));
            return;
        }
        aiLyricsSettings.setTrackBackgroundSettings(trackKey, settings);
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        updateLyricsBackgroundSettingsUi(rebuildModes);
        applyBackgroundSettings(snapshot);
    }

    private void rebuildLanguageSettingsUi(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        updateUiLanguageSelect(snapshot.uiLang);
        updateOutputLanguageSelect(snapshot.outputLang);
        updatePronunciationNotationSelect(snapshot.pronunciationNotation);
        rebuildPreviewModeButtons(snapshot.previewItems);
        updateSourceLanguageSelect();
        populateSelectedLanguageRule(snapshot);
        updateLyricsRegenerateActions();
    }

    private void updateLyricsRegenerateActions() {
        boolean hasLyrics = currentTrack != null && currentBaseLyricsResult != null
                && !currentBaseLyricsResult.lines.isEmpty() && !lyricsLookupInFlight;
        boolean busy = aiLyricsGenerating || lyricsSupplementPronunciationLoading
                || lyricsSupplementTranslationLoading || lyricsSupplementFuriganaLoading;
        if (lyricsRegenerateButton != null) {
            lyricsRegenerateButton.setEnabled(hasLyrics && !busy && !lyricsCulturalAnnotationsLoading);
            lyricsRegenerateButton.setText(busy ? ui("status.ai_generating") : ui("lyrics.regenerate_supplements"));
            lyricsRegenerateButton.setAlpha(lyricsRegenerateButton.isEnabled() ? 1f : 0.5f);
            lyricsRegenerateButton.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        }
        if (culturalAnnotationRegenerateButton != null) {
            culturalAnnotationRegenerateButton.setVisibility(aiLyricsSettings != null
                    && aiLyricsSettings.snapshot().culturalAnnotationsEnabled ? View.VISIBLE : View.GONE);
            culturalAnnotationRegenerateButton.setEnabled(hasLyrics && !lyricsCulturalAnnotationsLoading && !busy);
            culturalAnnotationRegenerateButton.setText(lyricsCulturalAnnotationsLoading
                    ? ui("loading.cultural_annotations")
                    : ui("tmi.regenerate") + " · " + ui("loading.cultural_annotations"));
            culturalAnnotationRegenerateButton.setAlpha(culturalAnnotationRegenerateButton.isEnabled() ? 1f : 0.5f);
        }
    }

    private void updateUiLanguageSelect(String selectedLang) {
        if (uiLanguageSelectButton == null) {
            return;
        }
        uiLanguageSelectButton.setValue(nativeLanguageName(AppI18n.label(selectedLang)));
    }

    private void showSettingsUiLanguagePopup(View anchor) {
        if (anchor == null || aiLyricsSettings == null) {
            return;
        }
        showSettingsChoiceSheet(ui("setting.ui_language"), null, sheetOptions(uiLanguageChoices()),
                aiLyricsSettings.snapshot().uiLang, code -> {
            aiLyricsSettings.setUiLang(code);
            applyUiLanguageChange();
            AiLyricsSettings.Snapshot nextSnapshot = aiLyricsSettings.snapshot();
            if (AiLyricsSettings.OUTPUT_LANG_SAME_UI.equalsIgnoreCase(nextSnapshot.outputLang)) {
                translatedTrackTitle = "";
                translatedTrackArtist = "";
                updateTrackMetadataTextViews(currentTrack);
                requestMetadataTranslation(true);
                requestAiLyrics(true);
            }
        });
    }

    /** Language names read "own name · name in the app's language"; a sheet shows the second on its own line. */
    private List<SettingsKit.Option> sheetOptions(List<LanguageChoice> choices) {
        List<SettingsKit.Option> options = new ArrayList<>();
        for (LanguageChoice choice : choices) {
            int split = choice.label.indexOf(" · ");
            String name = split < 0 ? choice.label : choice.label.substring(0, split);
            String detail = split < 0 ? null : choice.label.substring(split + 3);
            options.add(new SettingsKit.Option(choice.code, name, name.equals(detail) ? null : detail).keywords(choice.keywords));
        }
        return options;
    }

    private void updateOutputLanguageSelect(String selectedLang) {
        if (outputLanguageSelectButton == null) {
            return;
        }
        outputLanguageSelectButton.setValue(nativeLanguageName(outputLanguageSelectLabel(selectedLang)));
    }

    private void showSettingsOutputLanguagePopup(View anchor) {
        if (anchor == null || aiLyricsSettings == null) {
            return;
        }
        showSettingsChoiceSheet(ui("setting.pronunciation_language"), ui("setting.pronunciation_language_desc"),
                sheetOptions(outputLanguageChoices()), aiLyricsSettings.snapshot().outputLang, code -> {
            aiLyricsSettings.setOutputLang(code);
            rebuildLanguageSettingsUi(aiLyricsSettings.snapshot());
            requestAiLyrics(false);
        });
    }

    private void updatePronunciationNotationSelect(String notation) {
        if (pronunciationNotationRow == null) {
            return;
        }
        String selected = AiLyricsSettings.normalizePronunciationNotation(notation);
        for (LanguageChoice choice : pronunciationNotationChoices()) {
            if (choice.code.equals(selected)) pronunciationNotationRow.setValue(choice.label);
        }
    }

    private List<LanguageChoice> pronunciationNotationChoices() {
        List<LanguageChoice> choices = new ArrayList<>();
        choices.add(new LanguageChoice(
                AiLyricsSettings.PRONUNCIATION_NOTATION_TRANSLATION,
                ui("pronunciation.notation.translation")
        ));
        choices.add(new LanguageChoice(
                AiLyricsSettings.PRONUNCIATION_NOTATION_LATIN,
                ui("pronunciation.notation.latin")
        ));
        choices.add(new LanguageChoice(
                AiLyricsSettings.PRONUNCIATION_NOTATION_IPA,
                ui("pronunciation.notation.ipa")
        ));
        return choices;
    }

    private List<LanguageChoice> outputLanguageChoices() {
        List<LanguageChoice> choices = new ArrayList<>();
        choices.add(new LanguageChoice(AiLyricsSettings.OUTPUT_LANG_SAME_UI, ui("label.same_as_ui_language")));
        addLanguages(choices, AiLyricsSettings.SUPPORTED_LANGUAGES);
        return choices;
    }

    private String outputLanguageSelectLabel(String selectedLang) {
        if (AiLyricsSettings.OUTPUT_LANG_SAME_UI.equalsIgnoreCase(selectedLang)) {
            return ui("label.same_as_ui_language");
        }
        return AiLyricsSettings.languageLabel(selectedLang);
    }

    private void rebuildPreviewModeButtons(int selectedItems) {
        if (previewItemChips.isEmpty()) {
            return;
        }
        int normalized = AiLyricsSettings.normalizePreviewItems(selectedItems);
        boolean previous = suppressSettingsEvents;
        suppressSettingsEvents = true;
        for (CheckBox chip : previewItemChips) {
            chip.setChecked(AiLyricsSettings.previewItemEnabled(normalized, (Integer) chip.getTag()));
        }
        suppressSettingsEvents = previous;
    }

    private void rebuildLyricsAlignmentButtons(String selectedAlignment) {
        if (lyricsAlignmentChoice != null) {
            lyricsAlignmentChoice.select(AiLyricsSettings.normalizeLyricsTextAlignment(selectedAlignment));
        }
    }

    private void rebuildKaraokeDisplayGranularityButtons(String selectedGranularity) {
        if (karaokeDisplayGranularityChoice != null) {
            karaokeDisplayGranularityChoice.select(AiLyricsSettings.normalizeKaraokeDisplayGranularity(selectedGranularity));
        }
    }

    private void rebuildVinylTonearmStyleButtons() {
        if (vinylTonearmStyleChoice == null || aiLyricsSettings == null) return;
        vinylTonearmStyleChoice.select(aiLyricsSettings.snapshot().vinyl.tonearmStyle);
    }

    private void rebuildVinylTonearmFinishButtons() {
        if (vinylTonearmFinishChoice == null || aiLyricsSettings == null) return;
        vinylTonearmFinishChoice.select(aiLyricsSettings.snapshot().vinyl.tonearmFinish);
    }

    private String vinylTonearmStyleLabel(String style) {
        if (AiLyricsSettings.VINYL_TONEARM_STYLE_STRAIGHT.equals(style)) {
            return ui("vinyl.settings.tonearm_style_straight");
        }
        if (AiLyricsSettings.VINYL_TONEARM_STYLE_J.equals(style)) {
            return ui("vinyl.settings.tonearm_style_j");
        }
        if (AiLyricsSettings.VINYL_TONEARM_STYLE_LINEAR.equals(style)) {
            return ui("vinyl.settings.tonearm_style_linear");
        }
        return ui("vinyl.settings.tonearm_style_s");
    }

    private String vinylTonearmFinishLabel(String finish) {
        if (AiLyricsSettings.VINYL_TONEARM_FINISH_SILVER.equals(finish)) {
            return ui("vinyl.settings.tonearm_finish_silver");
        }
        if (AiLyricsSettings.VINYL_TONEARM_FINISH_BLACK.equals(finish)) {
            return ui("vinyl.settings.tonearm_finish_black");
        }
        return ui("vinyl.settings.tonearm_finish_white");
    }

    private void rebuildPictureInPictureOrientationButtons(String selectedOrientation) {
        if (pipOrientationChoice != null) {
            pipOrientationChoice.select(AiLyricsSettings.normalizePipOrientation(selectedOrientation));
        }
    }

    private String pipOrientationLabel(String orientation) {
        String normalized = AiLyricsSettings.normalizePipOrientation(orientation);
        if (AiLyricsSettings.PIP_ORIENTATION_PORTRAIT.equals(normalized)) {
            return ui("pip.orientation.portrait");
        }
        if (AiLyricsSettings.PIP_ORIENTATION_SQUARE.equals(normalized)) {
            return ui("pip.orientation.square");
        }
        return ui("pip.orientation.landscape");
    }

    private void rebuildPipLyricsAlignmentButtons(String selectedAlignment) {
        if (pipLyricsAlignmentChoice != null) {
            pipLyricsAlignmentChoice.select(AiLyricsSettings.normalizeLyricsTextAlignment(selectedAlignment));
        }
    }

    private String lyricsAlignmentLabel(String alignment) {
        String normalized = AiLyricsSettings.normalizeLyricsTextAlignment(alignment);
        if (AiLyricsSettings.LYRICS_ALIGN_CENTER.equals(normalized)) {
            return ui("lyrics_alignment.center");
        }
        if (AiLyricsSettings.LYRICS_ALIGN_RIGHT.equals(normalized)) {
            return ui("lyrics_alignment.right");
        }
        return ui("lyrics_alignment.left");
    }

    private void rebuildBackgroundModeButtons(String selectedMode) {
        if (backgroundModeChoice != null) {
            backgroundModeChoice.select(AiLyricsSettings.normalizeBackgroundMode(selectedMode));
        }
    }

    private void updateBackgroundSettingsUi(AiLyricsSettings.Snapshot snapshot, boolean rebuildModes) {
        if (snapshot == null) {
            return;
        }
        AiLyricsSettings.BackgroundSettings background = snapshot.background;
        if (rebuildModes) {
            rebuildBackgroundModeButtons(background.mode);
        }
        suppressSettingsEvents = true;
        if (backgroundBrightnessSeekBar != null) {
            backgroundBrightnessSeekBar.setProgress(background.brightness);
        }
        if (backgroundBlurSeekBar != null) {
            backgroundBlurSeekBar.setProgress(background.blur);
        }
        if (backgroundVideoScaleSeekBar != null) {
            backgroundVideoScaleSeekBar.setProgress(background.videoScale - 100);
        }
        if (backgroundNoiseSwitch != null) {
            backgroundNoiseSwitch.setChecked(background.noise);
        }
        if (backgroundReduceMotionSwitch != null) {
            backgroundReduceMotionSwitch.setChecked(background.reduceMotion);
        }
        if (backgroundSolidColorValueView != null) {
            backgroundSolidColorValueView.setText(background.solidColor.toUpperCase(Locale.ROOT));
            if (backgroundSolidColorValueView.getParent() instanceof View) {
                ((View) backgroundSolidColorValueView.getParent()).setContentDescription(
                        ui("field.solid_color") + ", " + background.solidColor);
            }
        }
        if (backgroundSolidColorSwatch != null) {
            backgroundSolidColorSwatch.setBackground(solidSwatchDrawable(background.solidColor));
        }
        if (backgroundSolidModeVisual != null && settingsKit != null) {
            backgroundSolidModeVisual.setBackground(settingsKit.modeDrawable(SettingsKit.VISUAL_SOLID,
                    parseColor(background.solidColor, Color.rgb(30, 58, 138))));
        }
        suppressSettingsEvents = false;
        // Video and solid-colour details follow the background mode (see the conditional rows).
        refreshSettingsVisibility();
    }

    private void updateLyricsBackgroundSettingsUi(boolean rebuildModes) {
        if (aiLyricsSettings == null) {
            return;
        }
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        AiLyricsSettings.BackgroundSettings background = editableTrackBackgroundSettings(snapshot);
        if (background == null) {
            return;
        }
        boolean own = currentTrackHasBackgroundOverride();
        if (lyricsBackgroundDetails != null) lyricsBackgroundDetails.setVisibility(own ? View.VISIBLE : View.GONE);
        if (rebuildModes && lyricsBackgroundModeChoice != null) {
            lyricsBackgroundModeChoice.select(AiLyricsSettings.normalizeBackgroundMode(background.mode));
        }
        suppressSettingsEvents = true;
        if (lyricsTrackBackgroundOverrideSwitch != null) {
            lyricsTrackBackgroundOverrideSwitch.setChecked(own);
        }
        if (lyricsBackgroundBrightnessSeekBar != null) {
            lyricsBackgroundBrightnessSeekBar.setProgress(background.brightness);
        }
        if (lyricsBackgroundBlurSeekBar != null) {
            lyricsBackgroundBlurSeekBar.setProgress(background.blur);
        }
        if (lyricsBackgroundVideoScaleSeekBar != null) {
            lyricsBackgroundVideoScaleSeekBar.setProgress(background.videoScale - 100);
        }
        if (lyricsBackgroundNoiseSwitch != null) {
            lyricsBackgroundNoiseSwitch.setChecked(background.noise);
        }
        if (lyricsBackgroundReduceMotionSwitch != null) {
            lyricsBackgroundReduceMotionSwitch.setChecked(background.reduceMotion);
        }
        if (lyricsBackgroundSolidColorValueView != null) {
            lyricsBackgroundSolidColorValueView.setText(background.solidColor.toUpperCase(Locale.ROOT));
        }
        if (lyricsBackgroundSolidColorSwatch != null) {
            lyricsBackgroundSolidColorSwatch.setBackground(solidSwatchDrawable(background.solidColor));
        }
        suppressSettingsEvents = false;
        boolean videoMode = AiLyricsSettings.BACKGROUND_MODE_VIDEO.equals(background.mode);
        boolean solidMode = AiLyricsSettings.BACKGROUND_MODE_SOLID.equals(background.mode);
        setBackgroundOptionVisibility(lyricsBackgroundVideoScaleGroup, videoMode);
        setBackgroundOptionVisibility(lyricsBackgroundSolidColorGroup, solidMode);
    }

    private void setBackgroundOptionVisibility(View view, boolean visible) {
        if (view != null) {
            view.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    private void applyBackgroundSettings(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        AiLyricsSettings.BackgroundSettings settings = effectiveBackgroundSettings(snapshot);
        if (settings == null) {
            return;
        }
        if (backgroundView != null) {
            backgroundView.setBackgroundSettings(fallbackBackgroundSettings(settings));
        }
        if (pictureInPictureBackgroundView != null) {
            pictureInPictureBackgroundView.setBackgroundSettings(fallbackBackgroundSettings(settings));
        }
        if (youtubeBackgroundView != null) {
            youtubeBackgroundView.setBackgroundSettings(settings);
            youtubeBackgroundView.setVideoAspect(aiLyricsSettings.videoAspect());
        }
        applyMobileAppearance();
        syncYouTubeBackgroundState();
    }

    private AiLyricsSettings.BackgroundSettings fallbackBackgroundSettings(AiLyricsSettings.BackgroundSettings settings) {
        if (settings == null || aiLyricsSettings == null) return settings;
        AiLyricsSettings.BackgroundSettings shown = settings;
        if (AiLyricsSettings.BACKGROUND_MODE_VIDEO.equals(settings.mode)) {
            shown = new AiLyricsSettings.BackgroundSettings(aiLyricsSettings.videoFallback(), settings.brightness,
                    settings.blur, settings.noise, settings.reduceMotion, settings.solidColor, settings.videoScale);
        }
        return AiLyricsSettings.withArtworkFixed(shown, aiLyricsSettings.backgroundArtworkFixed());
    }

    private void applyMobileAppearance() {
        if (aiLyricsSettings == null) return;
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (lyricsBackgroundShade != null) {
            // Video dimming belongs to the background layer, never the foreground content.
            lyricsBackgroundShade.setBackgroundColor(isVideoBackgroundMode() ? Color.TRANSPARENT : Color.argb(54, 6, 7, 12));
        }
        if (lyricsView != null) {
            lyricsView.setOriginalVisible(!landscape || aiLyricsSettings.landscapeShowOriginal());
            lyricsView.setEmptyNoticeVisible(aiLyricsSettings.showLyricsNotFound());
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setOriginalVisible(aiLyricsSettings.landscapeShowOriginal());
            landscapeLyricsView.setEmptyNoticeVisible(aiLyricsSettings.showLyricsNotFound());
        }
        if (pictureInPictureLyricsView != null) pictureInPictureLyricsView.setEmptyNoticeVisible(aiLyricsSettings.showLyricsNotFound());
        if (landscape && artworkView != null) artworkView.setVisibility(aiLyricsSettings.landscapeShowArtwork() ? View.VISIBLE : View.GONE);
        if (landscape && lyricsArtworkView != null) lyricsArtworkView.setVisibility(aiLyricsSettings.landscapeShowArtwork() ? View.VISIBLE : View.GONE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && getWindow() != null) {
            WindowManager.LayoutParams attributes = getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode = landscape && aiLyricsSettings.videoEdgeToEdge()
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            getWindow().setAttributes(attributes);
        }
        if (rootView != null) rootView.requestApplyInsets();
    }

    @SuppressWarnings("deprecation")
    private void applyAppearanceInsets(WindowInsets insets) {
        if (aiLyricsSettings == null || isPictureInPictureUiActive()) return;
        if (getResources().getConfiguration().orientation != Configuration.ORIENTATION_LANDSCAPE) {
            // Upright, the video fills the screen whatever the landscape setting kept clear.
            insetVideoBackground(0, 0, 0, 0);
            // The buttons at the top must stay below a tall status bar, which takes the touches on it.
            if (mainPage != null && !IvLyricsBridge.isEmbedded(this)) {
                int statusBar = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                        ? insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()).top
                        : insets.getSystemWindowInsetTop();
                mainPage.setPadding(dp(24), Math.max(dp(20), statusBar - dp(8)), dp(24), dp(26));
            }
            return;
        }
        int left, right, top, bottom;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.graphics.Insets safe = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            left = safe.left; right = safe.right; top = safe.top; bottom = safe.bottom;
        } else {
            left = insets.getSystemWindowInsetLeft(); right = insets.getSystemWindowInsetRight();
            top = insets.getSystemWindowInsetTop(); bottom = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && insets.getDisplayCutout() != null) {
                left = Math.max(left, insets.getDisplayCutout().getSafeInsetLeft());
                right = Math.max(right, insets.getDisplayCutout().getSafeInsetRight());
            }
        }
        if (mainPage != null) mainPage.setPadding(dp(22) + left, dp(16) + top, dp(22) + right, dp(16) + bottom);
        if (lyricsPage != null) lyricsPage.setPadding(left, 0, right, bottom);
        // The settings shell owns its system/cutout/IME insets. Padding its outer
        // panel too subtracts the cutout twice and can collapse narrow form fields.
        boolean edges = aiLyricsSettings.videoEdgeToEdge();
        insetVideoBackground(edges ? 0 : left, edges ? 0 : top, edges ? 0 : right, edges ? 0 : bottom);
    }

    /**
     * Without edge-to-edge a landscape video stays clear of the bars and the cutout. The view
     * keeps filling the screen and insets the video inside itself, so what the video leaves
     * uncovered is the view's black, not the artwork behind it.
     */
    private void insetVideoBackground(int left, int top, int right, int bottom) {
        if (youtubeBackgroundView != null && !youtubeBackgroundAttachedToPictureInPicture) {
            youtubeBackgroundView.setVideoInsets(left, top, right, bottom);
        }
    }

    private boolean isVideoBackgroundMode() {
        if (aiLyricsSettings == null) {
            return false;
        }
        AiLyricsSettings.BackgroundSettings settings = effectiveBackgroundSettings(aiLyricsSettings.snapshot());
        return settings != null && AiLyricsSettings.BACKGROUND_MODE_VIDEO.equals(settings.mode);
    }

    private void syncYouTubeBackgroundState() {
        if (youtubeBackgroundView == null) {
            return;
        }
        boolean videoMode = isVideoBackgroundMode();
        syncPictureInPictureBackgroundLayer(videoMode);
        youtubeBackgroundView.setVideoBackgroundEnabled(videoMode);
        if (!videoMode) {
            return;
        }
        if (currentYouTubeBackgroundInfo != null) {
            youtubeBackgroundView.loadVideo(currentYouTubeBackgroundInfo);
        } else {
            requestYouTubeBackgroundIfNeeded();
        }
        updateYouTubeBackgroundPlaybackState();
    }

    private void syncPictureInPictureBackgroundLayer(boolean videoMode) {
        if (youtubeBackgroundView == null) {
            return;
        }
        if (videoMode && aiLyricsSettings != null) {
            AiLyricsSettings.BackgroundSettings settings = effectiveBackgroundSettings(aiLyricsSettings.snapshot());
            if (settings != null) {
                youtubeBackgroundView.setBackgroundSettings(settings);
            }
        }
        if (isPictureInPictureUiActive() && videoMode) {
            attachYouTubeBackgroundToPictureInPicture();
        } else {
            attachYouTubeBackgroundToRoot();
        }
    }

    private void attachYouTubeBackgroundToPictureInPicture() {
        if (youtubeBackgroundView == null || pictureInPictureStage == null || youtubeBackgroundAttachedToPictureInPicture) {
            return;
        }
        detachFromParent(youtubeBackgroundView);
        youtubeBackgroundView.setVideoInsets(0, 0, 0, 0);
        pictureInPictureStage.addView(youtubeBackgroundView, Math.min(1, pictureInPictureStage.getChildCount()), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        youtubeBackgroundAttachedToPictureInPicture = true;
    }

    private void attachYouTubeBackgroundToRoot() {
        if (youtubeBackgroundView == null || rootView == null) {
            return;
        }
        if (!youtubeBackgroundAttachedToPictureInPicture && youtubeBackgroundView.getParent() == rootView) {
            return;
        }
        detachFromParent(youtubeBackgroundView);
        int insertIndex = 1;
        if (backgroundView != null) {
            int backgroundIndex = rootView.indexOfChild(backgroundView);
            if (backgroundIndex >= 0) {
                insertIndex = backgroundIndex + 1;
            }
        }
        rootView.addView(youtubeBackgroundView, Math.min(insertIndex, rootView.getChildCount()), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        youtubeBackgroundAttachedToPictureInPicture = false;
        // Back from picture-in-picture, the video takes the window's insets again.
        rootView.requestApplyInsets();
    }

    protected void showVideoSelectionDialog() {
        if (currentTrack == null || !currentTrack.hasUsableMetadata() || youtubeBackgroundRepository == null) {
            showSavedToast(ui("toast.current_track_missing"));
            return;
        }
        TrackSnapshot track = currentTrack;
        String trackKey = track.stableKey();
        String isrc = nonEmpty(currentResolvedIsrc, nonEmpty(currentBaseLyricsResult == null ? "" : currentBaseLyricsResult.isrc, track.isrc));
        List<SettingsKit.Option> options = new ArrayList<>();
        options.add(new SettingsKit.Option("auto", ui("label.auto")));
        options.add(new SettingsKit.Option("url", ui("video.url")));
        options.add(new SettingsKit.Option("community", ui("video.community")));
        SettingsSheet sheet = new SettingsSheet(this, trackPanelKit, ui("video.choose"), null);
        sheet.setChoices(options, null, choice -> {
            if (!isCurrentVideoSelectionTrack(trackKey)) return;
            if ("auto".equals(choice)) {
                applySelectedVideo(trackKey, null);
            } else if ("url".equals(choice)) {
                showVideoUrlSheet(track, trackKey, isrc);
            } else {
                youtubeBackgroundRepository.loadCommunityVideos(isrc, track, (videos, error) -> {
                    if (!isCurrentVideoSelectionTrack(trackKey)) return;
                    if (error != null || videos.isEmpty()) {
                        showSavedToast(ui(error == null ? "video.empty" : "video.failed"));
                        return;
                    }
                    List<SettingsKit.Option> titles = new ArrayList<>();
                    for (int index = 0; index < videos.size(); index++) {
                        var video = videos.get(index);
                        titles.add(new SettingsKit.Option(String.valueOf(index), nonEmpty(video.youtubeTitle, video.youtubeVideoId)));
                    }
                    SettingsSheet community = new SettingsSheet(this, trackPanelKit, ui("video.community"), null);
                    community.setChoices(titles, null, index -> applySelectedVideo(trackKey, videos.get(Integer.parseInt(index))));
                    community.show();
                });
            }
        });
        sheet.show();
    }

    private void showVideoUrlSheet(TrackSnapshot track, String trackKey, String isrc) {
        SettingsKit kit = trackPanelKit;
        SettingsSheet editor = new SettingsSheet(this, kit, ui("video.url"), null);
        EditText input = kit.field("https://www.youtube.com/watch?v=...", false, false);
        input.setTextDirection(View.TEXT_DIRECTION_LTR);
        input.setContentDescription(ui("video.url"));
        YouTubeBackgroundRepository.VideoInfo selected = youtubeBackgroundRepository.selectedVideo(trackKey);
        if (selected != null) input.setText("https://www.youtube.com/watch?v=" + selected.youtubeVideoId);
        LinearLayout form = kit.vertical();
        form.setPaddingRelative(dp(20), dp(4), dp(20), dp(8));
        form.addView(input, matchWrap());
        editor.body().addView(form, matchWrap());
        editor.setActions(ui("button.cancel"), ui("button.ok"), false, () -> {
            String id = YouTubeVideoSelection.extractId(textOf(input));
            if (id.isEmpty()) {
                input.setError(ui("video.invalid"));
                return;
            }
            applySelectedVideo(trackKey, new YouTubeBackgroundRepository.VideoInfo(
                    isrc, track.trackId, id, id, false, 0d, false, ""));
            editor.dismiss();
        });
        editor.show();
    }

    private boolean isCurrentVideoSelectionTrack(String trackKey) {
        return !isFinishing() && !isDestroyed() && currentTrack != null && trackKey.equals(currentTrack.stableKey());
    }

    private void applySelectedVideo(String trackKey, YouTubeBackgroundRepository.VideoInfo info) {
        if (!isCurrentVideoSelectionTrack(trackKey)) return;
        youtubeBackgroundRepository.selectVideo(trackKey, info);
        if (info == null) {
            String isrc = nonEmpty(currentResolvedIsrc, nonEmpty(currentBaseLyricsResult == null ? "" : currentBaseLyricsResult.isrc, currentTrack.isrc));
            youtubeBackgroundRepository.clearCacheForIsrc(isrc);
        }
        resetYouTubeBackgroundForTrack();
        syncYouTubeBackgroundState();
        showSavedToast(ui("toast.settings_saved"));
    }

    private void requestYouTubeBackgroundIfNeeded() {
        if (!isVideoBackgroundMode()
                || youtubeBackgroundRepository == null
                || currentTrack == null
                || !currentTrack.hasUsableMetadata()
                || currentTrack.isSpotifyDjSegment()) {
            return;
        }
        LyricsResult lyricsResult = currentBaseLyricsResult == null ? LyricsResult.empty("") : currentBaseLyricsResult;
        String isrc = nonEmpty(lyricsResult.isrc, nonEmpty(currentResolvedIsrc, currentTrack.isrc));
        if (isrc.isEmpty() && youtubeBackgroundRepository.selectedVideo(currentTrack.stableKey()) == null) {
            appendLog("youtube background: waiting for ISRC");
            return;
        }
        String trackId = nonEmpty(lyricsResult.spotifyTrackId, nonEmpty(currentResolvedSpotifyTrackId, currentTrack.trackId));
        String requestPrefix = "track:" + currentTrack.stableKey() + ":isrc:" + isrc + "#";
        if (currentYouTubeBackgroundRequestKey.startsWith(requestPrefix)
                && (currentYouTubeBackgroundLoading || currentYouTubeBackgroundInfo != null)) {
            return;
        }
        String requestKey = requestPrefix + (++youtubeBackgroundRequestGeneration);
        currentYouTubeBackgroundRequestKey = requestKey;
        currentYouTubeBackgroundLoading = true;
        youtubeBackgroundRepository.load(requestKey, currentTrack, youtubeMetadataResult(lyricsResult, isrc, trackId), this);
    }

    private LyricsResult youtubeMetadataResult(LyricsResult source, String isrc, String spotifyTrackId) {
        LyricsResult safeSource = source == null ? LyricsResult.empty("") : source;
        String normalizedIsrc = TrackSnapshot.normalizeIsrc(isrc);
        String safeSpotifyTrackId = spotifyTrackId == null ? "" : spotifyTrackId.trim();
        if (normalizedIsrc.equals(safeSource.isrc)
                && safeSpotifyTrackId.equals(safeSource.spotifyTrackId)) {
            return safeSource;
        }
        return safeSource.withMetadata(normalizedIsrc, safeSpotifyTrackId);
    }

    private boolean isCurrentYouTubeBackgroundRequest(String requestKey) {
        return requestKey != null && requestKey.equals(currentYouTubeBackgroundRequestKey);
    }

    private void resetYouTubeBackgroundForTrack() {
        currentYouTubeBackgroundInfo = null;
        currentYouTubeBackgroundLoading = false;
        currentYouTubeBackgroundRequestKey = "";
        if (youtubeBackgroundView != null) {
            youtubeBackgroundView.clearVideo();
            youtubeBackgroundView.setVideoBackgroundEnabled(isVideoBackgroundMode());
        }
    }

    private void updateYouTubeBackgroundPlaybackState() {
        if (youtubeBackgroundView == null
                || !isVideoBackgroundMode()
                || currentTrack == null
                || !currentTrack.hasUsableMetadata()) {
            return;
        }
        long position = currentPlaybackPosition(currentTrack);
        youtubeBackgroundView.setPlaybackState(
                position,
                currentTrack.playing,
                firstLyricTimeMs(currentBaseLyricsResult),
                currentGlobalSyncOffsetMs + currentTrackSyncOffsetMs + currentBluetoothLyricsOffsetMs + currentVideoSyncOffsetMs
        );
    }

    private long firstLyricTimeMs(LyricsResult result) {
        if (result == null || result.lines == null || result.lines.isEmpty()) {
            return 0L;
        }
        long best = Long.MAX_VALUE;
        for (LyricsLine line : result.lines) {
            if (line == null) {
                continue;
            }
            if (line.vocalParts != null && !line.vocalParts.isEmpty()) {
                for (LyricsLine.VocalPart part : line.vocalParts) {
                    if (part != null && part.startTimeMs >= 0L) {
                        best = Math.min(best, part.startTimeMs);
                    }
                }
            } else if (line.isTimed()) {
                best = Math.min(best, line.startTimeMs);
            }
        }
        return best == Long.MAX_VALUE ? 0L : best;
    }

    private void destroyYouTubeBackgroundView() {
        if (youtubeBackgroundView != null) {
            youtubeBackgroundView.destroy();
            youtubeBackgroundView = null;
        }
    }

    private void applyTypographySettings(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        AiLyricsSettings.TypographySettings typography = snapshot.typography;
        boolean landscape = isLandscapeLayout();
        applyTypographyToTextView(titleView, typography, AiLyricsSettings.TYPO_MAIN_TITLE, landscape ? 23f : 28f);
        applyTypographyToTextView(artistView, typography, AiLyricsSettings.TYPO_MAIN_ARTIST, landscape ? 15f : 18f);
        applyTypographyToTextView(lyricsTitleView, typography, AiLyricsSettings.TYPO_LYRICS_HEADER_TITLE, 19f);
        applyTypographyToTextView(lyricsArtistView, typography, AiLyricsSettings.TYPO_LYRICS_HEADER_ARTIST, 14f);
        if (lyricPreviewView != null) {
            lyricPreviewView.setTypographySettings(typography);
        }
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.setCustomization(snapshot.vinyl, typography);
            vinylPlayerModeView.setCulturalAnnotationStyle(
                    snapshot.culturalAnnotationsEnabled,
                    snapshot.culturalAnnotationsVinylFontFamily,
                    snapshot.culturalAnnotationsVinylFontSize,
                    snapshot.culturalAnnotationsVinylFontWeight,
                    snapshot.culturalAnnotationsVinylOpacity
            );
        }
        if (lyricsView != null) {
            lyricsView.setTypographySettings(typography);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setTypographySettings(typography);
        }
        if (pictureInPictureTitleView != null) {
            applyTypographyToTextView(pictureInPictureTitleView, typography, AiLyricsSettings.TYPO_LYRICS_HEADER_TITLE, 13f);
        }
        if (pictureInPictureArtistView != null) {
            applyTypographyToTextView(pictureInPictureArtistView, typography, AiLyricsSettings.TYPO_LYRICS_HEADER_ARTIST, 10f);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setTypographySettings(typography);
            pictureInPictureLyricsView.setTypographySizeMultiplier(snapshot.pipLyricsSizePercent / 100f);
        }
    }

    private void applyVinylSettings(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null || vinylPlayerModeView == null) {
            return;
        }
        vinylPlayerModeView.setCustomization(snapshot.vinyl, snapshot.typography);
        vinylPlayerModeView.setCulturalAnnotationStyle(
                snapshot.culturalAnnotationsEnabled,
                snapshot.culturalAnnotationsVinylFontFamily,
                snapshot.culturalAnnotationsVinylFontSize,
                snapshot.culturalAnnotationsVinylFontWeight,
                snapshot.culturalAnnotationsVinylOpacity
        );
    }

    private void applyLyricsTextAlignmentSetting(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        if (lyricPreviewView != null) {
            lyricPreviewView.setLyricTextAlignment(snapshot.lyricsTextAlignment);
        }
        if (lyricsView != null) {
            lyricsView.setLyricTextAlignment(snapshot.lyricsTextAlignment);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setLyricTextAlignment(snapshot.lyricsTextAlignment);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setLyricTextAlignment(snapshot.pipLyricsTextAlignment);
        }
    }

    private void applySpeakerColorSettings(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        AiLyricsSettings.SpeakerColorSettings speakerColors = snapshot.speakerColors;
        if (lyricsView != null) {
            lyricsView.setSpeakerColorSettings(speakerColors);
            lyricsView.setUseCreatorSpeakerColors(snapshot.useSyncCreatorSpeakerColors);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setSpeakerColorSettings(speakerColors);
            landscapeLyricsView.setUseCreatorSpeakerColors(snapshot.useSyncCreatorSpeakerColors);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setSpeakerColorSettings(speakerColors);
            pictureInPictureLyricsView.setUseCreatorSpeakerColors(snapshot.useSyncCreatorSpeakerColors);
        }
    }

    private void configureLyricsViewFromSettings(LyricsView view, float verticalCenterBias, boolean seekable) {
        if (view == null || aiLyricsSettings == null) {
            return;
        }
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        view.setVerticalCenterBias(verticalCenterBias);
        view.setAutoInstrumentalBreakEnabled(snapshot.autoInstrumentalBreakEnabled);
        view.setInterludeLabelsEnabled(snapshot.interludeLabelsEnabled);
        view.setSyncedLyricsKaraokeAnimationEnabled(snapshot.syncedLyricsKaraokeAnimationEnabled);
        view.setKaraokeBounceEffectEnabled(snapshot.karaokeBounceEffectEnabled);
        view.setKaraokeExpressiveMotion(aiLyricsSettings != null && aiLyricsSettings.karaokeExpressiveMotionEnabled());
        view.setKaraokeDisplayGranularity(snapshot.karaokeDisplayGranularity);
        view.setJapaneseFuriganaEnabled(snapshot.japaneseFuriganaEnabled);
        view.setTypographySettings(snapshot.typography);
        view.setTypographySizeMultiplier(1f);
        view.setLyricTextAlignment(snapshot.lyricsTextAlignment);
        view.setSpeakerColorSettings(snapshot.speakerColors);
        view.setUseCreatorSpeakerColors(snapshot.useSyncCreatorSpeakerColors);
        view.setOnSeekListener(seekable ? this::seekToPosition : null);
    }

    private void configurePictureInPictureLyricsViewFromSettings(LyricsView view, float verticalCenterBias) {
        configureLyricsViewFromSettings(view, verticalCenterBias, false);
        if (view != null && aiLyricsSettings != null) {
            AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
            view.setTypographySizeMultiplier(snapshot.pipLyricsSizePercent / 100f);
            view.setLyricTextAlignment(snapshot.pipLyricsTextAlignment);
        }
    }

    private void applyTypographyToTextView(
            TextView view,
            AiLyricsSettings.TypographySettings typography,
            String slotId,
            float baseSizeSp
    ) {
        if (view == null) {
            return;
        }
        AiLyricsSettings.TypographyStyle style = typography == null
                ? AiLyricsSettings.TypographySettings.defaults().style(slotId)
                : typography.style(slotId);
        view.setTextSize(Math.max(8f, baseSizeSp * style.scale()));
        view.setTypeface(AppFonts.byWeight(this, style.weight));
        view.invalidate();
    }

    private void applyKeepScreenOnSetting(AiLyricsSettings.Snapshot snapshot) {
        Window window = getWindow();
        if (window == null) {
            return;
        }
        // Motion lyrics keeps the screen on while it shows: nobody touches it while a song plays.
        if ((snapshot != null && snapshot.keepScreenOn) || motionModeVisible) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void addLyricsPopupTabButton(String tabId, String text) {
        if (lyricsPopupTabButtonsContainer == null) {
            return;
        }
        SettingsKit kit = trackPanelKit;
        Button button = kit.button(text, SettingsKit.BUTTON_NORMAL, null);
        button.setMaxWidth(dp(220));
        makeRemoteFocusable(button);
        button.setTag(tabId);
        button.setOnClickListener(view -> {
            if (lyricsLanguageSettingsPanel != null) SettingsMotion.layoutChange(lyricsLanguageSettingsPanel);
            switchLyricsPopupTab(tabId);
        });
        LinearLayout.LayoutParams params = SettingsKit.wrap();
        if (lyricsPopupTabButtonsContainer.getChildCount() > 0) {
            params.setMarginStart(dp(6));
        }
        lyricsPopupTabButtonsContainer.addView(button, params);
    }

    private void switchLyricsPopupTab(String tabId) {
        activeLyricsPopupTab = normalizeLyricsPopupTab(tabId);
        if (lyricsLanguageSettingsContent != null) {
            lyricsLanguageSettingsContent.setVisibility(
                    LYRICS_POPUP_TAB_LANGUAGE.equals(activeLyricsPopupTab) ? View.VISIBLE : View.GONE
            );
        }
        if (lyricsSyncSettingsContent != null) {
            lyricsSyncSettingsContent.setVisibility(
                    LYRICS_POPUP_TAB_SYNC.equals(activeLyricsPopupTab) ? View.VISIBLE : View.GONE
            );
        }
        if (videoSyncSettingsContent != null) {
            videoSyncSettingsContent.setVisibility(
                    LYRICS_POPUP_TAB_VIDEO.equals(activeLyricsPopupTab) ? View.VISIBLE : View.GONE
            );
        }
        if (lyricsBackgroundSettingsContent != null) {
            lyricsBackgroundSettingsContent.setVisibility(
                    LYRICS_POPUP_TAB_BACKGROUND.equals(activeLyricsPopupTab) ? View.VISIBLE : View.GONE
            );
            if (LYRICS_POPUP_TAB_BACKGROUND.equals(activeLyricsPopupTab)) {
                updateLyricsBackgroundSettingsUi(true);
            }
        }
        if (lyricsManualSearchContent != null) {
            lyricsManualSearchContent.setVisibility(
                    LYRICS_POPUP_TAB_LRCLIB.equals(activeLyricsPopupTab) ? View.VISIBLE : View.GONE
            );
            if (LYRICS_POPUP_TAB_LRCLIB.equals(activeLyricsPopupTab)) {
                populateManualLrclibSearchDefaults(false);
            }
        }
        updateLyricsPopupTabButtons();
        scrollSelectedTabIntoView(lyricsPopupTabButtonsContainer);
        updateLyricsSyncSettingsUi();
        updateVideoSyncSettingsUi();
        resizeLyricsMetaMenuPopupForActiveTab(true);
    }

    private void scrollSelectedTabIntoView(LinearLayout buttons) {
        if (buttons == null || !(buttons.getParent() instanceof HorizontalScrollView)) return;
        HorizontalScrollView scroll = (HorizontalScrollView) buttons.getParent();
        scroll.post(() -> {
            for (int index = 0; index < buttons.getChildCount(); index++) {
                View button = buttons.getChildAt(index);
                if (button.isSelected()) {
                    scroll.scrollTo(Math.max(0, button.getLeft() - (scroll.getWidth() - button.getWidth()) / 2), 0);
                    break;
                }
            }
        });
    }

    private void updateLyricsPopupTabButtons() {
        if (lyricsPopupTabButtonsContainer == null) return;
        SettingsKit kit = trackPanelKit;
        for (int index = 0; index < lyricsPopupTabButtonsContainer.getChildCount(); index++) {
            TextView button = (TextView) lyricsPopupTabButtonsContainer.getChildAt(index);
            boolean selected = activeLyricsPopupTab.equals(button.getTag());
            button.setSelected(selected);
            button.setTextColor(selected ? kit.p.inkText : kit.p.text2);
            button.setBackground(kit.pressable(kit.rect(selected ? kit.p.ink : kit.p.surface, 14f), 14f));
        }
    }

    private String normalizeLyricsPopupTab(String tabId) {
        if (LYRICS_POPUP_TAB_SYNC.equals(tabId)) {
            return LYRICS_POPUP_TAB_SYNC;
        }
        if (LYRICS_POPUP_TAB_VIDEO.equals(tabId)) {
            return LYRICS_POPUP_TAB_VIDEO;
        }
        if (LYRICS_POPUP_TAB_BACKGROUND.equals(tabId)) {
            return LYRICS_POPUP_TAB_BACKGROUND;
        }
        if (LYRICS_POPUP_TAB_LRCLIB.equals(tabId)) {
            return LYRICS_POPUP_TAB_LRCLIB;
        }
        return LYRICS_POPUP_TAB_LANGUAGE;
    }

    private void updateLyricsSyncSettingsUi() {
        if (globalSyncOffsetValueView != null) {
            showOffset(globalSyncOffsetValueView, formatSignedMs(currentGlobalSyncOffsetMs), currentGlobalSyncOffsetMs != 0);
        }
        if (globalSyncOffsetDescriptionView != null) {
            globalSyncOffsetDescriptionView.setText(ui("lyrics.global_sync.help"));
        }
        if (lyricsSyncOffsetValueView != null) {
            showOffset(lyricsSyncOffsetValueView, formatSignedMs(currentTrackSyncOffsetMs), currentTrackSyncOffsetMs != 0);
        }
        if (lyricsSyncOffsetDescriptionView != null) {
            String trackText = currentTrack == null || !currentTrack.hasUsableMetadata()
                    ? ui("lyrics.sync.no_track")
                    : uiFormat("lyrics.sync.track_scope", currentTrack.title);
            lyricsSyncOffsetDescriptionView.setText(trackText
                    + "\n" + ui("lyrics.sync.help"));
        }
        if (bluetoothSyncOffsetValueView != null) {
            boolean device = !currentBluetoothAudioDeviceKey.isEmpty();
            showOffset(bluetoothSyncOffsetValueView, device ? formatSignedMs(currentBluetoothLyricsOffsetMs) : "–",
                    device && currentBluetoothLyricsOffsetMs != 0);
        }
        if (bluetoothSyncOffsetDescriptionView != null) {
            String deviceText = currentBluetoothAudioDeviceKey.isEmpty()
                    ? ui("lyrics.bluetooth_sync.no_device")
                    : uiFormat("lyrics.bluetooth_sync.device_scope", currentBluetoothAudioDeviceName);
            bluetoothSyncOffsetDescriptionView.setText(deviceText
                    + "\n" + ui("lyrics.bluetooth_sync.help"));
        }
    }

    private void updateVideoSyncSettingsUi() {
        if (videoTimingShareButton != null) {
            videoTimingShareButton.setEnabled(!videoTimingShareInFlight
                    && currentTrack != null && currentTrack.hasUsableMetadata());
            videoTimingShareButton.setAlpha(videoTimingShareButton.isEnabled() ? 1f : 0.5f);
        }
        if (videoSyncOffsetValueView != null) {
            showOffset(videoSyncOffsetValueView, formatSignedMs(currentVideoSyncOffsetMs), currentVideoSyncOffsetMs != 0);
        }
        if (videoSyncOffsetDescriptionView != null) {
            String trackText = currentTrack == null || !currentTrack.hasUsableMetadata()
                    ? ui("lyrics.video_sync.no_track")
                    : uiFormat("lyrics.video_sync.track_scope", currentTrack.title);
            videoSyncOffsetDescriptionView.setText(trackText
                    + "\n" + ui("lyrics.video_sync.help"));
        }
    }

    private VideoTimingSubmission captureCurrentVideoTiming() {
        if (!isVideoBackgroundMode() || youtubeBackgroundView == null || currentBaseLyricsResult == null
                || !isCurrentVideoSelectionTrack(currentLyricsKey)) return null;
        YouTubeBackgroundRepository.VideoInfo applied = youtubeBackgroundView.appliedVideoInfo();
        if (applied == null || applied != currentYouTubeBackgroundInfo) return null;
        long firstLyricMs = currentVideoFirstLyricTimeMs();
        if (firstLyricMs < 0L) return null;
        String isrc = nonEmpty(currentBaseLyricsResult.isrc, nonEmpty(currentResolvedIsrc, currentTrack.isrc));
        String trackId = nonEmpty(currentBaseLyricsResult.spotifyTrackId,
                nonEmpty(currentResolvedSpotifyTrackId, currentTrack.trackId));
        return VideoTimingSubmission.capture(currentTrack, isrc, trackId, applied,
                firstLyricMs, currentVideoSyncOffsetMs);
    }

    private long currentVideoFirstLyricTimeMs() {
        if (currentBaseLyricsResult == null) return -1L;
        for (LyricsLine line : currentBaseLyricsResult.lines) {
            if (line != null && (line.isTimed() || (line.vocalParts != null && !line.vocalParts.isEmpty()))) {
                return firstLyricTimeMs(currentBaseLyricsResult);
            }
        }
        return -1L;
    }

    private void materializeEditedVideoTiming(String trackKey) {
        YouTubeBackgroundRepository.VideoInfo applied = currentYouTubeBackgroundInfo;
        if (!isCurrentVideoSelectionTrack(trackKey) || applied == null || !applied.autoGenerated
                || youtubeBackgroundRepository == null || youtubeBackgroundView == null) return;
        YouTubeBackgroundRepository.VideoInfo manual = applied.withManualTiming(currentVideoFirstLyricTimeMs());
        if (manual == null) return;
        youtubeBackgroundRepository.selectVideo(trackKey, manual);
        currentYouTubeBackgroundInfo = manual;
        youtubeBackgroundView.loadVideo(manual);
    }

    private void shareCurrentVideoTiming() {
        if (videoTimingShareInFlight || creatorPrivacyRepository == null) return;
        final VideoTimingSubmission submission = captureCurrentVideoTiming();
        if (submission == null) {
            showSavedToast(ui("video.cannot_share_timing"));
            return;
        }
        if (!creatorPrivacyRepository.hasAuthenticatedSession()) {
            showSavedToast(ui("creator_privacy.login_required"));
            dismissLyricsMetaMenuPopup();
            showSettingsPanel(true);
            switchSettingsTab(SETTINGS_TAB_SYSTEM);
            return; // Authentication never resumes a share automatically: click Share again afterward.
        }
        final String language = currentUiLanguageTag();
        videoTimingShareInFlight = true;
        updateVideoSyncSettingsUi();
        creatorPrivacyExecutor.execute(() -> {
            String message;
            try {
                creatorPrivacyRepository.shareVideoTiming(submission, language);
                message = "video.timing_shared";
            } catch (Exception error) {
                message = error instanceof CreatorPrivacyRepository.AuthenticationException
                        ? "creator_privacy.login_required" : "video.share_timing_failed";
            }
            final String result = message;
            handler.post(() -> {
                videoTimingShareInFlight = false;
                if (isFinishing() || isDestroyed()) return;
                updateVideoSyncSettingsUi();
                showSavedToast(ui(result));
            });
        });
    }

    private void populateManualLrclibSearchDefaults(boolean overwrite) {
        if (currentTrack == null || !currentTrack.hasUsableMetadata()) {
            return;
        }
        if (lyricsManualSearchTitleInput != null && (overwrite || textOf(lyricsManualSearchTitleInput).isEmpty())) {
            lyricsManualSearchTitleInput.setText(currentTrack.title);
        }
        if (lyricsManualSearchArtistInput != null && (overwrite || textOf(lyricsManualSearchArtistInput).isEmpty())) {
            lyricsManualSearchArtistInput.setText(currentTrack.artist);
        }
    }

    private void resetManualLrclibSearchForTrack(TrackSnapshot snapshot) {
        manualLrclibSearchInFlight = false;
        if (lyricsManualSearchResultsContainer != null) {
            lyricsManualSearchResultsContainer.removeAllViews();
        }
        if (snapshot != null && snapshot.hasUsableMetadata()) {
            if (lyricsManualSearchTitleInput != null) {
                lyricsManualSearchTitleInput.setText(snapshot.title);
            }
            if (lyricsManualSearchArtistInput != null) {
                lyricsManualSearchArtistInput.setText(snapshot.artist);
            }
        } else {
            if (lyricsManualSearchTitleInput != null) {
                lyricsManualSearchTitleInput.setText("");
            }
            if (lyricsManualSearchArtistInput != null) {
                lyricsManualSearchArtistInput.setText("");
            }
        }
        setManualLrclibStatus(ui("lyrics.lrclib_search.ready"));
    }

    private void showTrackLyricsProviderDialog() {
        if (currentTrack == null || !currentTrack.hasUsableMetadata() || lyricsProviderSettings == null) {
            showSavedToast(ui("toast.current_track_missing"));
            return;
        }
        String trackKey = currentTrack.stableKey();
        String selected = lyricsProviderSettings.providerForTrack(trackKey);
        SettingsSheet sheet = new SettingsSheet(this, trackPanelKit, ui("section.lyrics_providers"), null);
        sheet.setChoices(trackLyricsProviderOptions(), selected == null ? "" : selected, providerId -> {
            if (currentTrack == null || !trackKey.equals(currentTrack.stableKey())) return;
            lyricsProviderSettings.setProviderForTrack(trackKey, providerId);
            updateTrackLyricsProviderRow();
            onLyricsProviderSettingsChanged(false);
        });
        sheet.show();
    }

    protected void performManualLrclibSearch() {
        if (manualLrclibSearchInFlight) {
            return;
        }
        if (lyricsRepository == null) {
            setManualLrclibStatus(ui("spotify.error.repository_unavailable"));
            return;
        }
        populateManualLrclibSearchDefaults(false);
        String title = textOf(lyricsManualSearchTitleInput);
        String artist = textOf(lyricsManualSearchArtistInput);
        if (title.isEmpty()) {
            setManualLrclibStatus(ui("lyrics.lrclib_search.empty_title"));
            return;
        }
        manualLrclibSearchInFlight = true;
        setManualLrclibStatus(ui("lyrics.lrclib_search.loading"));
        if (lyricsManualSearchResultsContainer != null) {
            lyricsManualSearchResultsContainer.removeAllViews();
        }
        lyricsRepository.searchManualLrclib(currentTrack, title, artist, this);
    }

    private void renderManualLrclibCandidates(List<LyricsRepository.ManualLrclibCandidate> candidates) {
        if (lyricsManualSearchResultsContainer == null) {
            return;
        }
        lyricsManualSearchResultsContainer.removeAllViews();
        if (candidates == null || candidates.isEmpty()) {
            setManualLrclibStatus(ui("lyrics.lrclib_search.no_results"));
            resizeLyricsMetaMenuPopupForActiveTab(false);
            return;
        }
        setManualLrclibStatus(uiFormat("lyrics.lrclib_search.result_count_format", candidates.size()));
        for (LyricsRepository.ManualLrclibCandidate candidate : candidates) {
            View row = manualLrclibCandidateRow(candidate);
            lyricsManualSearchResultsContainer.addView(row, matchWrap());
        }
        resizeLyricsMetaMenuPopupForActiveTab(false);
    }

    private View manualLrclibCandidateRow(LyricsRepository.ManualLrclibCandidate candidate) {
        SettingsKit kit = trackPanelKit;
        LinearLayout row = kit.vertical();
        row.setPaddingRelative(dp(20), dp(13), dp(20), dp(13));
        row.setBackground(kit.rowPress());
        row.setClickable(true);
        SettingsKit.buttonRole(row);
        makeRemoteFocusable(row);
        row.setOnClickListener(view -> selectManualLrclibCandidate(candidate));
        TextView title = kit.rowLabel(candidate.trackName.isEmpty() ? "LRCLIB #" + candidate.id : candidate.trackName);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(title, matchWrap());
        String artistAlbum = manualLrclibArtistAlbumText(candidate);
        if (!artistAlbum.isEmpty()) {
            TextView artist = kit.rowDescription(artistAlbum);
            artist.setSingleLine(true);
            artist.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(artist, topMargin(matchWrap(), dp(5)));
        }
        TextView meta = kit.text(manualLrclibMetaText(candidate), 13.5f, kit.p.accentText, kit.regular);
        meta.setSingleLine(true);
        meta.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(meta, topMargin(matchWrap(), dp(5)));
        return row;
    }

    private String manualLrclibArtistAlbumText(LyricsRepository.ManualLrclibCandidate candidate) {
        if (candidate.albumName.isEmpty()) {
            return candidate.artistName;
        }
        if (candidate.artistName.isEmpty()) {
            return candidate.albumName;
        }
        return candidate.artistName + " · " + candidate.albumName;
    }

    private String manualLrclibMetaText(LyricsRepository.ManualLrclibCandidate candidate) {
        List<String> pieces = new ArrayList<>();
        pieces.add(manualLrclibKindLabel(candidate));
        if (candidate.durationSeconds > 0.0) {
            pieces.add(formatDurationSeconds(candidate.durationSeconds));
        }
        if (!candidate.isrc.isEmpty()) {
            pieces.add(candidate.isrc);
        }
        if (candidate.id > 0L) {
            pieces.add("#" + candidate.id);
        }
        return TextUtils.join(" · ", pieces);
    }

    private String manualLrclibKindLabel(LyricsRepository.ManualLrclibCandidate candidate) {
        if (candidate.instrumental) {
            return ui("lyrics.lrclib_search.instrumental");
        }
        if (candidate.synced) {
            return ui("lyrics.lrclib_search.synced");
        }
        return ui("lyrics.lrclib_search.plain");
    }

    private String formatDurationSeconds(double seconds) {
        return formatTime(Math.round(Math.max(0.0, seconds) * 1000.0));
    }

    private void selectManualLrclibCandidate(LyricsRepository.ManualLrclibCandidate candidate) {
        if (lyricsRepository == null || candidate == null || manualLrclibSearchInFlight) {
            return;
        }
        lyricsRepository.invalidateProviderSelection();
        manualLrclibSearchInFlight = true;
        lyricsLookupInFlight = true;
        lyricsLoadingProviderName = "LRCLIB";
        setManualLrclibStatus(ui("lyrics.lrclib_search.selecting"));
        lyricsRepository.loadManualLrclibCandidate(currentTrack, candidate, this);
    }

    private void setManualLrclibStatus(String message) {
        if (lyricsManualSearchStatusView != null) {
            lyricsManualSearchStatusView.setText(message == null ? "" : message);
            SettingsKit.setBusy(lyricsManualSearchStatusView, manualLrclibSearchInFlight);
        }
    }

    private boolean isCurrentManualLrclibTrack(String trackKey) {
        String safeKey = trackKey == null ? "" : trackKey;
        if (!currentLyricsKey.trim().isEmpty()) {
            return currentLyricsKey.equals(safeKey);
        }
        String currentKey = currentTrack == null || !currentTrack.hasUsableMetadata()
                ? ""
                : currentTrack.stableKey();
        return currentKey.equals(safeKey);
    }

    private void adjustCurrentTrackSyncOffset(int deltaMs) {
        setCurrentTrackSyncOffset(currentTrackSyncOffsetMs + deltaMs, true);
    }

    private void adjustGlobalSyncOffset(int deltaMs) {
        setGlobalSyncOffset(currentGlobalSyncOffsetMs + deltaMs, true);
    }

    private void adjustCurrentBluetoothSyncOffset(int deltaMs) {
        setCurrentBluetoothSyncOffset(currentBluetoothLyricsOffsetMs + deltaMs, true);
    }

    private void adjustCurrentVideoSyncOffset(int deltaMs) {
        setCurrentVideoSyncOffset(currentVideoSyncOffsetMs + deltaMs, true);
    }

    private void setGlobalSyncOffset(int offsetMs, boolean notify) {
        int nextOffset = clampSyncOffset(offsetMs);
        currentGlobalSyncOffsetMs = nextOffset;
        if (aiLyricsSettings != null) {
            aiLyricsSettings.setGlobalSyncOffsetMs(nextOffset);
        }
        updateLyricsSyncSettingsUi();
        updateLyricsOffsetSensitiveViews();
        if (notify) {
            showSavedToast(uiFormat("toast.global_sync_offset_format", formatSignedMs(nextOffset)));
        }
    }

    private void setCurrentTrackSyncOffset(int offsetMs, boolean notify) {
        int nextOffset = clampSyncOffset(offsetMs);
        currentTrackSyncOffsetMs = nextOffset;
        String key = currentLyricsKey == null || currentLyricsKey.trim().isEmpty()
                ? currentTrack == null ? "" : currentTrack.stableKey()
                : currentLyricsKey;
        if (aiLyricsSettings != null && !key.trim().isEmpty()) {
            aiLyricsSettings.setTrackSyncOffsetMs(key, nextOffset);
        }
        updateLyricsSyncSettingsUi();
        updateLyricsOffsetSensitiveViews();
        if (notify) {
            showSavedToast(uiFormat("toast.sync_offset_format", formatSignedMs(nextOffset)));
        }
    }

    private void setCurrentBluetoothSyncOffset(int offsetMs, boolean notify) {
        if (currentBluetoothAudioDeviceKey == null || currentBluetoothAudioDeviceKey.trim().isEmpty()) {
            updateLyricsSyncSettingsUi();
            if (notify) {
                showSavedToast(ui("lyrics.bluetooth_sync.no_device"));
            }
            return;
        }
        int nextOffset = clampSyncOffset(offsetMs);
        currentBluetoothLyricsOffsetMs = nextOffset;
        if (aiLyricsSettings != null) {
            aiLyricsSettings.setBluetoothSyncOffsetMs(currentBluetoothAudioDeviceKey, nextOffset);
        }
        updateLyricsSyncSettingsUi();
        updateLyricsOffsetSensitiveViews();
        if (notify) {
            showSavedToast(uiFormat("toast.bluetooth_sync_offset_format", currentBluetoothAudioDeviceName, formatSignedMs(nextOffset)));
        }
    }

    private void setCurrentVideoSyncOffset(int offsetMs, boolean notify) {
        int nextOffset = clampSyncOffset(offsetMs);
        boolean edited = notify && nextOffset != currentVideoSyncOffsetMs;
        currentVideoSyncOffsetMs = nextOffset;
        String key = currentLyricsKey == null || currentLyricsKey.trim().isEmpty()
                ? currentTrack == null ? "" : currentTrack.stableKey()
                : currentLyricsKey;
        if (aiLyricsSettings != null && !key.trim().isEmpty()) {
            aiLyricsSettings.setTrackVideoSyncOffsetMs(key, nextOffset);
        }
        if (edited) materializeEditedVideoTiming(key);
        updateVideoSyncSettingsUi();
        updateYouTubeBackgroundPlaybackState();
        if (notify) {
            showSavedToast(uiFormat("toast.video_sync_offset_format", formatSignedMs(nextOffset)));
        }
    }

    private void updateLyricsOffsetSensitiveViews() {
        if (currentTrack == null || !currentTrack.hasUsableMetadata()) {
            return;
        }
        long position = currentPlaybackPosition(currentTrack);
        long lyricsPosition = lyricsPlaybackPosition(position, currentTrack.durationMs);
        setLyricsPlaybackPositionOnViews(lyricsPosition);
        updateLyricPreview(lyricsPosition);
        updateYouTubeBackgroundPlaybackState();
    }

    private long lyricsPlaybackPosition(long playerPositionMs, long durationMs) {
        long adjusted =
                playerPositionMs
                + currentSpotifyDjLyricsOffsetMs
                + currentGlobalSyncOffsetMs
                + currentTrackSyncOffsetMs
                + currentBluetoothLyricsOffsetMs
                + pronunciationLeadMs;
        long lyricsDurationMs = lyricsTrackDuration(durationMs);
        return lyricsDurationMs > 0L
                ? Math.max(0L, Math.min(lyricsDurationMs, adjusted))
                : Math.max(0L, adjusted);
    }

    /** {@link #lyricsPlaybackPosition} without rounding, for a frame-synchronized position. */
    private double lyricsPlaybackFramePosition(double playerPositionMs, long durationMs) {
        double adjusted =
                playerPositionMs
                + currentSpotifyDjLyricsOffsetMs
                + currentGlobalSyncOffsetMs
                + currentTrackSyncOffsetMs
                + currentBluetoothLyricsOffsetMs
                + pronunciationLeadMs;
        long lyricsDurationMs = lyricsTrackDuration(durationMs);
        return lyricsDurationMs > 0L
                ? Math.max(0d, Math.min(lyricsDurationMs, adjusted))
                : Math.max(0d, adjusted);
    }

    private long playerPositionForLyricsTime(long lyricsTimeMs, long durationMs) {
        long target =
                lyricsTimeMs
                - currentSpotifyDjLyricsOffsetMs
                - currentGlobalSyncOffsetMs
                - currentTrackSyncOffsetMs
                - currentBluetoothLyricsOffsetMs
                - pronunciationLeadMs;
        return durationMs > 0L
                ? Math.max(0L, Math.min(durationMs, target))
                : Math.max(0L, target);
    }

    private long lyricsTrackDuration(long playerDurationMs) {
        return playerDurationMs > 0L
                ? playerDurationMs + currentSpotifyDjLyricsOffsetMs
                : 0L;
    }

    private int clampSyncOffset(int offsetMs) {
        return Math.max(-10000, Math.min(10000, offsetMs));
    }

    private String offsetDeltaLabel(int deltaMs) {
        return (deltaMs > 0 ? "+" : "") + deltaMs + "ms";
    }

    private String formatSignedMs(int offsetMs) {
        return offsetMs > 0 ? "+" + offsetMs + "ms" : offsetMs + "ms";
    }

    private void updateSourceLanguageSelect() {
        if (sourceLanguageSelectButton == null) {
            return;
        }
        sourceLanguageSelectButton.setValue(sourceLanguageLabel(selectedRuleSourceLang));
    }

    private void showLyricsSourceLanguagePopup(View anchor) {
        if (anchor == null || aiLyricsSettings == null || currentTrack == null) {
            return;
        }
        String trackKey = currentTrack.stableKey();
        SettingsSheet sheet = new SettingsSheet(this, trackPanelKit, ui("lyrics.rule.track_language"), null);
        sheet.setChoices(sheetOptions(sourceLanguageChoices()), selectedRuleSourceLang, code -> {
            // The next song may have started while the list was open.
            if (currentTrack == null || !trackKey.equals(currentTrack.stableKey())) return;
            selectedRuleSourceLang = "auto".equalsIgnoreCase(code)
                    ? "auto"
                    : AiLyricsSettings.normalizeSourceLanguageKey(code);
            populateSelectedLanguageRule(aiLyricsSettings.snapshot());
            updateSourceLanguageSelect();
            requestAiLyrics(true);
        });
        sheet.show();
    }

    private List<LanguageChoice> sourceLanguageChoices() {
        List<LanguageChoice> choices = new ArrayList<>();
        choices.add(new LanguageChoice("auto", autoSourceLanguageLabel()));
        addLanguages(choices, AiLyricsSettings.SUPPORTED_LANGUAGES);
        return choices;
    }

    private void populateSelectedLanguageRule(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null || languageTranslationSwitch == null || languagePronunciationSwitch == null) {
            return;
        }
        AiLyricsSettings.LanguageRule rule = snapshot.ruleForSource(effectiveSelectedSourceLang());
        suppressLanguageRuleEvents = true;
        languageTranslationSwitch.setChecked(rule.translationEnabled);
        languagePronunciationSwitch.setChecked(rule.pronunciationEnabled);
        suppressLanguageRuleEvents = false;
        updateSelectedLanguageRuleStatusFromUi();
    }

    private void updateSelectedLanguageRuleStatusFromUi() {
        if (selectedLanguageRuleView == null) {
            return;
        }
        selectedLanguageRuleView.setText(ui("lyrics.rule.save_target") + " · "
                + nativeLanguageName(AiLyricsSettings.languageLabel(effectiveSelectedSourceLang())));
    }

    /** "日本語 · Japanese" without the English name. */
    private static String nativeLanguageName(String label) {
        int split = label == null ? -1 : label.indexOf(" · ");
        return split < 0 ? label : label.substring(0, split);
    }

    private void applySelectedLanguageRuleFromUi(boolean refreshRuleUi) {
        if (suppressLanguageRuleEvents || aiLyricsSettings == null || languageTranslationSwitch == null || languagePronunciationSwitch == null) {
            return;
        }
        aiLyricsSettings.setLanguageRule(
                effectiveSelectedSourceLang(),
                languageTranslationSwitch.isChecked(),
                languagePronunciationSwitch.isChecked(),
                aiLyricsSettings.snapshot().defaultRule.targetLang
        );
        if (refreshRuleUi) {
            populateSelectedLanguageRule(aiLyricsSettings.snapshot());
        }
    }

    private String sourceLanguageLabel(String lang) {
        if ("auto".equalsIgnoreCase(lang)) {
            return autoSourceLanguageLabel();
        }
        return AiLyricsSettings.languageLabel(lang);
    }

    private String autoSourceLanguageLabel() {
        return uiFormat("label.auto_target", languageDisplayName(effectiveDetectedSourceLang()));
    }

    /** A language's name in the UI language, such as 일본어 for ja; the code only when no name is known. */
    private String languageDisplayName(String languageCode) {
        String code = languageCode == null ? "" : languageCode.trim().replace('_', '-');
        if (code.isEmpty() || aiLyricsSettings == null) {
            return code;
        }
        Locale language = Locale.forLanguageTag(code);
        String name = language.getDisplayLanguage(Locale.forLanguageTag(
                aiLyricsSettings.snapshot().uiLang.replace('_', '-')));
        return name == null || name.trim().isEmpty() || name.equalsIgnoreCase(language.getLanguage()) ? code : name;
    }

    private String effectiveDetectedSourceLang() {
        String normalized = AiLyricsSettings.normalizeLanguageCode(detectedLyricsSourceLang);
        return normalized.isEmpty() ? "en" : normalized;
    }

    private String effectiveSelectedSourceLang() {
        return "auto".equalsIgnoreCase(selectedRuleSourceLang)
                ? effectiveDetectedSourceLang()
                : AiLyricsSettings.normalizeSourceLanguageKey(selectedRuleSourceLang);
    }

    private void attachSpotifyMetaTap(View view) {
        if (view == null) {
            return;
        }
        makeRemoteFocusable(view);
        view.setClickable(true);
        view.setOnLongClickListener(target -> {
            openLyricsMetaMenuFromMain(target);
            return true;
        });
        view.setOnTouchListener((target, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    mainMetaTouchStartX = event.getRawX();
                    mainMetaTouchStartY = event.getRawY();
                    scheduleMainMetaLongPress(target);
                    if (target.getParent() != null) {
                        target.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = event.getRawX() - mainMetaTouchStartX;
                    float dy = event.getRawY() - mainMetaTouchStartY;
                    if (Math.hypot(dx, dy) > dp(12)) {
                        cancelLyricsMetaLongPress();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    cancelLyricsMetaLongPress();
                    if (target.getParent() != null) {
                        target.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    if (lyricsMetaLongPressTriggered) {
                        lyricsMetaLongPressTriggered = false;
                    } else {
                        target.performClick();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    cancelLyricsMetaLongPress();
                    lyricsMetaLongPressTriggered = false;
                    if (target.getParent() != null) {
                        target.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    return true;
                default:
                    return true;
            }
        });
        view.setOnClickListener(target -> handleLyricsMetaTap());
    }

    private void handleLyricsMetaTap() {
        dismissLyricsMetaTip();
        if (!IvLyricsBridge.isEmbedded(this)
                && (currentTrack == null || !currentTrack.hasUsableMetadata() || currentTrack.isLyricsSearch())) {
            showLyricsSearchDialog();
            return;
        }
        String action = aiLyricsSettings.titleTapAction();
        if ("disabled".equals(action)) return;
        if ("player".equals(action)) {
            openSpotifyForCurrentTrack();
            return;
        }
        String destination = NowPlayingService.navigationDestination("album".equals(action));
        if (!destination.isEmpty()) {
            openSpotifyDestination(destination);
        } else if ("album".equals(action) && currentTrack != null && lyricsRepository != null) {
            String trackKey = currentTrack.stableKey();
            String trackId = nonEmpty(currentTrack.trackId, currentResolvedSpotifyTrackId);
            lyricsRepository.resolveAlbumDestination(trackId, uri -> {
                if (currentTrack == null || !trackKey.equals(currentTrack.stableKey())
                        || !"album".equals(aiLyricsSettings.titleTapAction())) return;
                if (uri.isEmpty()) showSavedToast(ui("toast.spotify_open_failed"));
                else openSpotifyDestination(uri);
            });
        } else {
            showSavedToast(ui("appearance.context_unavailable"));
        }
    }

    private void openSpotifyDestination(String uri) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
        intent.setPackage(currentTrack != null && isSpotifyPackage(currentTrack.packageName)
                ? currentTrack.packageName : "com.spotify.music");
        if (tryStartActivity(intent)) {
            if (IvLyricsBridge.isEmbedded(this)) finish();
        } else showSavedToast(ui("toast.spotify_open_failed"));
    }

    private void handleLyricsMetaLongPress(View target) {
        openLyricsMetaMenuFromMain(target);
    }

    private void scheduleLyricsMetaLongPress(View target) {
        cancelLyricsMetaLongPress();
        lyricsMetaLongPressTriggered = false;
        lyricsMetaLongPressRunnable = () -> {
            lyricsMetaLongPressRunnable = null;
            lyricsMetaLongPressTriggered = true;
            handleLyricsMetaLongPress(target);
        };
        handler.postDelayed(lyricsMetaLongPressRunnable, ViewConfiguration.getLongPressTimeout());
    }

    private void scheduleMainMetaLongPress(View target) {
        cancelLyricsMetaLongPress();
        lyricsMetaLongPressTriggered = false;
        lyricsMetaLongPressRunnable = () -> {
            lyricsMetaLongPressRunnable = null;
            lyricsMetaLongPressTriggered = true;
            openLyricsMetaMenuFromMain(target);
        };
        handler.postDelayed(lyricsMetaLongPressRunnable, ViewConfiguration.getLongPressTimeout());
    }

    private void openLyricsMetaMenuFromMain(View target) {
        dismissLyricsMetaTip();
        if (target != null) {
            target.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        showLyricsMetaMenuPopup(target);
    }

    private boolean isLyricsMetaMenuPopupVisible() {
        return lyricsMetaMenuPopup != null && lyricsMetaMenuPopup.isShowing();
    }

    private void showLyricsMetaMenuPopup(View anchor) {
        if (rootView == null) {
            return;
        }
        dismissLyricsMetaMenuPopup();
        // The popup is dark over the lyrics whatever the theme of the settings is.
        if (songMenuKit == null) songMenuKit = newSettingsKit(SettingsPalette.DARK);
        ensureTrackPanel(settingsKit != null && settingsKit.p.dark ? settingsKit : songMenuKit);
        SettingsKit kit = trackPanelKit;
        updateLyricsLanguageSettingsUi();
        switchLyricsPopupTab(activeLyricsPopupTab);
        rememberLyricsLanguageSettingsParent();
        detachFromParent(lyricsLanguageSettingsPanel);

        FrameLayout popupContent = new FrameLayout(this);
        popupContent.setFocusable(true);
        popupContent.setFocusableInTouchMode(true);
        popupContent.setOnKeyListener((view, keyCode, event) -> {
            if (event != null
                    && event.getAction() == KeyEvent.ACTION_DOWN
                    && (keyCode == KeyEvent.KEYCODE_ESCAPE || keyCode == KeyEvent.KEYCODE_DEL)) {
                dismissLyricsMetaMenuPopup();
                return true;
            }
            return false;
        });
        popupContent.setPadding(dp(12), 0, dp(12), 0);
        popupContent.setBackground(kit.rect(kit.p.bg, 28f));
        popupContent.setClipToOutline(true);
        SettingsKit.noAutofill(popupContent);

        lyricsMetaMenuScrollView = new ScrollView(this);
        lyricsMetaMenuScrollView.setFillViewport(true);
        lyricsMetaMenuScrollView.setClipToPadding(false);
        lyricsMetaMenuScrollView.setVerticalScrollBarEnabled(false);
        lyricsMetaMenuScrollView.setPadding(0, dp(12), 0, dp(16));
        lyricsMetaMenuScrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        lyricsMetaMenuScrollView.addView(lyricsLanguageSettingsPanel, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        popupContent.addView(lyricsMetaMenuScrollView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        int width = Math.min(visibleSettingsWindowBounds().width() - dp(16),
                dp(isLandscapeLayout() ? 480 : 430));
        int popupTop = lyricsMetaMenuPopupTop(anchor);
        lyricsMetaMenuPopupWidthPx = Math.max(1, width);
        int popupHeight = lyricsMetaMenuPopupHeight(lyricsMetaMenuPopupWidthPx, popupTop);
        lyricsMetaMenuPopupTopPx = popupTop;
        lyricsMetaMenuPopup = new PopupWindow(
                popupContent,
                lyricsMetaMenuPopupWidthPx,
                popupHeight,
                true
        );
        lyricsMetaMenuPopup.setOutsideTouchable(true);
        lyricsMetaMenuPopup.setInputMethodMode(PopupWindow.INPUT_METHOD_NEEDED);
        lyricsMetaMenuPopup.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        lyricsMetaMenuPopup.setBackgroundDrawable(kit.rect(kit.p.bg, 28f));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            lyricsMetaMenuPopup.setElevation(dp(14));
        }
        lyricsMetaMenuPopup.setOnDismissListener(() -> {
            restoreLyricsLanguageSettingsPanelFromPopup();
            lyricsMetaMenuScrollView = null;
            lyricsMetaMenuPopupWidthPx = 0;
            lyricsMetaMenuPopupTopPx = 0;
            lyricsMetaMenuPopup = null;
        });

        lyricsLanguageSettingsVisible = true;
        lyricsLanguageSettingsPanel.animate().cancel();
        lyricsLanguageSettingsPanel.setVisibility(View.VISIBLE);
        lyricsLanguageSettingsPanel.setAlpha(1f);
        lyricsLanguageSettingsPanel.setTranslationY(0f);
        updateLyricsLanguageButtonState();
        lyricsMetaMenuPopup.showAtLocation(rootView, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, popupTop);
        requestDefaultRemoteFocus(true);
    }

    private int lyricsMetaMenuPopupTop(View anchor) {
        android.graphics.Rect visible = visibleSettingsWindowBounds();
        int top = visible.top + dp(12);
        if (anchor != null && anchor.getWindowToken() != null) {
            int[] location = new int[2];
            anchor.getLocationOnScreen(location);
            top = location[1] + anchor.getHeight() + dp(10);
        }
        int maxTop = Math.max(visible.top, visible.bottom - dp(isLandscapeLayout() ? 230 : 380));
        return Math.max(visible.top, Math.min(top, maxTop));
    }

    private android.graphics.Rect visibleSettingsWindowBounds() {
        android.graphics.Rect bounds = new android.graphics.Rect();
        getWindow().getDecorView().getWindowVisibleDisplayFrame(bounds);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.view.WindowMetrics metrics = getWindowManager().getCurrentWindowMetrics();
            android.graphics.Rect safe = new android.graphics.Rect(metrics.getBounds());
            android.graphics.Insets bars = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            safe.left += bars.left;
            safe.top += bars.top;
            safe.right -= bars.right;
            safe.bottom -= bars.bottom;
            // Focusable popups may reveal navigation/task bars over immersive
            // lyrics. Reserve their area even while the host currently hides them.
            if (bounds.isEmpty()) bounds.set(safe);
            else bounds.intersect(safe);
        }
        if (bounds.isEmpty()) bounds.set(0, 0, getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels);
        return bounds;
    }

    private int lyricsMetaMenuPopupHeight(int width, int top) {
        int maxHeight = lyricsMetaMenuPopupMaxHeight(top);
        int desiredHeight = measureLyricsMetaMenuPopupHeight(width);
        int minHeight = Math.min(maxHeight, dp(isLandscapeLayout() ? 210 : 240));
        return Math.max(minHeight, Math.min(desiredHeight, maxHeight));
    }

    private int lyricsMetaMenuPopupMaxHeight(int top) {
        int screenHeight = visibleSettingsWindowBounds().bottom;
        int bottomMargin = dp(isLandscapeLayout() ? 14 : 22);
        return Math.max(1, screenHeight - top - bottomMargin);
    }

    private int measureLyricsMetaMenuPopupHeight(int popupWidth) {
        if (lyricsLanguageSettingsPanel == null) {
            return dp(260);
        }
        int panelWidth = Math.max(1, popupWidth - dp(24));
        int widthSpec = View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY);
        int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        lyricsLanguageSettingsPanel.measure(widthSpec, heightSpec);
        return lyricsLanguageSettingsPanel.getMeasuredHeight() + dp(28);
    }

    private void resizeLyricsMetaMenuPopupForActiveTab(boolean scrollToTop) {
        if (lyricsMetaMenuPopup == null
                || !lyricsMetaMenuPopup.isShowing()
                || lyricsMetaMenuPopupWidthPx <= 0) {
            return;
        }
        int top = lyricsMetaMenuPopupTopPx > 0 ? lyricsMetaMenuPopupTopPx : lyricsMetaMenuPopupTop(null);
        int height = lyricsMetaMenuPopupHeight(lyricsMetaMenuPopupWidthPx, top);
        lyricsMetaMenuPopup.update(lyricsMetaMenuPopupWidthPx, height);
        if (scrollToTop && lyricsMetaMenuScrollView != null) {
            lyricsMetaMenuScrollView.post(() -> lyricsMetaMenuScrollView.scrollTo(0, 0));
        }
    }

    private void rememberLyricsLanguageSettingsParent() {
        ViewParent parent = lyricsLanguageSettingsPanel.getParent();
        lyricsLanguageSettingsOriginalParent = parent instanceof ViewGroup ? (ViewGroup) parent : null;
        lyricsLanguageSettingsOriginalLayoutParams = lyricsLanguageSettingsPanel.getLayoutParams();
        lyricsLanguageSettingsOriginalIndex = -1;
        if (lyricsLanguageSettingsOriginalParent != null) {
            for (int index = 0; index < lyricsLanguageSettingsOriginalParent.getChildCount(); index++) {
                if (lyricsLanguageSettingsOriginalParent.getChildAt(index) == lyricsLanguageSettingsPanel) {
                    lyricsLanguageSettingsOriginalIndex = index;
                    break;
                }
            }
        }
    }

    private void dismissLyricsMetaMenuPopup() {
        if (lyricsMetaMenuPopup != null) {
            lyricsMetaMenuPopup.dismiss();
            return;
        }
        if (lyricsLanguageSettingsOriginalParent != null) {
            restoreLyricsLanguageSettingsPanelFromPopup();
        }
    }

    private void restoreLyricsLanguageSettingsPanelFromPopup() {
        if (lyricsLanguageSettingsPanel == null) {
            return;
        }
        lyricsLanguageSettingsPanel.animate().cancel();
        detachFromParent(lyricsLanguageSettingsPanel);
        if (lyricsLanguageSettingsOriginalParent != null) {
            int index = lyricsLanguageSettingsOriginalIndex >= 0
                    ? Math.min(lyricsLanguageSettingsOriginalIndex, lyricsLanguageSettingsOriginalParent.getChildCount())
                    : lyricsLanguageSettingsOriginalParent.getChildCount();
            ViewGroup.LayoutParams params = lyricsLanguageSettingsOriginalLayoutParams == null
                    ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    : lyricsLanguageSettingsOriginalLayoutParams;
            lyricsLanguageSettingsOriginalParent.addView(lyricsLanguageSettingsPanel, index, params);
        }
        lyricsLanguageSettingsPanel.setVisibility(View.GONE);
        lyricsLanguageSettingsPanel.setAlpha(1f);
        lyricsLanguageSettingsPanel.setTranslationY(0f);
        lyricsLanguageSettingsVisible = false;
        lyricsLanguageSettingsOriginalParent = null;
        lyricsLanguageSettingsOriginalLayoutParams = null;
        lyricsLanguageSettingsOriginalIndex = -1;
        updateLyricsLanguageButtonState();
        attachTrackPanelToSettings();
        updateCurrentTrackSettingsMenu();
    }

    private void enterLyricsPictureInPicture() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        if (!supportsLyricsPictureInPicture()) {
            showSavedToast(ui("pip.unavailable"));
            return;
        }
        lyricsPageVisibleBeforePictureInPicture = lyricsPageVisible;
        dismissLyricsMetaTip();
        dismissLyricsMetaMenuPopup();
        if (isSettingsPanelVisible()) {
            showSettingsPanel(false);
        }
        if (isInAppBrowserVisible()) {
            showInAppBrowser(false);
        }
        rebuildPictureInPictureStageContent();
        updatePictureInPictureUiFromCurrentState();
        setPictureInPictureUiVisible(true);
        pictureInPictureUiActive = true;
        try {
            boolean entered = enterPictureInPictureMode(buildLyricsPictureInPictureParams());
            if (!entered) {
                pictureInPictureUiActive = false;
                setPictureInPictureUiVisible(false);
                showSavedToast(ui("pip.enter_failed"));
            }
        } catch (RuntimeException error) {
            pictureInPictureUiActive = false;
            setPictureInPictureUiVisible(false);
            showSavedToast(ui("pip.enter_failed"));
        }
    }

    private boolean supportsLyricsPictureInPicture() {
        if (IvLyricsBridge.isEmbedded(this)) return false;
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && getPackageManager().hasSystemFeature("android.software.picture_in_picture");
    }

    private PictureInPictureParams buildLyricsPictureInPictureParams() {
        PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(pictureInPictureAspectWidth(), pictureInPictureAspectHeight()))
                .setActions(buildPictureInPictureActions());
        Rect bounds = new Rect();
        if (pictureInPictureStage != null && pictureInPictureStage.copyScaledContentBoundsOnScreen(bounds)) {
            builder.setSourceRectHint(bounds);
        } else if (pictureInPicturePage != null && pictureInPicturePage.getGlobalVisibleRect(bounds)) {
            builder.setSourceRectHint(bounds);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setSeamlessResizeEnabled(true);
        }
        return builder.build();
    }

    private List<RemoteAction> buildPictureInPictureActions() {
        boolean playing = currentTrack != null && currentTrack.playing;
        List<RemoteAction> actions = new ArrayList<>(3);
        actions.add(pictureInPictureAction(
                PictureInPictureActionReceiver.ACTION_PREVIOUS,
                41,
                R.drawable.ic_pip_previous,
                ui("button.prev_track")
        ));
        actions.add(pictureInPictureAction(
                PictureInPictureActionReceiver.ACTION_TOGGLE_PLAYBACK,
                42,
                playing ? R.drawable.ic_pip_pause : R.drawable.ic_pip_play,
                ui("debug.play_pause")
        ));
        actions.add(pictureInPictureAction(
                PictureInPictureActionReceiver.ACTION_NEXT,
                43,
                R.drawable.ic_pip_next,
                ui("button.next_track")
        ));
        return actions;
    }

    private RemoteAction pictureInPictureAction(String action, int requestCode, int iconResource, String label) {
        Intent intent = new Intent(this, PictureInPictureActionReceiver.class).setAction(action);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        String safeLabel = label == null || label.trim().isEmpty() ? "ivLyrics" : label.trim();
        return new RemoteAction(
                Icon.createWithResource(this, iconResource),
                safeLabel,
                safeLabel,
                pendingIntent
        );
    }

    private int pictureInPictureAspectWidth() {
        if (pictureInPictureSquare()) {
            return 1;
        }
        return pictureInPicturePortrait() ? LYRICS_PIP_ASPECT_HEIGHT : LYRICS_PIP_ASPECT_WIDTH;
    }

    private int pictureInPictureAspectHeight() {
        if (pictureInPictureSquare()) {
            return 1;
        }
        return pictureInPicturePortrait() ? LYRICS_PIP_ASPECT_WIDTH : LYRICS_PIP_ASPECT_HEIGHT;
    }

    private boolean isPictureInPictureUiActive() {
        if (IvLyricsBridge.isEmbedded(this)) return false;
        return pictureInPictureUiActive
                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode());
    }

    private void updatePictureInPictureParamsIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !isInPictureInPictureMode()) {
            return;
        }
        try {
            setPictureInPictureParams(buildLyricsPictureInPictureParams());
        } catch (RuntimeException ignored) {
            // PiP params may be rejected while the system is resizing the activity.
        }
    }

    private void updatePictureInPictureActionsIfNeeded(boolean playing) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !isInPictureInPictureMode()) {
            return;
        }
        if (pictureInPictureActionsInitialized && pictureInPictureActionsPlaying == playing) {
            return;
        }
        pictureInPictureActionsInitialized = true;
        pictureInPictureActionsPlaying = playing;
        updatePictureInPictureParamsIfNeeded();
    }

    private void setPictureInPictureUiVisible(boolean visible) {
        if (pictureInPicturePage == null) {
            return;
        }
        pictureInPicturePage.animate().cancel();
        pictureInPicturePage.setAlpha(1f);
        pictureInPicturePage.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            syncPictureInPictureBackgroundLayer(isVideoBackgroundMode());
            pictureInPicturePage.bringToFront();
            updatePictureInPictureUiFromCurrentState();
        } else {
            attachYouTubeBackgroundToRoot();
        }
    }

    private void updatePictureInPictureUiFromCurrentState() {
        if (pictureInPictureLyricsView != null) {
            configureLyricsViewUiText(pictureInPictureLyricsView);
            configurePictureInPictureLyricsViewFromSettings(pictureInPictureLyricsView, 0.50f);
            pictureInPictureLyricsView.setTrackDuration(currentTrack == null ? 0L : lyricsTrackDuration(currentTrack.durationMs));
            pictureInPictureLyricsView.setPlaybackPosition(currentTrack == null ? 0L : currentLyricsPlaybackPosition(currentTrack));
            pictureInPictureLyricsView.setResult(currentLyricsResult);
            pictureInPictureLyricsView.setSupplementLoading(lyricsSupplementPronunciationLoading, lyricsSupplementTranslationLoading, lyricsTranslationRows);
        }
        if (currentTrack != null && currentTrack.hasUsableMetadata()) {
            String title = translatedTrackTitle == null || translatedTrackTitle.trim().isEmpty()
                    ? currentTrack.title
                    : translatedTrackTitle.trim();
            String artist = translatedTrackArtist == null || translatedTrackArtist.trim().isEmpty()
                    ? currentTrack.artist
                    : translatedTrackArtist.trim();
            updatePictureInPictureMetadataText(title, artist);
        } else if (spotifySetupRequired) {
            updatePictureInPictureMetadataText(ui("status.spotify_required_title"), ui("status.spotify_required_subtitle"));
        } else {
            updatePictureInPictureMetadataText("ivLyrics", ui("status.waiting_spotify"));
        }
        updateArtwork(currentArtworkBitmap, currentArtworkKey);
    }

    private void cancelLyricsMetaLongPress() {
        if (lyricsMetaLongPressRunnable != null) {
            handler.removeCallbacks(lyricsMetaLongPressRunnable);
            lyricsMetaLongPressRunnable = null;
        }
    }

    private void handleLaunchIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_LYRICS_PAGE, false)) {
            pendingOpenLyricsPageFromIntent = true;
        }
    }

    private void applyDebugLyricsLoadingState(Intent intent) {
        if (IvLyricsBridge.isEmbedded(this)) return;
        boolean debuggable = (getApplicationInfo().flags
                & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (!debuggable || intent == null) {
            return;
        }
        String providerName = intent.getStringExtra(EXTRA_DEBUG_LYRICS_LOADING_PROVIDER);
        providerName = providerName == null ? "" : providerName.trim();
        if (providerName.isEmpty()) {
            return;
        }
        currentLyricsKey = "debug-provider-loading";
        lyricsLookupInFlight = true;
        lyricsLoadingProviderName = providerName;
        currentLyricsResult = LyricsResult.loading(lyricsLoadingText());
        currentBaseLyricsResult = currentLyricsResult;
        sourceView.setText(providerName);
        statusView.setText(lyricsLoadingText());
        setLyricsResultOnViews(currentLyricsResult);
        updateLyricPreview(0L);
        updateVinylLoadingIndicator(false);
    }

    private boolean isDebugLyricsLoadingIntent(Intent intent) {
        if (IvLyricsBridge.isEmbedded(this)) return false;
        if (intent == null) {
            return false;
        }
        boolean debuggable = (getApplicationInfo().flags
                & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        String providerName = intent.getStringExtra(EXTRA_DEBUG_LYRICS_LOADING_PROVIDER);
        return debuggable && providerName != null && !providerName.trim().isEmpty();
    }

    private void consumeOpenLyricsPageRequest() {
        if (!pendingOpenLyricsPageFromIntent) {
            return;
        }
        pendingOpenLyricsPageFromIntent = false;
        // Without Spotify the shortcut leads to its setup, but the lyrics of a searched song come back.
        boolean allowed = restoringLyricsPage ? isSetupFinished() : isInitialSetupComplete();
        restoringLyricsPage = false;
        if (!allowed) {
            return;
        }
        handler.postDelayed(() -> {
            if (!isLandscapeLayout()) {
                showLyricsPage(true);
            }
        }, 90L);
    }

    private void openSpotifyForCurrentTrack() {
        if (IvLyricsBridge.isEmbedded(this)) {
            finish();
            return;
        }
        TrackSnapshot snapshot = currentTrack != null ? currentTrack : NowPlayingService.getLatestSnapshot();
        String packageName = snapshot != null && isSpotifyPackage(snapshot.packageName)
                ? snapshot.packageName
                : "com.spotify.music";
        Intent launchIntent = getPackageManager().getLaunchIntentForPackage(packageName);
        if (launchIntent == null && !"com.spotify.music".equals(packageName)) {
            launchIntent = getPackageManager().getLaunchIntentForPackage("com.spotify.music");
        }
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (tryStartActivity(launchIntent)) {
                return;
            }
        }
        Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
        launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        launcherIntent.setPackage(packageName);
        launcherIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (tryStartActivity(launcherIntent)) {
            return;
        }
        showSavedToast(ui("toast.spotify_open_failed"));
    }

    private boolean tryStartActivity(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private boolean isSpotifyPackage(String packageName) {
        String value = packageName == null ? "" : packageName.trim().toLowerCase(Locale.ROOT);
        return value.startsWith("com.spotify.");
    }

    private void saveLyricsLanguageRuleAndRefresh() {
        if (suppressLanguageRuleEvents) {
            return;
        }
        applySelectedLanguageRuleFromUi(false);
        updateLyricsLanguageButtonState();
        if (aiSettingsStatusView != null) {
            aiSettingsStatusView.setText(ui("toast.language_rule_saved"));
        }
        translatedTrackTitle = "";
        translatedTrackArtist = "";
        updateTrackMetadataTextViews(currentTrack);
        requestMetadataTranslation(true);
        requestAiLyrics(true);
    }

    private void updateLyricsLanguageSettingsUi() {
        if (aiLyricsSettings == null) {
            return;
        }
        updateCurrentTrackSettingsMenu();
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        updateSourceLanguageSelect();
        populateSelectedLanguageRule(snapshot);
        updateLyricsLanguageButtonState();
        switchLyricsPopupTab(activeLyricsPopupTab);
        updateLyricsSyncSettingsUi();
        updateVideoSyncSettingsUi();
        updateTrackLyricsProviderRow();
        updateLyricsRegenerateActions();
        updatePlayerModeRow();
    }

    private void updateLyricsLanguageButtonState() {
        if (lyricsLanguageButton == null || aiLyricsSettings == null) {
            return;
        }
        AiLyricsSettings.LanguageRule rule = aiLyricsSettings.snapshot().ruleForSource(effectiveSelectedSourceLang());
        boolean active = rule.enabled();
        String label = active ? ui("lyrics.button.translation_on") : ui("lyrics.translation");
        if (rule.pronunciationEnabled && !rule.translationEnabled) {
            label = ui("lyrics.button.pronunciation_on");
        } else if (rule.pronunciationEnabled) {
            label = ui("lyrics.button.translation_plus");
        }
        lyricsLanguageButton.setText(label);
        lyricsLanguageButton.setTextColor(active || lyricsLanguageSettingsVisible ? Color.rgb(12, 13, 17) : Color.WHITE);
        lyricsLanguageButton.setBackground(roundDrawable(
                active || lyricsLanguageSettingsVisible ? Color.argb(238, 255, 255, 255) : Color.argb(34, 255, 255, 255),
                dp(14)
        ));
    }

    private void updateDetectedLyricsSourceLanguage(LyricsResult result) {
        if (result == null || result.lines == null || result.lines.isEmpty()) {
            detectedLyricsSourceLang = detectCurrentTrackMetadataLanguage();
            applyLyricsSegmentationLocaleToViews();
            return;
        }
        String detected = AiLyricsRepository.detectLanguage(AiLyricsRepository.buildPayloadText(result.lines));
        detectedLyricsSourceLang = AiLyricsSettings.normalizeLanguageCode(detected);
        if (detectedLyricsSourceLang == null || detectedLyricsSourceLang.trim().isEmpty()) {
            detectedLyricsSourceLang = detectCurrentTrackMetadataLanguage();
        }
        applyLyricsSegmentationLocaleToViews();
    }

    private void applyLyricsSegmentationLocaleToViews() {
        String locale = effectiveSelectedSourceLang();
        if (lyricsView != null) lyricsView.setLyricsSegmentationLocale(locale);
        if (landscapeLyricsView != null) landscapeLyricsView.setLyricsSegmentationLocale(locale);
        if (pictureInPictureLyricsView != null) pictureInPictureLyricsView.setLyricsSegmentationLocale(locale);
        if (lyricPreviewView != null) lyricPreviewView.setLyricsSegmentationLocale(locale);
        if (vinylPlayerModeView != null) vinylPlayerModeView.lyricView().setLyricsSegmentationLocale(locale);
    }

    private String detectCurrentTrackMetadataLanguage() {
        if (currentTrack == null || !currentTrack.hasUsableMetadata()) {
            return "en";
        }
        String detected = AiLyricsRepository.detectLanguage(currentTrack.title + "\n" + currentTrack.artist);
        String normalized = AiLyricsSettings.normalizeLanguageCode(detected);
        return normalized.isEmpty() ? "en" : normalized;
    }

    /** The title and artist of another song, or their translation, fade in where the old ones were. */
    private static void showTrackText(TextView view, String text) {
        if (view == null || TextUtils.equals(view.getText(), text)) return;
        view.setText(text);
        if (!SettingsMotion.enabled(view)) return;
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(240L).start();
    }

    private void updateTrackMetadataTextViews(TrackSnapshot snapshot) {
        if (snapshot == null || !snapshot.hasUsableMetadata()) {
            return;
        }
        String title = translatedTrackTitle == null || translatedTrackTitle.trim().isEmpty()
                ? snapshot.title
                : translatedTrackTitle.trim();
        String artist = translatedTrackArtist == null || translatedTrackArtist.trim().isEmpty()
                ? snapshot.artist
                : translatedTrackArtist.trim();
        showTrackText(titleView, title);
        showTrackText(artistView, artist);
        applyNowPlayingTextColors();
        showTrackText(lyricsTitleView, title);
        showTrackText(lyricsArtistView, artist);
        updatePictureInPictureMetadataText(title, artist);
        updateVinylDisplayMetadata(vinylPlayerModeView, snapshot);
    }

    private void updateVinylDisplayMetadata(VinylPlayerModeView view, TrackSnapshot snapshot) {
        if (view == null || snapshot == null || !snapshot.hasUsableMetadata()) return;
        view.setDisplayMetadata(snapshot.stableKey(), nonEmpty(translatedTrackTitle, snapshot.title),
                nonEmpty(translatedTrackArtist, snapshot.artist));
    }

    private void updatePictureInPictureMetadataText(String title, String artist) {
        if (pictureInPictureTitleView != null) {
            pictureInPictureTitleView.setText(title == null || title.trim().isEmpty() ? "ivLyrics" : title.trim());
        }
        if (pictureInPictureArtistView != null) {
            pictureInPictureArtistView.setText(artist == null ? "" : artist.trim());
        }
    }

    private void applyNowPlayingTextColors() {
        if (titleView != null) {
            titleView.setTextColor(Color.WHITE);
        }
        if (artistView != null) {
            artistView.setTextColor(Color.argb(220, 255, 255, 255));
        }
    }

    /** Brings every field and control that exists in line with the settings. */
    private void populateAiSettingsUi() {
        if (aiLyricsSettings == null) {
            return;
        }
        populateProviderFields();
        populateSpotifyCredentialInputs(aiLyricsSettings.snapshot());
        populateLrclibEndpoint();
        showAiReadiness();
        updateSettingsControls();
    }

    private void populateProviderFields() {
        AiLyricsSettings.Snapshot open = openProviderSnapshot();
        boolean previousSuppression = suppressSettingsEvents;
        suppressSettingsEvents = true;
        if (apiKeysInput != null) {
            apiKeysInput.setText(open.apiKeys);
        }
        if (modelInput != null) {
            modelInput.setText(open.requestModel());
        }
        if (baseUrlInput != null) {
            baseUrlInput.setText(open.baseUrl);
        }
        if (maxTokensInput != null) {
            maxTokensInput.setText(String.valueOf(open.maxTokens));
        }
        if (temperatureRange != null) {
            temperatureRange.setValue(Math.round(open.temperature * 100f));
            temperatureInput.setText(temperatureRange.format(Math.round(open.temperature * 100f)));
        } else if (temperatureInput != null) {
            temperatureInput.setText(String.format(Locale.ROOT, "%.2f", open.temperature));
        }
        suppressSettingsEvents = previousSuppression;
    }

    private void populateLrclibEndpoint() {
        if (lrclibPlaybackEndpointInput == null || lyricsProviderSettings == null || lrclibPlaybackEndpointInput.hasFocus()) {
            return;
        }
        boolean previousSuppression = suppressSettingsEvents;
        suppressSettingsEvents = true;
        lrclibPlaybackEndpointInput.setText(lyricsProviderSettings.snapshot().lrclibPlaybackEndpoint);
        suppressSettingsEvents = previousSuppression;
    }

    /** Whether AI lyrics can answer at all, until something happens to the song that is playing. */
    private void showAiReadiness() {
        if (aiSettingsStatusView == null || aiLyricsSettings == null) return;
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        aiSettingsStatusView.setText(ui(!snapshot.enabled() ? "status.ai_disabled"
                : snapshot.hasLyricsTranslationProvider() || snapshot.hasLinePronunciationProvider()
                ? "status.ai_lyrics_active" : "status.ai_key_needed"));
    }

    private void updateSettingsControls() {
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        rebuildLanguageSettingsUi(snapshot);
        if (albumArtOpenLpSwitch != null) {
            boolean previousSuppression = suppressSettingsEvents;
            suppressSettingsEvents = true;
            albumArtOpenLpSwitch.setChecked(aiLyricsSettings.albumArtOpenLp());
            suppressSettingsEvents = previousSuppression;
        }
        updateArtworkTapHint(artworkView);
        if (vinylAlbumSizeSeekBar != null) {
            boolean previousVinylSuppression = suppressSettingsEvents;
            suppressSettingsEvents = true;
            if (vinylTrackChangesSwitch != null) vinylTrackChangesSwitch.setChecked(snapshot.vinyl.trackChangesEnabled);
            if (vinylSimplifiedTitleSwitch != null) vinylSimplifiedTitleSwitch.setChecked(snapshot.vinyl.simplifiedTitle);
            if (vinylRotationSpeedSeekBar != null) vinylRotationSpeedSeekBar.setProgress(snapshot.vinyl.rotationSpeedPercent - 25);
            suppressSettingsEvents = previousVinylSuppression;
            vinylAlbumSizeSeekBar.setProgress(snapshot.vinyl.albumSizePercent - 70);
        }
        if (vinylRecordSizeSeekBar != null) {
            vinylRecordSizeSeekBar.setProgress(snapshot.vinyl.recordSizePercent - 70);
        }
        if (vinylTonearmSizeSeekBar != null) {
            vinylTonearmSizeSeekBar.setProgress(snapshot.vinyl.tonearmSizePercent - 80);
        }
        rebuildVinylTonearmStyleButtons();
        rebuildVinylTonearmFinishButtons();
        if (vinylAnimationsSwitch != null) {
            suppressSettingsEvents = true;
            vinylAnimationsSwitch.setChecked(snapshot.vinyl.animationsEnabled);
            suppressSettingsEvents = false;
        }
        if (vinylCenterRotationSwitch != null) {
            suppressSettingsEvents = true;
            vinylCenterRotationSwitch.setChecked(snapshot.vinyl.centerRotationEnabled);
            suppressSettingsEvents = false;
        }
        if (vinylLyricsSwitch != null) {
            suppressSettingsEvents = true;
            vinylLyricsSwitch.setChecked(snapshot.vinyl.lyricsEnabled);
            suppressSettingsEvents = false;
        }
        if (metadataTranslationSwitch != null) {
            suppressSettingsEvents = true;
            metadataTranslationSwitch.setChecked(snapshot.metadataTranslationEnabled);
            suppressSettingsEvents = false;
        }
        if (japaneseFuriganaSwitch != null) {
            suppressSettingsEvents = true;
            japaneseFuriganaSwitch.setChecked(snapshot.japaneseFuriganaEnabled);
            suppressSettingsEvents = false;
        }
        if (culturalAnnotationsSwitch != null) {
            suppressSettingsEvents = true;
            culturalAnnotationsSwitch.setChecked(snapshot.culturalAnnotationsEnabled);
            suppressSettingsEvents = false;
        }
        rebuildCulturalAnnotationFontButtons();
        rebuildCulturalAnnotationVinylFontButtons();
        if (culturalAnnotationFontSizeSeekBar != null) {
            culturalAnnotationFontSizeSeekBar.setProgress(snapshot.culturalAnnotationsFontSize - 10);
        }
        if (culturalAnnotationFontWeightSeekBar != null) {
            culturalAnnotationFontWeightSeekBar.setProgress(snapshot.culturalAnnotationsFontWeight / 100 - 1);
        }
        if (culturalAnnotationOpacitySeekBar != null) {
            culturalAnnotationOpacitySeekBar.setProgress(snapshot.culturalAnnotationsOpacity - 20);
        }
        if (culturalAnnotationVinylFontSizeSeekBar != null) {
            culturalAnnotationVinylFontSizeSeekBar.setProgress(snapshot.culturalAnnotationsVinylFontSize - 10);
        }
        if (culturalAnnotationVinylFontWeightSeekBar != null) {
            culturalAnnotationVinylFontWeightSeekBar.setProgress(snapshot.culturalAnnotationsVinylFontWeight / 100 - 1);
        }
        if (culturalAnnotationVinylOpacitySeekBar != null) {
            culturalAnnotationVinylOpacitySeekBar.setProgress(snapshot.culturalAnnotationsVinylOpacity - 20);
        }
        if (autoInstrumentalBreakSwitch != null) {
            suppressSettingsEvents = true;
            autoInstrumentalBreakSwitch.setChecked(snapshot.autoInstrumentalBreakEnabled);
            suppressSettingsEvents = false;
        }
        if (interludeLabelsSwitch != null) {
            suppressSettingsEvents = true;
            interludeLabelsSwitch.setChecked(snapshot.interludeLabelsEnabled);
            suppressSettingsEvents = false;
        }
        if (syncedLyricsKaraokeSwitch != null) {
            suppressSettingsEvents = true;
            syncedLyricsKaraokeSwitch.setChecked(snapshot.syncedLyricsKaraokeAnimationEnabled);
            suppressSettingsEvents = false;
        }
        if (karaokeBounceSwitch != null) {
            suppressSettingsEvents = true;
            karaokeBounceSwitch.setChecked(snapshot.karaokeBounceEffectEnabled);
            suppressSettingsEvents = false;
        }
        if (karaokeMotionStyleRow != null) {
            karaokeMotionStyleRow.setValue(ui("karaoke.motion." + aiLyricsSettings.karaokeMotionStyle()));
        }
        if (pronunciationFillSwitch != null && aiLyricsSettings != null) {
            suppressSettingsEvents = true;
            pronunciationFillSwitch.setChecked(aiLyricsSettings.pronunciationKaraokeFillEnabled());
            suppressSettingsEvents = false;
        }
        if (syncedPronunciationSwitch != null && aiLyricsSettings != null) {
            suppressSettingsEvents = true;
            syncedPronunciationSwitch.setChecked(aiLyricsSettings.syncedPronunciationEnabled());
            suppressSettingsEvents = false;
        }
        rebuildKaraokeDisplayGranularityButtons(snapshot.karaokeDisplayGranularity);
        if (lyricsProviderSettings != null) {
            LyricsProviderSettings.Snapshot providerSettings = lyricsProviderSettings.snapshot();
            if (preferLyricsTypeFirstSwitch != null) {
                suppressSettingsEvents = true;
                preferLyricsTypeFirstSwitch.setChecked(providerSettings.typeFirst);
                suppressSettingsEvents = false;
            }
            if (preferSyncDataProviderSwitch != null) {
                suppressSettingsEvents = true;
                preferSyncDataProviderSwitch.setChecked(providerSettings.preferSyncDataProvider);
                suppressSettingsEvents = false;
            }
            rebuildLyricsProviderSettingsUi();
        }
        if (landscapeAutoHideControlsSwitch != null) {
            suppressSettingsEvents = true;
            landscapeAutoHideControlsSwitch.setChecked(snapshot.landscapeAutoHideControls);
            suppressSettingsEvents = false;
        }
        if (landscapeCenterNoLyricsSwitch != null) {
            suppressSettingsEvents = true;
            landscapeCenterNoLyricsSwitch.setChecked(snapshot.landscapeCenterNoLyrics);
            suppressSettingsEvents = false;
        }
        if (keepScreenOnSwitch != null) {
            suppressSettingsEvents = true;
            keepScreenOnSwitch.setChecked(snapshot.keepScreenOn);
            suppressSettingsEvents = false;
        }
        if (playerCardBackgroundSwitch != null) {
            suppressSettingsEvents = true;
            playerCardBackgroundSwitch.setChecked(aiLyricsSettings.playerCardBackgroundEnabled());
            suppressSettingsEvents = false;
        }
        if (pipShowArtworkSwitch != null) {
            suppressSettingsEvents = true;
            pipShowArtworkSwitch.setChecked(snapshot.pipShowArtwork);
            suppressSettingsEvents = false;
        }
        rebuildPictureInPictureOrientationButtons(snapshot.pipOrientation);
        rebuildPipLyricsAlignmentButtons(snapshot.pipLyricsTextAlignment);
        if (pipLyricsSizeSeekBar != null) {
            suppressSettingsEvents = true;
            int sizePercent = AiLyricsSettings.normalizePipLyricsSizePercent(snapshot.pipLyricsSizePercent);
            pipLyricsSizeSeekBar.setProgress(sizePercent - 50);
            suppressSettingsEvents = false;
        }
        syncAppearanceOptionControls();
        updateBackgroundSettingsUi(snapshot, true);
        rebuildLyricsAlignmentButtons(snapshot.lyricsTextAlignment);
        applyLyricsTextAlignmentSetting(snapshot);
        applyTypographySettings(snapshot);
        syncTypographyControls(snapshot);
        updateSpeakerColorSettingsUi(snapshot);
        applySpeakerColorSettings(snapshot);
        updateProviderButtons();
        refreshSettingsVisibility();
        onSettingsControlChanged();
    }

    private void applyAiSettingsFromUi() {
        applyAiSettingsFromUi(true);
    }

    private void applyAiSettingsFromUi(boolean updateStatus) {
        // Without the fields there is nothing to read, and empty text would erase the stored key.
        if (aiLyricsSettings == null || apiKeysInput == null) {
            return;
        }
        aiLyricsSettings.setProviderProfile(
                openProviderSnapshot().provider.id,
                textOf(apiKeysInput),
                textOf(baseUrlInput),
                textOf(modelInput),
                parseInt(textOf(maxTokensInput), 16000),
                parseFloat(textOf(temperatureInput), 0.3f)
        );
        applyBackgroundSettings(aiLyricsSettings.snapshot());
        if (updateStatus && aiSettingsStatusView != null) {
            aiSettingsStatusView.setText(ui("toast.settings_saved"));
        }
        if (updateStatus) {
            showSavedToast(ui("toast.settings_saved"));
        }
    }

    private void updatePollinationsAuthUi() {
        if (aiLyricsSettings == null) return;
        AiLyricsSettings.Snapshot snapshot = openProviderSnapshot();
        boolean pollinations = "pollinations".equals(snapshot.provider.id);
        if (pollinationsAuthGroup != null) {
            pollinationsAuthGroup.setVisibility(pollinations ? View.VISIBLE : View.GONE);
        }
        if (!pollinations) {
            return;
        }
        String token = snapshot.pollinationsAccessToken == null ? "" : snapshot.pollinationsAccessToken.trim();
        boolean connected = !token.isEmpty();
        if (pollinationsAuthStatusView != null) {
            if (pollinationsAuthInFlight) {
                pollinationsAuthStatusView.setText(ui("pollinations.status_waiting"));
            } else if (connected) {
                pollinationsAuthStatusView.setText(uiFormat("pollinations.status_connected_format", maskAccessToken(token)));
            } else {
                pollinationsAuthStatusView.setText(ui("pollinations.status_disconnected"));
            }
        }
        if (pollinationsAuthCodeView != null) {
            boolean showCode = pollinationsAuthInFlight && !pollinationsAuthUserCode.trim().isEmpty();
            pollinationsAuthCodeView.setVisibility(showCode ? View.VISIBLE : View.GONE);
            if (showCode) {
                pollinationsAuthCodeView.setText(pollinationsAuthUserCode);
                pollinationsAuthCodeView.setContentDescription(uiFormat("pollinations.user_code_format", pollinationsAuthUserCode));
            }
        }
        if (pollinationsAuthConnectButton != null) {
            pollinationsAuthConnectButton.setEnabled(!pollinationsAuthInFlight);
            pollinationsAuthConnectButton.setAlpha(pollinationsAuthInFlight ? 0.58f : 1f);
            pollinationsAuthConnectButton.setText(pollinationsAuthInFlight
                    ? ui("pollinations.waiting")
                    : connected ? ui("pollinations.reconnect") : ui("pollinations.connect"));
        }
        if (pollinationsAuthOpenButton != null) {
            boolean canOpen = pollinationsAuthInFlight && !pollinationsAuthVerificationUrl.trim().isEmpty();
            pollinationsAuthOpenButton.setEnabled(canOpen);
            pollinationsAuthOpenButton.setAlpha(canOpen ? 1f : 0.42f);
        }
        if (pollinationsAuthDisconnectButton != null) {
            pollinationsAuthDisconnectButton.setEnabled(connected && !pollinationsAuthInFlight);
            pollinationsAuthDisconnectButton.setAlpha(connected && !pollinationsAuthInFlight ? 1f : 0.42f);
        }
        if (pollinationsAuthTestButton != null) {
            boolean canTest = (connected || !textOf(apiKeysInput).isEmpty()) && !pollinationsAuthInFlight;
            pollinationsAuthTestButton.setEnabled(canTest);
            pollinationsAuthTestButton.setAlpha(canTest ? 1f : 0.42f);
        }
    }

    private void startPollinationsLogin() {
        if (aiLyricsSettings == null || pollinationsAuthInFlight) {
            return;
        }
        applyAiSettingsFromUi(false);
        pollinationsAuthInFlight = true;
        pollinationsAuthVerificationUrl = "";
        pollinationsAuthUserCode = "";
        setPollinationsAuthStatus(ui("pollinations.status_requesting"));
        updatePollinationsAuthUi();
        pollinationsAuthExecutor.execute(() -> {
            try {
                PollinationsAuthClient.DeviceCode device = pollinationsAuthClient.requestDeviceCode();
                handler.post(() -> {
                    pollinationsAuthVerificationUrl = device.verificationUrl;
                    pollinationsAuthUserCode = device.userCode;
                    setPollinationsAuthStatus(uiFormat("pollinations.status_code_format", device.userCode));
                    updatePollinationsAuthUi();
                    openPollinationsLoginPage();
                });

                long intervalMs = device.intervalMs;
                while (pollinationsAuthInFlight && System.currentTimeMillis() < device.expiresAtMs) {
                    Thread.sleep(intervalMs);
                    PollinationsAuthClient.TokenPollResult result = pollinationsAuthClient.pollDeviceToken(device.deviceCode);
                    if (result.pending) {
                        if (result.slowDown) {
                            intervalMs += 2_000L;
                        }
                        continue;
                    }
                    handler.post(() -> finishPollinationsLogin(result.accessToken));
                    return;
                }
                throw new IOException("Pollinations login timed out.");
            } catch (Exception error) {
                handler.post(() -> failPollinationsLogin(error));
            }
        });
    }

    private void finishPollinationsLogin(String accessToken) {
        pollinationsAuthInFlight = false;
        pollinationsAuthVerificationUrl = "";
        pollinationsAuthUserCode = "";
        if (aiLyricsSettings == null) {
            return;
        }
        aiLyricsSettings.setPollinationsAccessToken(accessToken);
        updatePollinationsAuthUi();
        if (aiSettingsStatusView != null) {
            aiSettingsStatusView.setText(ui("pollinations.status_saved"));
        }
        appendLog("pollinations auth: connected through device login");
        showSavedToast(ui("pollinations.toast_connected"));
        requestMetadataTranslation(true);
        requestAiLyrics(true);
    }

    private void failPollinationsLogin(Exception error) {
        pollinationsAuthInFlight = false;
        pollinationsAuthVerificationUrl = "";
        pollinationsAuthUserCode = "";
        String detail = error == null || error.getMessage() == null || error.getMessage().trim().isEmpty()
                ? "unknown error"
                : error.getMessage().trim();
        setPollinationsAuthStatus(uiFormat("pollinations.status_failed_format", detail));
        appendLog("pollinations auth failed: " + detail);
        showSavedToast(ui("pollinations.toast_failed"));
        if (aiLyricsSettings != null) {
            updatePollinationsAuthUi();
        }
    }

    private void disconnectPollinationsLogin() {
        pollinationsAuthInFlight = false;
        pollinationsAuthVerificationUrl = "";
        pollinationsAuthUserCode = "";
        if (aiLyricsSettings != null) {
            aiLyricsSettings.clearPollinationsAccessToken();
            updatePollinationsAuthUi();
        }
        setPollinationsAuthStatus(ui("pollinations.status_disconnected"));
        showSavedToast(ui("pollinations.toast_disconnected"));
    }

    private void openPollinationsLoginPage() {
        String url = pollinationsAuthVerificationUrl == null || pollinationsAuthVerificationUrl.trim().isEmpty()
                ? PollinationsAuthClient.AUTH_BASE_URL
                : pollinationsAuthVerificationUrl;
        openExternalUrl(url);
    }

    private void testPollinationsToken() {
        if (aiLyricsSettings == null) {
            return;
        }
        applyAiSettingsFromUi(false);
        String token = firstPollinationsAuthToken(aiLyricsSettings.snapshot());
        if (token.isEmpty()) {
            setPollinationsAuthStatus(ui("pollinations.status_no_token"));
            showSavedToast(ui("status.ai_key_needed"));
            return;
        }
        setPollinationsAuthStatus(ui("pollinations.status_testing"));
        updateExecutor.execute(() -> {
            try {
                PollinationsAuthClient.KeyInfo info = pollinationsAuthClient.fetchKeyInfo(token);
                handler.post(() -> {
                    String type = info.type.trim().isEmpty() ? "API" : info.type.trim();
                    String expires = info.expiresInSeconds > 0L
                            ? " · " + uiFormat("pollinations.expires_days_format", Math.max(1L, (info.expiresInSeconds + 86_399L) / 86_400L))
                            : "";
                    setPollinationsAuthStatus((info.valid ? ui("pollinations.status_valid") : ui("pollinations.status_invalid"))
                            + " · " + type + expires);
                    showSavedToast(info.valid ? ui("pollinations.toast_valid") : ui("pollinations.toast_failed"));
                });
            } catch (Exception error) {
                handler.post(() -> {
                    String detail = error.getMessage() == null ? "unknown error" : error.getMessage().trim();
                    setPollinationsAuthStatus(uiFormat("pollinations.status_failed_format", detail));
                    showSavedToast(ui("pollinations.toast_failed"));
                });
            }
        });
    }

    private String firstPollinationsAuthToken(AiLyricsSettings.Snapshot snapshot) {
        if (snapshot == null) {
            return "";
        }
        String loginToken = snapshot.pollinationsAccessToken == null ? "" : snapshot.pollinationsAccessToken.trim();
        if (!loginToken.isEmpty()) {
            return loginToken;
        }
        String manual = snapshot.apiKeys == null ? "" : snapshot.apiKeys.trim();
        if (manual.isEmpty()) {
            return "";
        }
        if (manual.startsWith("[")) {
            int firstQuote = manual.indexOf('"');
            int secondQuote = firstQuote < 0 ? -1 : manual.indexOf('"', firstQuote + 1);
            if (firstQuote >= 0 && secondQuote > firstQuote) {
                return manual.substring(firstQuote + 1, secondQuote).trim();
            }
        }
        String[] pieces = manual.split("[\\n,]");
        return pieces.length == 0 ? "" : pieces[0].trim();
    }

    private void setPollinationsAuthStatus(String message) {
        String value = message == null ? "" : message;
        if (pollinationsAuthStatusView != null) {
            pollinationsAuthStatusView.setText(value);
        }
        if (aiSettingsStatusView != null && !value.trim().isEmpty()) {
            aiSettingsStatusView.setText(value);
        }
    }

    private String maskAccessToken(String token) {
        String value = token == null ? "" : token.trim();
        if (value.length() <= 12) {
            return ui("pollinations.configured");
        }
        return value.substring(0, 5) + "..." + value.substring(value.length() - 4);
    }

    private void applySpotifySettingsFromUi() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        saveSpotifyCredentials(textOf(spotifyClientIdInput), textOf(spotifyClientSecretInput), true);
    }

    private void applySpotifySetupFromRequiredPanel() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        rememberSpotifySetupDraft();
        saveSpotifyCredentials(textOf(spotifySetupClientIdInput), textOf(spotifySetupClientSecretInput), true);
    }

    private boolean saveSpotifyCredentials(String nextClientId, String nextClientSecret, boolean reloadOnChange) {
        if (IvLyricsBridge.isEmbedded(this)) return false;
        if (aiLyricsSettings == null) {
            return false;
        }
        if (spotifyCredentialsValidationInFlight) {
            showSavedToast(ui("toast.spotify_checking"));
            return false;
        }
        AiLyricsSettings.Snapshot before = aiLyricsSettings.snapshot();
        String clientId = nextClientId == null ? "" : nextClientId.trim();
        String clientSecret = nextClientSecret == null ? "" : nextClientSecret.trim();
        if (clientId.isEmpty() || clientSecret.isEmpty()) {
            String message = ui("toast.spotify_missing");
            setSpotifyValidationStatus(message);
            showSavedToast(message);
            return false;
        }
        if (lyricsRepository == null) {
            setSpotifyValidationStatus(uiFormat("spotify.status_invalid_format", ui("spotify.error.repository_unavailable")));
            showSavedToast(ui("toast.spotify_invalid"));
            return false;
        }

        spotifyCredentialsValidationInFlight = true;
        setSpotifyValidationStatus(ui("spotify.status_checking"));
        showSavedToast(ui("toast.spotify_checking"));
        lyricsRepository.validateSpotifyCredentials(
                clientId,
                clientSecret,
                new LyricsRepository.SpotifyTokenValidationCallback() {
                    @Override
                    public void onSpotifyTokenValidated(long expiresInSeconds) {
                        finishSpotifyCredentialsSave(before, clientId, clientSecret, reloadOnChange);
                    }

                    @Override
                    public void onSpotifyTokenValidationFailed(String message) {
                        spotifyCredentialsValidationInFlight = false;
                        String detail = message == null || message.trim().isEmpty()
                                ? "unknown error"
                                : message.trim();
                        setSpotifyValidationStatus(uiFormat("spotify.status_invalid_format", detail));
                        showSavedToast(ui("toast.spotify_invalid"));
                    }

                    @Override
                    public void onSpotifyTokenValidationLog(String message) {
                        appendLog(message);
                    }
                }
        );
        return false;
    }

    private void finishSpotifyCredentialsSave(
            AiLyricsSettings.Snapshot before,
            String clientId,
            String clientSecret,
            boolean reloadOnChange
    ) {
        spotifyCredentialsValidationInFlight = false;
        boolean changed = before == null
                || !before.spotifyClientId.equals(clientId)
                || !before.spotifyClientSecret.equals(clientSecret);
        aiLyricsSettings.setSpotifyApiCredentials(clientId, clientSecret);
        onboardingClientIdDraft = clientId;
        onboardingClientSecretDraft = clientSecret;
        AiLyricsSettings.Snapshot after = aiLyricsSettings.snapshot();
        if (lyricsRepository != null && changed) {
            lyricsRepository.clearCache();
        }
        populateSpotifyCredentialInputs(after);
        setSpotifyValidationStatus(ui("spotify.status_configured"));
        updateSpotifySetupGate(true);
        if (changed && reloadOnChange) {
            appendLog("spotify api settings changed: token verified, credentials saved, lyrics cache cleared");
            reloadCurrentLyricsFromSettings();
        }
        showSavedToast(ui("toast.spotify_saved"));
    }

    private void setSpotifyValidationStatus(String message) {
        String value = message == null ? "" : message;
        onboardingValidationStatus = value;
        updateOnboardingActionState();
        if (spotifySetupStatusView != null) {
            spotifySetupStatusView.setText(value);
        }
        if (aiSettingsStatusView != null) {
            aiSettingsStatusView.setText(value);
        }
    }

    private void populateSpotifyCredentialInputs(AiLyricsSettings.Snapshot snapshot) {
        String clientId = snapshot == null ? "" : snapshot.spotifyClientId;
        String clientSecret = snapshot == null ? "" : snapshot.spotifyClientSecret;
        if (spotifyClientIdInput != null) {
            spotifyClientIdInput.setText(clientId);
        }
        if (spotifyClientSecretInput != null) {
            spotifyClientSecretInput.setText(clientSecret);
        }
        if (spotifySetupClientIdInput != null) {
            spotifySetupClientIdInput.setText(onboardingClientIdDraft == null ? clientId : onboardingClientIdDraft);
        }
        if (spotifySetupClientSecretInput != null) {
            spotifySetupClientSecretInput.setText(onboardingClientSecretDraft == null ? clientSecret : onboardingClientSecretDraft);
        }
        if (spotifySetupStatusView != null) {
            spotifySetupStatusView.setText(onboardingValidationStatus != null ? onboardingValidationStatus
                    : snapshot != null && snapshot.hasSpotifyApiCredentials() ? ui("spotify.status_configured") : "");
        }
    }

    private void reloadCurrentLyricsFromSettings() {
        TrackSnapshot snapshot = currentTrack;
        if (snapshot == null || !snapshot.hasUsableMetadata() || lyricsRepository == null) {
            showCurrentTrackReloadLoading(null);
            NowPlayingService.requestRefresh(this);
            return;
        }
        showCurrentTrackReloadLoading(snapshot);
        lyricsRepository.forgetMissingLyrics(snapshot.stableKey());
        currentLyricsKey = "";
        resetWordSyncState();
        currentArtworkKey = "";
        currentArtworkFromSpotify = false;
        onNowPlayingChanged(snapshot);
        NowPlayingService.requestRefresh(this);
    }

    private void clearCurrentLyricsCacheFromSettings() {
        TrackSnapshot snapshot = currentTrack;
        if (snapshot == null || !snapshot.hasUsableMetadata()) {
            showSavedToast(ui("toast.current_track_missing"));
            return;
        }
        String key = snapshot.stableKey();
        if (lyricsRepository != null) {
            lyricsRepository.clearCacheForTrack(key);
            lyricsRepository.clearSyncDataCacheForIsrc(nonEmpty(
                    currentBaseLyricsResult == null ? "" : currentBaseLyricsResult.isrc,
                    nonEmpty(currentResolvedIsrc, snapshot.isrc)
            ));
        }
        if (youtubeBackgroundRepository != null) {
            youtubeBackgroundRepository.clearCacheForIsrc(nonEmpty(
                    currentBaseLyricsResult == null ? "" : currentBaseLyricsResult.isrc,
                    nonEmpty(currentResolvedIsrc, snapshot.isrc)
            ));
        }
        if (aiLyricsRepository != null) {
            aiLyricsRepository.clearTrackCache(key);
        }
        if (furiganaRepository != null) {
            furiganaRepository.clearTrackCache(key);
        }
        translatedTrackTitle = "";
        translatedTrackArtist = "";
        appendLog("lyrics cache cleared: current track / title=\"" + snapshot.title + "\" / artist=\"" + snapshot.artist + "\"");
        if (aiSettingsStatusView != null) {
            aiSettingsStatusView.setText(ui("toast.current_cache_cleared"));
        }
        showSavedToast(ui("toast.current_cache_cleared"));
        reloadCurrentLyricsFromSettings();
    }

    private void clearAllLyricsCacheFromSettings() {
        if (lyricsRepository != null) {
            lyricsRepository.clearCache();
        }
        if (aiLyricsRepository != null) {
            aiLyricsRepository.clearCache();
        }
        if (furiganaRepository != null) {
            furiganaRepository.clearCache();
        }
        if (youtubeBackgroundRepository != null) {
            youtubeBackgroundRepository.clearCache();
        }
        translatedTrackTitle = "";
        translatedTrackArtist = "";
        appendLog("lyrics cache cleared: all tracks");
        if (aiSettingsStatusView != null) {
            aiSettingsStatusView.setText(ui("toast.all_cache_cleared"));
        }
        showSavedToast(ui("toast.all_cache_cleared"));
        reloadCurrentLyricsFromSettings();
    }

    private void showCurrentTrackReloadLoading(TrackSnapshot snapshot) {
        spotifySetupRequired = false;
        aiLyricsGenerating = false;
        lyricsLoadingProviderName = "";
        pendingSeekPositionMs = -1L;
        currentLyricsResult = LyricsResult.loading(lyricsLoadingText());
        currentBaseLyricsResult = currentLyricsResult;
        currentFuriganaResult = null;
        currentFuriganaKey = "";
        currentCulturalAnnotations = Collections.emptyList();
        currentCulturalAnnotationRequestKey = "";
        setCulturalAnnotationsLoading(false);
        currentTrackSyncOffsetMs = snapshot == null || aiLyricsSettings == null
                ? 0
                : aiLyricsSettings.trackSyncOffsetMs(snapshot.stableKey());
        currentVideoSyncOffsetMs = snapshot == null || aiLyricsSettings == null
                ? 0
                : aiLyricsSettings.trackVideoSyncOffsetMs(snapshot.stableKey());
        sourceView.setText(lyricsLoadingText());
        statusView.setText(ui("status.reload_after_spotify"));
        setLyricsTrackDurationOnViews(snapshot == null ? 0L : snapshot.durationMs);
        setLyricsResultOnViews(currentLyricsResult);
        setLyricsSupplementLoading(false, false);
        updateLyricPreview(snapshot == null ? 0L : currentLyricsPlaybackPosition(snapshot));
    }

    private void showSavedToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        // Some changes are only confirmed here: keep the live preview in step with them.
        onSettingsControlChanged();
    }

    private void maybeStartAutomaticUpdateCheck() {
        if (IvLyricsBridge.isEmbedded(this) || DistributionChannel.isGooglePlay(this)) return;
        if (automaticUpdateCheckStarted || !isInitialSetupComplete()) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE);
        long now = System.currentTimeMillis();
        long last = prefs.getLong(KEY_LAST_AUTO_UPDATE_CHECK_MS, 0L);
        if (now - last < AUTO_UPDATE_CHECK_INTERVAL_MS) {
            return;
        }
        automaticUpdateCheckStarted = true;
        prefs.edit().putLong(KEY_LAST_AUTO_UPDATE_CHECK_MS, now).apply();
        handler.postDelayed(() -> checkForUpdates(false), 1_600L);
    }

    private void checkForUpdates(boolean manual) {
        if (IvLyricsBridge.isEmbedded(this) || DistributionChannel.isGooglePlay(this)) return;
        if (updateChecker == null) {
            setUpdateStatus(uiFormat("update.status_failed_format", ui("spotify.error.repository_unavailable")));
            return;
        }
        if (updateCheckInFlight) {
            if (manual) {
                showSavedToast(ui("toast.update_checking"));
            }
            return;
        }
        updateCheckInFlight = true;
        setUpdateStatus(ui("update.status_checking"));
        if (manual) {
            showSavedToast(ui("toast.update_checking"));
        }
        updateChecker.checkLatest(new UpdateChecker.Callback() {
            @Override
            public void onUpdateChecked(UpdateChecker.UpdateInfo info) {
                updateCheckInFlight = false;
                if (info == null) {
                    onUpdateCheckFailed("empty response");
                    return;
                }
                pendingUpdateInfo = info;
                if (info.updateAvailable) {
                    String version = info.latestDisplayVersion();
                    setUpdateStatus(uiFormat("update.status_available_format", version));
                    if (manual) {
                        showSavedToast(uiFormat("toast.update_available_format", version));
                    }
                    showUpdateAvailableDialog(info);
                    return;
                }
                setUpdateStatus(uiFormat("update.status_latest_format", info.currentVersionName));
                if (manual) {
                    showSavedToast(ui("toast.update_latest"));
                }
            }

            @Override
            public void onUpdateCheckFailed(String message) {
                updateCheckInFlight = false;
                String detail = message == null || message.trim().isEmpty() ? "unknown error" : message.trim();
                setUpdateStatus(uiFormat("update.status_failed_format", detail));
                appendLog("update check failed: " + detail);
                if (manual) {
                    showSavedToast(ui("toast.update_failed"));
                }
            }
        });
    }

    private void setUpdateStatus(String message) {
        if (updateStatusView != null) {
            updateStatusView.setText(message == null ? "" : message);
        }
        if (aiSettingsStatusView != null && message != null && !message.trim().isEmpty()) {
            aiSettingsStatusView.setText(message);
        }
    }

    private void showUpdateAvailableDialog(UpdateChecker.UpdateInfo info) {
        if (IvLyricsBridge.isEmbedded(this)) return;
        if (isFinishing() || info == null) {
            return;
        }
        SettingsKit kit = newSettingsKit(settingsPalette());
        SettingsSheet sheet = new SettingsSheet(this, kit, ui("update.dialog_title"),
                kit.steps(java.util.Arrays.asList(info.currentVersionName, info.latestDisplayVersion())));
        LinearLayout notes = sheet.body();
        notes.setPaddingRelative(dp(24), 0, dp(24), dp(4));
        List<ReleaseNotes.Block> blocks = ReleaseNotes.parse(info.releaseNotes, aiLyricsSettings.snapshot().uiLang);
        if (blocks.isEmpty()) {
            notes.addView(kit.text(ui("update.dialog_message_no_notes"), 15f, kit.p.text2, kit.regular), matchWrap());
        }
        for (ReleaseNotes.Block block : blocks) {
            boolean first = notes.getChildCount() == 0;
            if (block.kind == ReleaseNotes.HEADING) {
                TextView heading = kit.text(block.text, 13.5f, kit.p.text3, kit.semi);
                SettingsKit.heading(heading);
                notes.addView(heading, topMargin(matchWrap(), dp(first ? 0 : 24)));
                continue;
            }
            if (!block.title.isEmpty()) {
                TextView title = kit.text(block.title, 15.5f, kit.p.text, kit.semi);
                title.setLineSpacing(dp(4), 1f);
                notes.addView(title, topMargin(matchWrap(), dp(first ? 0 : 14)));
            }
            if (!block.text.isEmpty()) {
                TextView text = kit.text(block.text, 14.5f, kit.p.text2, kit.regular);
                text.setLineSpacing(dp(5), 1f);
                notes.addView(text, topMargin(matchWrap(), dp(first ? 0 : block.title.isEmpty() ? 12 : 5)));
            }
        }
        // Notes that are not in the language of the app keep the side they are read from.
        for (int index = 0; index < notes.getChildCount(); index++) {
            notes.getChildAt(index).setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
        }
        sheet.setActions(ui("update.later"), ui("update.download"), false, () -> {
            sheet.dismiss();
            downloadUpdateApk(info);
        });
        sheet.addAction(ui("update.open_release"), SettingsKit.BUTTON_TEXT, () -> openUpdateReleasePage(info));
        sheet.show();
    }

    private void downloadUpdateApk(UpdateChecker.UpdateInfo info) {
        if (IvLyricsBridge.isEmbedded(this)) return;
        if (info == null || info.apkDownloadUrl.isEmpty()) {
            openUpdateReleasePage(info);
            return;
        }
        if (updateDownloadInFlight) {
            return;
        }
        if (!canRequestPackageInstalls()) {
            pendingUpdateInfo = info;
            setUpdateStatus(ui("update.install_failed"));
            openInstallPermissionSettings();
            return;
        }
        updateDownloadInFlight = true;
        pendingUpdateInfo = info;
        String fileName = info.apkName.isEmpty()
                ? "ivLyrics-Android-" + info.latestDisplayVersion() + ".apk"
                : info.apkName;
        setUpdateStatus(uiFormat("update.download_started_format", fileName));
        showSavedToast(uiFormat("update.download_started_format", fileName));
        updateExecutor.execute(() -> downloadAndInstallUpdate(info, fileName));
    }

    private void downloadAndInstallUpdate(UpdateChecker.UpdateInfo info, String fileName) {
        if (IvLyricsBridge.isEmbedded(this)) return;
        File apkFile = null;
        try {
            File updatesDir = new File(getCacheDir(), "updates");
            if (!updatesDir.exists() && !updatesDir.mkdirs()) {
                throw new IOException("Could not create update cache");
            }
            deleteOldUpdateApks(updatesDir);
            apkFile = new File(updatesDir, sanitizeApkFileName(fileName));
            downloadUpdateToFile(info, apkFile, fileName);
            UpdatePackageVerifier.verify(getApplicationContext(), apkFile, info);
            postUpdateStatus(ui("update.download_complete"));
            stageUpdateInstall(apkFile, info);
        } catch (Exception error) {
            postAppendLog("update download/install failed: " + error.getMessage());
            handler.post(() -> {
                setUpdateStatus(ui("update.install_failed"));
                showSavedToast(ui("update.install_failed"));
            });
        } finally {
            deleteQuietly(apkFile);
            handler.post(() -> updateDownloadInFlight = false);
        }
    }

    private void downloadUpdateToFile(
            UpdateChecker.UpdateInfo info,
            File target,
            String displayName
    ) throws IOException {
        HttpURLConnection connection = null;
        try {
            URL releaseUrl = UpdatePackageVerifier.requireReleaseAssetUrl(info.apkDownloadUrl);
            connection = (HttpURLConnection) releaseUrl.openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(30_000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/vnd.android.package-archive,*/*");
            connection.setRequestProperty("User-Agent", "ivLyrics-Android/" + currentAppVersionName());
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code);
            }
            UpdatePackageVerifier.requireTrustedDownloadUrl(connection.getURL());
            long total = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                    ? connection.getContentLengthLong()
                    : connection.getContentLength();
            if (info.apkSize <= 0L || (total > 0L && total != info.apkSize)) {
                throw new IOException("Update APK size does not match release metadata");
            }
            try (InputStream input = connection.getInputStream();
                 OutputStream output = new FileOutputStream(target)) {
                byte[] buffer = new byte[32 * 1024];
                long written = 0L;
                int lastPercent = -1;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    written += read;
                    if (written > info.apkSize) {
                        throw new IOException("Update APK exceeded its declared size");
                    }
                    if (total > 0L) {
                        int percent = (int) Math.min(100L, (written * 100L) / total);
                        if (percent != lastPercent && (percent == 100 || percent - lastPercent >= 4)) {
                            lastPercent = percent;
                            postUpdateStatus(uiFormat("update.download_started_format", displayName) + " · " + percent + "%");
                        }
                    }
                }
                if (written != info.apkSize) {
                    throw new IOException("Update APK size does not match release metadata");
                }
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private void stageUpdateInstall(File apkFile, UpdateChecker.UpdateInfo info) throws IOException {
        if (IvLyricsBridge.isEmbedded(this)) return;
        if (apkFile == null || !apkFile.exists() || apkFile.length() <= 0L) {
            throw new IOException("Downloaded APK is empty");
        }
        PackageInstaller installer = getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL
        );
        params.setAppPackageName(getPackageName());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        }
        int sessionId = installer.createSession(params);
        boolean committed = false;
        try (PackageInstaller.Session session = installer.openSession(sessionId)) {
            try (InputStream input = new FileInputStream(apkFile);
                 OutputStream output = session.openWrite(apkFile.getName(), 0L, apkFile.length())) {
                byte[] buffer = new byte[32 * 1024];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                }
                session.fsync(output);
            }

            Intent callback = new Intent(this, UpdateInstallResultReceiver.class);
            callback.setAction(UpdateInstallResultReceiver.ACTION_UPDATE_INSTALL_RESULT);
            callback.putExtra("version", info == null ? "" : info.latestDisplayVersion());
            callback.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags |= PendingIntent.FLAG_MUTABLE;
            }
            PendingIntent pendingIntent = PendingIntent.getBroadcast(this, sessionId, callback, flags);
            session.commit(pendingIntent.getIntentSender());
            committed = true;
        } finally {
            if (!committed) {
                installer.abandonSession(sessionId);
            }
        }
    }

    private boolean canRequestPackageInstalls() {
        if (IvLyricsBridge.isEmbedded(this)) return false;
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getPackageManager().canRequestPackageInstalls();
    }

    private void openInstallPermissionSettings() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        try {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())
            );
            startActivity(intent);
        } catch (ActivityNotFoundException error) {
            try {
                startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            } catch (ActivityNotFoundException ignored) {
            }
        }
    }

    private void postUpdateStatus(String message) {
        handler.post(() -> setUpdateStatus(message));
    }

    private void postAppendLog(String message) {
        handler.post(() -> appendLog(message));
    }

    private String sanitizeApkFileName(String fileName) {
        String value = fileName == null ? "" : fileName.trim();
        if (value.isEmpty()) {
            value = "ivLyrics-update.apk";
        }
        value = value.replaceAll("[^A-Za-z0-9._-]", "_");
        return value.toLowerCase(Locale.ROOT).endsWith(".apk") ? value : value + ".apk";
    }

    private void deleteOldUpdateApks(File directory) {
        if (directory == null || !directory.isDirectory()) {
            return;
        }
        File[] files = directory.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file != null && file.isFile() && file.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                deleteQuietly(file);
            }
        }
    }

    private void deleteQuietly(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        try {
            if (!file.delete()) {
                postAppendLog("update cache cleanup skipped: " + file.getName());
            }
        } catch (SecurityException ignored) {
        }
    }

    private String currentAppVersionName() {
        try {
            String versionName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return versionName == null ? "" : versionName;
        } catch (Exception ignored) {
            return "";
        }
    }

    private void openUpdateReleasePage(UpdateChecker.UpdateInfo info) {
        String url = info == null || info.releaseUrl.isEmpty()
                ? "https://github.com/ivLis-Studio/ivLyrics-Android/releases"
                : info.releaseUrl;
        openExternalUrl(url);
    }

    private void openExternalUrl(String url) {
        String safeUrl = url == null ? "" : url.trim();
        if (safeUrl.isEmpty()) {
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)));
        } catch (ActivityNotFoundException error) {
            showSavedToast(ui("update.install_failed"));
        }
    }

    private void showTmiForCurrentTrack(boolean bypassCache) {
        TrackSnapshot snapshot = currentTrack != null ? currentTrack : NowPlayingService.getLatestSnapshot();
        if (snapshot == null || !snapshot.hasUsableMetadata() || snapshot.isSpotifyDjSegment()) {
            showSavedToast(ui("toast.current_track_missing"));
            return;
        }
        if (aiLyricsRepository == null || aiLyricsSettings == null) {
            return;
        }
        AiLyricsSettings.Snapshot settings = aiLyricsSettings.snapshot().forResearch();
        if (settings.hasApiKey() && settings.hasModel() && !hasResearchTokenConsent()) {
            showResearchTokenConsentDialog(bypassCache);
            return;
        }
        String trackKey = snapshot.stableKey();
        boolean sameRequest = trackKey.equals(currentTmiRequestKey);
        currentTmiRequestKey = trackKey;
        if (researchSheet == null || !sameRequest) {
            showResearchSheet(snapshot);
            if (researchSheet == null) return;
        }

        if (sameRequest && tmiRequestInFlight && !bypassCache) {
            if (currentTmiInfo != null) researchSheet.showInfo(currentTmiInfo, true);
            else showResearchLoading();
            return;
        }

        currentTmiInfo = null;
        showResearchLoading();
        if (!settings.hasApiKey()) {
            researchSheet.showError(ui("tmi.require_key"));
            return;
        }
        if (!settings.hasModel()) {
            researchSheet.showError(ui("status.ai_model_needed"));
            return;
        }
        tmiRequestInFlight = true;
        aiLyricsRepository.loadTmi(snapshot, currentBaseLyricsResult, settings, bypassCache, this);
    }

    private boolean hasResearchTokenConsent() {
        return getSharedPreferences(RESEARCH_PREFS, MODE_PRIVATE)
                .getBoolean(KEY_RESEARCH_TOKEN_CONSENT_V1, false);
    }

    private void rememberResearchTokenConsent() {
        getSharedPreferences(RESEARCH_PREFS, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_RESEARCH_TOKEN_CONSENT_V1, true)
                .apply();
    }

    private void showResearchTokenConsentDialog(boolean bypassCache) {
        if (isFinishing() || researchTokenConsentDialog != null) {
            return;
        }
        SettingsKit kit = newSettingsKit(settingsPalette());
        SettingsSheet sheet = new SettingsSheet(this, kit,
                ui("research.token_consent_title"), ui("research.token_consent_body"));
        LinearLayout.LayoutParams noteParams = topMargin(matchWrap(), dp(4));
        noteParams.setMargins(dp(20), dp(4), dp(20), 0);
        sheet.body().addView(kit.note(ui("research.token_consent_note"), SettingsKit.TONE_WARN), noteParams);
        sheet.setActions(ui("button.close"), ui("research.token_consent_agree"), false, () -> {
            rememberResearchTokenConsent();
            sheet.dismiss();
            showTmiForCurrentTrack(bypassCache);
        });
        researchTokenConsentDialog = sheet;
        sheet.setOnDismissListener(ignored -> {
            if (researchTokenConsentDialog == sheet) researchTokenConsentDialog = null;
        });
        sheet.show();
    }

    private void dismissResearchTokenConsentDialog() {
        if (researchTokenConsentDialog != null) {
            researchTokenConsentDialog.dismiss();
        }
        researchTokenConsentDialog = null;
    }

    private void showResearchSheet(TrackSnapshot snapshot) {
        dismissResearchSheet();
        if (isFinishing()) return;
        Bitmap cover = currentArtworkBitmap != null ? currentArtworkBitmap : snapshot.artwork;
        ResearchSheet sheet = new ResearchSheet(this, newSettingsKit(settingsPalette()), new ResearchSheet.Host() {
            @Override public String ui(String key) { return BaseLyricsActivity.this.ui(key); }
            @Override public void open(String url) { openExternalUrl(url); }
            @Override public void regenerate() { showTmiForCurrentTrack(true); }
            @Override public void loadPicture(String url, ResearchSheet.PictureListener listener) {
                loadResearchPicture(url, listener);
            }
        }, snapshot.title, snapshot.artist, cover);
        researchSheet = sheet;
        sheet.setOnDismissListener(ignored -> {
            if (researchSheet == sheet) researchSheet = null;
        });
        sheet.show();
    }

    private void showResearchLoading() {
        researchSheet.showLoading(aiProviderLoadingText("tmi.loading_provider_format", "tmi.loading"));
    }

    private void dismissResearchSheet() {
        ResearchSheet sheet = researchSheet;
        researchSheet = null;
        if (sheet != null) sheet.dismiss();
    }

    private void loadResearchPicture(String rawUrl, ResearchSheet.PictureListener listener) {
        if (rawUrl == null || rawUrl.trim().isEmpty() || researchMediaExecutor.isShutdown()) return;
        researchMediaExecutor.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(rawUrl.trim());
                if (!"https".equalsIgnoreCase(url.getProtocol()) && !"http".equalsIgnoreCase(url.getProtocol())) return;
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(8_000);
                connection.setReadTimeout(12_000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("Accept", "image/*");
                if (connection.getResponseCode() < 200 || connection.getResponseCode() >= 300) return;
                int contentLength = connection.getContentLength();
                if (contentLength > 12 * 1024 * 1024) return;
                byte[] bytes;
                try (InputStream input = connection.getInputStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[8192];
                    int total = 0;
                    int read;
                    while ((read = input.read(buffer)) >= 0) {
                        total += read;
                        if (total > 12 * 1024 * 1024) return;
                        output.write(buffer, 0, read);
                    }
                    bytes = output.toByteArray();
                }
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 1;
                int maxDimension = Math.max(bounds.outWidth, bounds.outHeight);
                while (maxDimension / options.inSampleSize > 1600) options.inSampleSize *= 2;
                Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                if (bitmap == null) return;
                handler.post(() -> {
                    if (!isFinishing()) listener.onPicture(bitmap);
                });
            } catch (Exception ignored) {
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private void maybeShowLyricsMetaTip() {
        if (isLandscapeLayout()
                || !lyricsPageVisible
                || lyricsTitleView == null
                || lyricsArtistView == null
                || lyricsMetaTipAlreadyShown()
                || lyricsLanguageSettingsVisible) {
            return;
        }
        handler.postDelayed(this::showLyricsMetaTipIfNeeded, 220L);
    }

    private void showLyricsMetaTipIfNeeded() {
        if (isLandscapeLayout()
                || !lyricsPageVisible
                || lyricsArtistView == null
                || !lyricsArtistView.isShown()
                || lyricsMetaTipAlreadyShown()
                || lyricsLanguageSettingsVisible
                || (lyricsMetaTipPopup != null && lyricsMetaTipPopup.isShowing())) {
            return;
        }

        TextView tip = label(ui("lyrics.menu_tip"), 12f, Color.WHITE, AppFonts.semiBold(this));
        tip.setLineSpacing(dp(2), 1f);
        tip.setPadding(dp(13), dp(10), dp(13), dp(10));
        tip.setBackground(roundDrawable(Color.argb(232, 18, 20, 30), dp(13)));
        tip.setOnClickListener(view -> dismissLyricsMetaTip());

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int popupWidth = Math.max(dp(210), Math.min(dp(278), screenWidth - dp(48)));
        PopupWindow popup = new PopupWindow(
                tip,
                popupWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                false
        );
        popup.setOutsideTouchable(false);
        popup.setTouchable(true);
        popup.setClippingEnabled(true);
        popup.setBackgroundDrawable(roundDrawable(Color.TRANSPARENT, 0f));
        popup.setOnDismissListener(() -> {
            if (lyricsMetaTipPopup == popup) {
                lyricsMetaTipPopup = null;
            }
        });
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            popup.setElevation(dp(10));
        }

        try {
            lyricsMetaTipPopup = popup;
            popup.showAsDropDown(lyricsArtistView, 0, dp(7), Gravity.START);
            markLyricsMetaTipShown();
            handler.postDelayed(() -> {
                if (lyricsMetaTipPopup == popup && popup.isShowing()) {
                    popup.dismiss();
                }
            }, 5_200L);
        } catch (RuntimeException ignored) {
            lyricsMetaTipPopup = null;
        }
    }

    private boolean lyricsMetaTipAlreadyShown() {
        return getSharedPreferences(UI_HINTS_PREFS, MODE_PRIVATE)
                .getBoolean(KEY_LYRICS_META_MENU_TIP_SHOWN, false);
    }

    private void markLyricsMetaTipShown() {
        SharedPreferences prefs = getSharedPreferences(UI_HINTS_PREFS, MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_LYRICS_META_MENU_TIP_SHOWN, true).apply();
    }

    private void dismissLyricsMetaTip() {
        if (lyricsMetaTipPopup != null) {
            lyricsMetaTipPopup.dismiss();
            lyricsMetaTipPopup = null;
        }
    }

    private boolean isSettingsPanelVisible() {
        return settingsPanel != null && settingsPanel.getVisibility() == View.VISIBLE;
    }

    private void showSettingsPanel(boolean show) {
        showSettingsPanel(show, true);
    }

    private void showSettingsPanel(boolean show, boolean startAtHome) {
        if (show && !isSetupFinished()) {
            updateSpotifySetupGate(true);
            Toast.makeText(this, ui("toast.setup_required"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (show) {
            ensureSettingsPanel();
        }
        if (settingsPanel == null) {
            return;
        }
        lastBackPressElapsedMs = 0L;
        settingsPanel.animate().cancel();
        settingsPanelClosing = !show;
        if (show) {
            dismissLyricsMetaMenuPopup();
            if (startAtHome) {
                // Every visit starts on the menu list; scroll positions are kept only while settings stay open.
                settingsScrollMemory.clear();
                for (LinearLayout page : settingsMenuPages.values()) settingsPageScroll(page).scrollTo(0, 0);
                settingsRoute = SETTINGS_ROUTE_HOME;
                if (settingsSearchInput != null) settingsSearchInput.setText("");
            }
            handler.removeCallbacks(landscapeControlsAutoHideRunnable);
            setLandscapeControlsVisible(true, true);
            populateAiSettingsUi();
            showSettingsRoute(settingsRoute, !startAtHome);
            if (SETTINGS_TAB_SYSTEM.equals(settingsRoute)) {
                refreshCreatorPrivacy(false);
            }
            settingsPanel.setVisibility(View.VISIBLE);
            settingsPanel.bringToFront();
            if (startAtHome) {
                settingsPanel.setAlpha(0f);
                settingsPanel.setTranslationY(dp(28));
                settingsPanel.animate().alpha(1f).translationY(0f).setDuration(240L)
                        .setInterpolator(SettingsMotion.EMPHASIZED).withLayer().start();
            } else {
                // It was open before a rotation or a language change and only takes its place again.
                settingsPanel.setAlpha(1f);
                settingsPanel.setTranslationY(0f);
            }
            applySettingsStatusBarAppearance();
            requestDefaultRemoteFocus(true);
            settingsTouchedAtMs = SystemClock.uptimeMillis();
            prebuildNextSettingsPage();
            // The first look at the system's animation setting takes several milliseconds. The first page
            // that slides in would pay for it.
            settingsPanel.postDelayed(() -> MotionPreferences.animationsEnabled(this), SETTINGS_QUIET_MS);
        } else {
            hideSettingsKeyboard();
            settingsPanel.clearFocus();
            settingsScrollMemory.clear();
            settingsPanel.animate()
                    .alpha(0f)
                    .translationY(dp(28))
                    .setDuration(150L)
                    .setInterpolator(SettingsMotion.LEAVE)
                    .withEndAction(() -> {
                        settingsPanelClosing = false;
                        settingsPanel.setVisibility(View.GONE);
                        settingsPanel.setAlpha(1f);
                        settingsPanel.setTranslationY(0f);
                        applySettingsStatusBarAppearance();
                        applyLandscapeControlsAutoHideSetting();
                        requestDefaultRemoteFocus(true);
                    })
                    .start();
        }
    }

    private boolean isSpotifyApiConfigured() {
        if (IvLyricsBridge.isEmbedded(this)) return true;
        return aiLyricsSettings != null && aiLyricsSettings.snapshot().hasSpotifyApiCredentials();
    }

    private void hideSettingsKeyboard() {
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null && settingsSearchInput != null) {
            keyboard.hideSoftInputFromWindow(settingsSearchInput.getWindowToken(), 0);
            settingsSearchInput.clearFocus();
        }
    }

    protected boolean isInitialSetupComplete() {
        return isSpotifyApiConfigured() && NowPlayingService.isNotificationAccessEnabled(this);
    }

    /** Also without Spotify, for those who only search for songs: the settings are theirs too. */
    private boolean isSetupFinished() {
        return isInitialSetupComplete() || isSpotifySetupSkipped();
    }

    /** Debug-only offline UI fixtures override this; normal app/host playback is unchanged. */
    protected boolean usesLivePlayback() { return true; }

    private boolean isSpotifySetupPanelVisible() {
        return spotifySetupPanel != null && spotifySetupPanel.getVisibility() == View.VISIBLE;
    }

    private void updateSpotifySetupGate(boolean animate) {
        if (spotifySetupPanel == null) {
            return;
        }
        boolean configured = isSetupFinished();
        spotifySetupPanel.animate().cancel();
        if (configured) {
            onboardingGreetingRotation.setActive(false);
            spotifySetupRequired = false;
            if (spotifySetupPanel.getVisibility() != View.VISIBLE) {
                return;
            }
            if (animate) {
                spotifySetupPanel.animate()
                        .alpha(0f)
                        .setDuration(180L)
                        .withEndAction(() -> {
                            spotifySetupPanel.setVisibility(View.GONE);
                            spotifySetupPanel.setAlpha(1f);
                            applySystemBarsForOrientation();
                            requestDefaultRemoteFocus(true);
                        })
                        .start();
            } else {
                spotifySetupPanel.setVisibility(View.GONE);
                spotifySetupPanel.setAlpha(1f);
                applySystemBarsForOrientation();
                requestDefaultRemoteFocus(true);
            }
            return;
        }

        if (settingsPanel != null) {
            settingsPanel.animate().cancel();
            settingsPanel.setVisibility(View.GONE);
            settingsPanel.setAlpha(1f);
        }
        if (debugPanel != null) {
            debugPanel.setVisibility(View.GONE);
        }
        if (lyricsPage != null) {
            lyricsPage.animate().cancel();
            stopLyricsPageSlide();
            lyricsPage.setVisibility(View.GONE);
            lyricsPage.setTranslationY(0f);
            lyricsPage.setAlpha(1f);
            lyricsPageVisible = false;
            setLyricsPageCornerRadius(0);
        }
        if (mainPage != null) {
            mainPage.animate().cancel();
            clearMainPageRevealClip();
        }
        if (spotifySetupPanel.getVisibility() != View.VISIBLE) {
            populateSpotifyCredentialInputs(aiLyricsSettings == null ? null : aiLyricsSettings.snapshot());
            if (isSpotifyApiConfigured() && !NowPlayingService.isNotificationAccessEnabled(this)) {
                onboardingStep = 1;
            }
            showOnboardingStep(onboardingStep);
            spotifySetupPanel.setVisibility(View.VISIBLE);
            spotifySetupPanel.setAlpha(animate ? 0f : 1f);
        }
        spotifySetupPanel.bringToFront();
        applySettingsStatusBarAppearance();
        if (animate) {
            spotifySetupPanel.animate().alpha(1f).setDuration(180L).start();
        }
        requestDefaultRemoteFocus(true);
    }
    // Lyrics search: ivLyrics without Spotify or a player. A song found by title and artist
    // plays its lyrics on ivLyrics's own timer (NowPlayingService), so every lyrics feature works.

    private boolean isSpotifySetupSkipped() {
        return !IvLyricsBridge.isEmbedded(this)
                && getSharedPreferences(SETTINGS_UI_PREFS, MODE_PRIVATE).getBoolean(KEY_SPOTIFY_SETUP_SKIPPED, false);
    }

    private void continueWithoutSpotify() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        rememberSpotifySetupDraft();
        getSharedPreferences(SETTINGS_UI_PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_SPOTIFY_SETUP_SKIPPED, true).apply();
        appendLog("setup: continuing without Spotify; lyrics search opens");
        updateSpotifySetupGate(true);
        updateLyricsSearchEntry(currentTrack);
        handler.postDelayed(this::showLyricsSearchDialog, 220L);
    }

    /** Setup returns at its permission or Spotify step. */
    private void openSpotifySetupFromSearch() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        getSharedPreferences(SETTINGS_UI_PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_SPOTIFY_SETUP_SKIPPED, false).apply();
        if (isInitialSetupComplete()) {
            showSettingsPanel(true);
            return;
        }
        onboardingStep = NowPlayingService.isNotificationAccessEnabled(this) ? ONBOARDING_STEP_COUNT - 1 : 1;
        updateSpotifySetupGate(true);
    }

    /** While nothing usable is playing, the player page offers lyrics search instead of a preview. */
    private void updateLyricsSearchEntry(TrackSnapshot snapshot) {
        boolean visible = !IvLyricsBridge.isEmbedded(this)
                && (snapshot == null || !snapshot.hasUsableMetadata()
                || (!isSpotifyApiConfigured() && !snapshot.isLyricsSearch()));
        lyricsSearchEntryVisible = visible;
        if (lyricsSearchEntryCard != null) {
            lyricsSearchEntryCard.setVisibility(visible ? View.VISIBLE : View.GONE);
            View connect = lyricsSearchEntryCard.findViewWithTag("lyrics-search-connect");
            if (connect != null) connect.setVisibility(isInitialSetupComplete() ? View.GONE : View.VISIBLE);
        }
        if (visible && lyricPreviewContainer != null) lyricPreviewContainer.setVisibility(View.GONE);
    }

    private LinearLayout buildLyricsSearchEntryCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.setBackground(roundDrawable(Color.argb(28, 255, 255, 255), dp(22)));
        TextView title = label(ui("lyrics_search.empty_title"), 17f, Color.WHITE, AppFonts.semiBold(this));
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        card.addView(title, matchWrap());
        TextView description = label(ui("lyrics_search.empty_desc"), 13f, Color.argb(184, 255, 255, 255), AppFonts.regular(this));
        description.setSingleLine(false);
        description.setMaxLines(4);
        description.setLineSpacing(dp(2), 1f);
        card.addView(description, topMargin(matchWrap(), dp(5)));
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView search = lyricsSearchPill(ui("lyrics_search.title"), true);
        search.setTag("lyrics-search-open");
        search.setOnClickListener(view -> showLyricsSearchDialog());
        actions.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView connect = lyricsSearchPill(ui("lyrics_search.connect_spotify"), false);
        connect.setTag("lyrics-search-connect");
        connect.setOnClickListener(view -> openSpotifySetupFromSearch());
        LinearLayout.LayoutParams connectParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        connectParams.setMarginStart(dp(8));
        actions.addView(connect, connectParams);
        card.addView(actions, topMargin(matchWrap(), dp(14)));
        return card;
    }

    private TextView lyricsSearchPill(String text, boolean primary) {
        TextView view = label(text, 15f, primary ? Color.BLACK : Color.WHITE, AppFonts.semiBold(this));
        makeRemoteFocusable(view);
        view.setClickable(true);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine(false);
        view.setMaxLines(2);
        view.setMinHeight(dp(44));
        view.setPadding(dp(14), dp(8), dp(14), dp(8));
        view.setBackground(roundDrawable(primary ? Color.WHITE : Color.argb(36, 255, 255, 255), dp(22)));
        return view;
    }

    private void showLyricsSearchDialog() {
        if (IvLyricsBridge.isEmbedded(this) || isFinishing() || isDestroyed()) return;
        if (lyricsSearchDialog != null) return;
        SettingsKit kit = newSettingsKit(settingsPalette());
        SettingsSheet sheet = new SettingsSheet(this, kit, ui("lyrics_search.title"), ui("lyrics_search.desc"));
        LinearLayout form = sheet.body();
        form.setPaddingRelative(dp(24), dp(4), dp(24), dp(4));
        EditText titleInput = lyricsSearchField(kit, form, "lyrics.lrclib_search.field_title", "lyrics-search-title",
                android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        EditText artistInput = lyricsSearchField(kit, form, "lyrics.lrclib_search.field_artist", "lyrics-search-artist",
                android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        TextView note = kit.rowDescription(ui("lyrics_search.timer_note"));
        form.addView(note, topMargin(matchWrap(), dp(14)));
        // Searching again starts from the searched song on screen.
        if (currentTrack != null && currentTrack.isLyricsSearch()) {
            titleInput.setText(currentTrack.title);
            artistInput.setText(currentTrack.artist);
        }

        Runnable search = () -> {
            String songTitle = textOf(titleInput);
            String songArtist = textOf(artistInput);
            if (songTitle.isEmpty() || songArtist.isEmpty()) {
                showSavedToast(ui("lyrics.lrclib_search.empty_title"));
                return;
            }
            sheet.dismiss();
            appendLog("lyrics search: " + songTitle + " - " + songArtist + " on the app timer");
            NowPlayingService.startLyricsSearch(songTitle, songArtist);
        };
        Button submit = sheet.addAction(ui("lyrics_search.submit"), SettingsKit.BUTTON_PRIMARY, search);
        submit.setTag("lyrics-search-submit");
        makeRemoteFocusable(submit);
        if (!isInitialSetupComplete()) {
            makeRemoteFocusable(sheet.addAction(ui("lyrics_search.connect_spotify"), SettingsKit.BUTTON_TEXT, () -> {
                sheet.dismiss();
                openSpotifySetupFromSearch();
            }));
        }
        Runnable updateSubmit = () -> {
            boolean ready = !textOf(titleInput).isEmpty() && !textOf(artistInput).isEmpty();
            submit.setEnabled(ready);
            submit.setAlpha(ready ? 1f : 0.45f);
        };
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { updateSubmit.run(); }
        };
        titleInput.addTextChangedListener(watcher);
        artistInput.addTextChangedListener(watcher);
        updateSubmit.run();
        artistInput.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return false;
            search.run();
            return true;
        });
        lyricsSearchDialog = sheet;
        sheet.setOnDismissListener(ignored -> {
            if (lyricsSearchDialog == sheet) lyricsSearchDialog = null;
        });
        if (textOf(titleInput).isEmpty()) sheet.focusFirst(titleInput);
        sheet.show();
    }

    private EditText lyricsSearchField(SettingsKit kit, LinearLayout form, String labelKey, String tag, int imeAction) {
        TextView label = kit.text(ui(labelKey), 14f, kit.p.text2, kit.regular);
        form.addView(label, topMargin(matchWrap(), dp(form.getChildCount() == 0 ? 8 : 16)));
        EditText input = kit.field("", false, false);
        input.setId(View.generateViewId());
        label.setLabelFor(input.getId());
        input.setTag(tag);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setImeOptions(imeAction);
        form.addView(input, topMargin(matchWrap(), dp(8)));
        return input;
    }

    /** The first timed lyrics of a searched song give it a length and start its timer. */
    private void startLyricsSearchTimeline(LyricsResult result) {
        TrackSnapshot track = currentTrack;
        if (track == null || !track.isLyricsSearch() || track.durationMs > 0L || result == null) return;
        long lastTimeMs = 0L;
        for (LyricsLine line : result.lines) {
            lastTimeMs = Math.max(lastTimeMs, Math.max(line.startTimeMs, line.endTimeMs));
        }
        if (lastTimeMs > 0L) NowPlayingService.startLyricsSearchTimeline(track.stableKey(), lastTimeMs + 4_000L);
    }


    protected void requestMetadataTranslation(boolean clearCache) {
        long generation = ++aiMetadataGeneration;
        setMetadataTranslationLoading(false);
        if (currentTrack == null || !currentTrack.hasUsableMetadata() || aiLyricsRepository == null || aiLyricsSettings == null) {
            return;
        }
        if (currentTrack.isSpotifyDjSegment()) {
            translatedTrackTitle = "";
            translatedTrackArtist = "";
            updateTrackMetadataTextViews(currentTrack);
            return;
        }
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        String source = effectiveSelectedSourceLang();
        String target = snapshot.resolveTargetLanguage(source);
        if (!snapshot.metadataTranslationEnabled
                || AiLyricsSettings.isSameLanguage(source, target)
                || !snapshot.hasAnyTranslationProvider()) {
            translatedTrackTitle = "";
            translatedTrackArtist = "";
            updateTrackMetadataTextViews(currentTrack);
            return;
        }
        String requestTrackKey = currentLyricsKey;
        setMetadataTranslationLoading(true);
        aiLyricsRepository.loadMetadataTranslation(
                currentTrack,
                snapshot,
                source,
                clearCache,
                new MetadataGenerationCallback(generation, requestTrackKey)
        );
    }

    private final class MetadataGenerationCallback implements AiLyricsRepository.Callback {
        private final long generation;
        private final String trackKey;
        MetadataGenerationCallback(long generation, String trackKey) {
            this.generation = generation;
            this.trackKey = trackKey;
        }
        private boolean current(String key) {
            return generation == aiMetadataGeneration && trackKey.equals(currentLyricsKey) && trackKey.equals(key);
        }
        @Override public void onAiMetadataTranslationLoaded(String key, AiLyricsRepository.MetadataTranslation value) {
            if (current(key)) BaseLyricsActivity.this.onAiMetadataTranslationLoaded(key, value);
        }
        @Override public void onAiMetadataTranslationError(String key, String message) {
            if (current(key)) BaseLyricsActivity.this.onAiMetadataTranslationError(key, message);
        }
        @Override public void onAiLyricsLoaded(String key, LyricsResult result) {}
        @Override public void onAiLyricsPartialLoaded(String key, LyricsResult result, boolean p, boolean t, boolean f, boolean e) {}
        @Override public void onAiLyricsError(String key, String message) {}
        @Override public void onAiLyricsTaskError(String key, String message, boolean p, boolean t, boolean f) {}
        @Override public void onAiLyricsLog(String key, String message) {}
        @Override public void onAiTmiLoaded(String key, AiLyricsRepository.TmiInfo info) {}
        @Override public void onAiTmiError(String key, String message) {}
        @Override public void onAiCulturalAnnotationsLoaded(String key, String requestKey, List<CulturalAnnotation> annotations) {}
        @Override public void onAiCulturalAnnotationsError(String key, String requestKey, String message) {}
    }

    private boolean maybeShowFirstLanguagePrompt() {
        if (aiLyricsSettings == null
                || currentBaseLyricsResult == null
                || currentBaseLyricsResult.lines == null
                || currentBaseLyricsResult.lines.isEmpty()) {
            return false;
        }
        String source = effectiveSelectedSourceLang();
        if (!aiLyricsSettings.shouldPromptForFirstLanguage(source)) {
            return false;
        }
        return showFirstLanguagePrompt(source);
    }

    private boolean showFirstLanguagePrompt(String source) {
        aiLyricsSettings.markFirstLanguagePrompted(source);
        String trackKey = currentLyricsKey;
        Locale displayLocale = Locale.forLanguageTag(
                aiLyricsSettings.snapshot().uiLang.replace('_', '-')
        );
        String languageName = Locale.forLanguageTag(source.replace('_', '-'))
                .getDisplayLanguage(displayLocale);
        if (languageName == null || languageName.trim().isEmpty()) {
            languageName = AiLyricsSettings.languageLabel(source);
        }
        final boolean[] continued = {false};
        Runnable continueCurrentTrack = () -> {
            if (continued[0]) {
                return;
            }
            continued[0] = true;
            if (trackKey.equals(currentLyricsKey)) {
                updateLyricsLanguageSettingsUi();
                requestAiLyrics(false);
            }
        };

        SettingsKit kit = newSettingsKit(settingsPalette());
        SettingsSheet sheet = new SettingsSheet(this, kit,
                uiFormat("first_language.title_format", languageName), ui("first_language.hint"));
        // A stray touch must not answer a question that is asked once per language.
        sheet.setCanceledOnTouchOutside(false);
        sheet.addCloseButton(ui("button.close"));

        LinearLayout choices = sheet.body();
        Switch translationSwitch = kit.toggle(ui("first_language.translation"), null);
        Switch pronunciationSwitch = kit.toggle(ui("first_language.pronunciation"), null);
        AiLyricsSettings.LanguageRule currentRule = aiLyricsSettings.snapshot().ruleForSource(source);
        translationSwitch.setChecked(currentRule.translationEnabled);
        pronunciationSwitch.setChecked(currentRule.pronunciationEnabled);
        for (Switch toggle : new Switch[]{translationSwitch, pronunciationSwitch}) {
            toggle.setPaddingRelative(dp(24), dp(12), dp(24), dp(12));
            makeRemoteFocusable(toggle);
            choices.addView(toggle, matchWrap());
        }

        TextView providerHint = kit.text("", 14f, kit.p.text2, kit.regular);
        providerHint.setTag("first-language-provider-hint");
        providerHint.setLineSpacing(dp(3), 1f);
        providerHint.setPaddingRelative(dp(24), dp(8), dp(24), dp(4));
        providerHint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        choices.addView(providerHint, matchWrap());

        Button action = sheet.addAction(ui("first_language.original"), SettingsKit.BUTTON_PRIMARY, () -> {
            if (trackKey.equals(currentLyricsKey)) {
                aiLyricsSettings.setLanguageRule(
                        source,
                        translationSwitch.isChecked(),
                        pronunciationSwitch.isChecked(),
                        aiLyricsSettings.snapshot().defaultRule.targetLang
                );
                continueCurrentTrack.run();
            }
            sheet.dismiss();
        });
        makeRemoteFocusable(action);

        Runnable updatePromptState = () -> {
            action.setText(ui(pronunciationSwitch.isChecked() || translationSwitch.isChecked()
                    ? "first_language.apply" : "first_language.original"));
            AiLyricsSettings.Snapshot providers = aiLyricsSettings.snapshot();
            String hintKey = pronunciationSwitch.isChecked() && !providers.hasLinePronunciationProvider()
                    ? "first_language.pronunciation_ai_provider_hint"
                    : translationSwitch.isChecked() && !providers.hasLyricsTranslationProvider()
                    ? "first_language.translation_provider_hint" : null;
            providerHint.setVisibility(hintKey == null ? View.GONE : View.VISIBLE);
            providerHint.setText(hintKey == null ? "" : ui(hintKey));
        };
        pronunciationSwitch.setOnCheckedChangeListener((button, checked) -> updatePromptState.run());
        translationSwitch.setOnCheckedChangeListener((button, checked) -> updatePromptState.run());
        updatePromptState.run();

        // Closing in any other way keeps the lyrics going without saving the switches.
        sheet.setOnCancelListener(ignored -> continueCurrentTrack.run());
        firstLanguagePromptDialog = sheet;
        sheet.setOnDismissListener(ignored -> {
            if (firstLanguagePromptDialog == sheet) firstLanguagePromptDialog = null;
        });
        sheet.show();
        return true;
    }

    protected void requestAiLyrics(boolean clearCache) {
        long generation = ++aiSupplementGeneration;
        pronunciationLoadingProviderName = "";
        translationLoadingProviderName = "";
        clearPreviewRowsCache();
        if (currentTrack == null || currentBaseLyricsResult == null || currentBaseLyricsResult.lines.isEmpty()) {
            aiLyricsGenerating = false;
            setLyricsSupplementLoading(false, false, false);
            if (aiSettingsStatusView != null) {
                aiSettingsStatusView.setText(ui("status.no_lyrics_to_apply"));
            }
            return;
        }
        requestCulturalAnnotations(clearCache);
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        String source = effectiveSelectedSourceLang();
        AiLyricsSettings.LanguageRule rule = snapshot.ruleForSource(source);
        String target = snapshot.resolveTargetLanguage(source);
        boolean translationSkipped = snapshot.shouldSkipTranslation(source, target, currentBaseLyricsResult.lines);
        boolean wantsAiTask = rule.pronunciationEnabled || (rule.translationEnabled && !translationSkipped);
        if (!snapshot.enabled()) {
            aiLyricsGenerating = false;
            currentLyricsResult = currentBaseLyricsResult;
            setLyricsResultOnViews(currentLyricsResult);
            setLyricsSupplementLoading(false, false, false);
            updateLyricPreview(currentLyricsPlaybackPosition(currentTrack));
            if (aiSettingsStatusView != null) {
                aiSettingsStatusView.setText(ui("status.ai_disabled"));
            }
            requestJapaneseFurigana(clearCache);
            return;
        }
        if (!wantsAiTask) {
            aiLyricsGenerating = false;
            currentLyricsResult = currentBaseLyricsResult;
            setLyricsResultOnViews(currentLyricsResult);
            setLyricsSupplementLoading(false, false, false);
            updateLyricPreview(currentLyricsPlaybackPosition(currentTrack));
            if (aiSettingsStatusView != null) {
                aiSettingsStatusView.setText(ui("status.ai_applied"));
            }
            requestJapaneseFurigana(clearCache);
            return;
        }
        // Line pronunciation runs with a ready AI provider or with Pronunciation Lab (keyless).
        boolean pronunciationReady = snapshot.hasLinePronunciationProvider();
        boolean requestedPronunciation = rule.pronunciationEnabled;
        boolean requestedTranslation = rule.translationEnabled && !translationSkipped;
        boolean canRunTask = (requestedPronunciation && pronunciationReady)
                || (requestedTranslation && snapshot.hasLyricsTranslationProvider());
        if (!canRunTask && !snapshot.hasApiKey()) {
            aiLyricsGenerating = false;
            currentLyricsResult = currentBaseLyricsResult;
            setLyricsResultOnViews(currentLyricsResult);
            setLyricsSupplementLoading(false, false, false);
            updateLyricPreview(currentLyricsPlaybackPosition(currentTrack));
            if (aiSettingsStatusView != null) {
                aiSettingsStatusView.setText(ui("status.ai_key_needed"));
            }
            requestJapaneseFurigana(clearCache);
            return;
        }
        if (!canRunTask && !snapshot.hasModel()) {
            aiLyricsGenerating = false;
            currentLyricsResult = currentBaseLyricsResult;
            setLyricsResultOnViews(currentLyricsResult);
            setLyricsSupplementLoading(false, false, false);
            updateLyricPreview(currentLyricsPlaybackPosition(currentTrack));
            if (aiSettingsStatusView != null) {
                aiSettingsStatusView.setText(ui("status.ai_model_needed"));
            }
            requestJapaneseFurigana(clearCache);
            return;
        }
        if (clearCache) {
            aiLyricsRepository.clearMemoryCache();
            if (furiganaRepository != null) {
                furiganaRepository.clearMemoryCache();
            }
        }
        if (aiSettingsStatusView != null) {
            aiSettingsStatusView.setText(aiProviderLoadingText(
                    "status.ai_generating_provider_format",
                    "status.ai_generating"
            ));
        }
        aiLyricsGenerating = true;
        currentLyricsResult = mergeCurrentFuriganaInto(currentBaseLyricsResult);
        setLyricsResultOnViews(currentLyricsResult);
        lyricsTranslationRows = AiLyricsRepository.translationRows(source, target, currentBaseLyricsResult.lines);
        setLyricsSupplementLoading(
                requestedPronunciation && pronunciationReady,
                requestedTranslation,
                shouldGenerateJapaneseFurigana(snapshot, source)
        );
        updateLyricPreview(currentLyricsPlaybackPosition(currentTrack));
        requestJapaneseFurigana(clearCache);
        String requestTrackKey = currentLyricsKey;
        LyricsResult requestBaseResult = currentBaseLyricsResult;
        aiLyricsRepository.loadSupplements(
                currentTrack,
                requestBaseResult,
                snapshot,
                source,
                clearCache,
                new SupplementGenerationCallback(generation, requestTrackKey, requestBaseResult)
        );
    }

    private final class SupplementGenerationCallback implements AiLyricsRepository.Callback {
        private final long generation;
        private final String trackKey;
        private final LyricsResult baseResult;

        SupplementGenerationCallback(long generation, String trackKey, LyricsResult baseResult) {
            this.generation = generation;
            this.trackKey = trackKey;
            this.baseResult = baseResult;
        }

        private boolean current(String callbackTrackKey) {
            return generation == aiSupplementGeneration
                    && trackKey.equals(currentLyricsKey)
                    && trackKey.equals(callbackTrackKey)
                    && (baseResult == currentBaseLyricsResult
                    || (timingUpgradeSourceBase != null && baseResult == timingUpgradeSourceBase));
        }

        @Override public void onAiLyricsLoaded(String key, LyricsResult result) {
            if (current(key)) BaseLyricsActivity.this.onAiLyricsLoaded(key, result);
        }
        @Override public void onAiLyricsPartialLoaded(String key, LyricsResult result, boolean pronunciationLoading, boolean translationLoading, boolean finished, boolean hadError) {
            if (current(key)) BaseLyricsActivity.this.onAiLyricsPartialLoaded(key, result, pronunciationLoading, translationLoading, finished, hadError);
        }
        @Override public void onAiLyricsError(String key, String message) {
            if (current(key)) BaseLyricsActivity.this.onAiLyricsError(key, message);
        }
        @Override public void onAiLyricsTaskError(String key, String message, boolean pronunciationLoading, boolean translationLoading, boolean finished) {
            if (current(key)) BaseLyricsActivity.this.onAiLyricsTaskError(key, message, pronunciationLoading, translationLoading, finished);
        }
        @Override public void onAiLyricsLog(String key, String message) {
            if (current(key)) BaseLyricsActivity.this.onAiLyricsLog(key, message);
        }
        @Override public void onAiLyricsProviderChanged(String key, boolean pronunciation, String label) {
            if (current(key)) BaseLyricsActivity.this.onAiLyricsProviderChanged(key, pronunciation, label);
        }
        @Override public void onAiMetadataTranslationLoaded(String key, AiLyricsRepository.MetadataTranslation translation) {}
        @Override public void onAiMetadataTranslationError(String key, String message) {}
        @Override public void onAiTmiLoaded(String key, AiLyricsRepository.TmiInfo info) {}
        @Override public void onAiTmiError(String key, String message) {}
        @Override public void onAiCulturalAnnotationsLoaded(String key, String requestKey, List<CulturalAnnotation> annotations) {}
        @Override public void onAiCulturalAnnotationsError(String key, String requestKey, String message) {}
    }

    protected void requestCulturalAnnotations(boolean clearCache) {
        if (currentTrack == null
                || currentBaseLyricsResult == null
                || currentBaseLyricsResult.lines.isEmpty()
                || aiLyricsSettings == null
                || aiLyricsRepository == null) {
            currentCulturalAnnotations = Collections.emptyList();
            currentCulturalAnnotationRequestKey = "";
            setCulturalAnnotationsLoading(false);
            applyCulturalAnnotationsToViews();
            return;
        }
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot().forResearch();
        if (!snapshot.culturalAnnotationsEnabled) {
            currentCulturalAnnotations = Collections.emptyList();
            currentCulturalAnnotationRequestKey = "";
            setCulturalAnnotationsLoading(false);
            applyCulturalAnnotationsToViews();
            return;
        }
        if (clearCache) {
            currentCulturalAnnotations = Collections.emptyList();
            applyCulturalAnnotationsToViews();
        }
        setCulturalAnnotationsLoading(true);
        currentCulturalAnnotationRequestKey = aiLyricsRepository.loadCulturalAnnotations(
                currentTrack,
                currentBaseLyricsResult,
                snapshot,
                effectiveSelectedSourceLang(),
                clearCache,
                this
        );
    }

    private void requestJapaneseFurigana(boolean clearCache) {
        if (currentTrack == null
                || currentBaseLyricsResult == null
                || currentBaseLyricsResult.lines.isEmpty()
                || furiganaRepository == null
                || aiLyricsSettings == null) {
            setLyricsSupplementLoading(
                    lyricsSupplementPronunciationLoading,
                    lyricsSupplementTranslationLoading,
                    false
            );
            return;
        }
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        String source = effectiveSelectedSourceLang();
        if (!shouldGenerateJapaneseFurigana(snapshot, source)) {
            setLyricsSupplementLoading(
                    lyricsSupplementPronunciationLoading,
                    lyricsSupplementTranslationLoading,
                    false
            );
            return;
        }
        if (clearCache) {
            currentFuriganaResult = null;
            currentFuriganaKey = "";
            furiganaRepository.clearMemoryCache();
        }
        setLyricsSupplementLoading(
                lyricsSupplementPronunciationLoading,
                lyricsSupplementTranslationLoading,
                true
        );
        furiganaRepository.loadFurigana(currentTrack, currentBaseLyricsResult, clearCache, this);
    }

    private LyricsResult mergeCurrentFuriganaInto(LyricsResult target) {
        if (target == null) {
            return null;
        }
        if (currentFuriganaResult == null || !currentLyricsKey.equals(currentFuriganaKey)) {
            return target;
        }
        return mergeFuriganaIntoResult(target, currentFuriganaResult);
    }

    private LyricsResult mergeAiSupplementsIntoResult(LyricsResult target, LyricsResult source) {
        if (source == null || source.lines.isEmpty()) {
            return target == null ? source : target;
        }
        if (target == null || target.lines.isEmpty()) {
            return source;
        }
        List<LyricsLine> lines = new ArrayList<>();
        int count = target.lines.size();
        for (int index = 0; index < count; index++) {
            LyricsLine targetLine = target.lines.get(index);
            LyricsLine sourceLine = index < source.lines.size()
                    ? source.lines.get(index)
                    : null;
            lines.add(mergeAiSupplementsIntoLine(targetLine, sourceLine));
        }
        return new LyricsResult(
                lines,
                target.providerLabel,
                nonEmpty(source.detail, target.detail),
                target.karaoke,
                target.isrc,
                target.spotifyTrackId,
                target.contributors,
                target.providerId,
                target.selectionPolicyKey,
                target.syncType,
                target.syncPoints,
                source.hasSupplement(true) ? source.pronunciationProviderLabel : target.pronunciationProviderLabel,
                source.hasSupplement(false) ? source.translationProviderLabel : target.translationProviderLabel
        );
    }

    private LyricsLine mergeAiSupplementsIntoLine(LyricsLine target, LyricsLine source) {
        if (target == null) {
            return source;
        }
        String pronunciation = nonEmpty(source == null ? "" : source.pronunciationText, target.pronunciationText);
        String translation = nonEmpty(source == null ? "" : source.translationText, target.translationText);
        if (target.vocalParts == null || target.vocalParts.isEmpty()) {
            return target.withSupplements(pronunciation, translation, target.furiganaText);
        }
        List<LyricsLine.VocalPart> parts = new ArrayList<>();
        for (int index = 0; index < target.vocalParts.size(); index++) {
            LyricsLine.VocalPart targetPart = target.vocalParts.get(index);
            LyricsLine.VocalPart sourcePart = source != null
                    && source.vocalParts != null
                    && index < source.vocalParts.size()
                    ? source.vocalParts.get(index)
                    : null;
            parts.add(targetPart.withSupplements(
                    nonEmpty(sourcePart == null ? "" : sourcePart.pronunciationText, targetPart.pronunciationText),
                    nonEmpty(sourcePart == null ? "" : sourcePart.translationText, targetPart.translationText),
                    targetPart.furiganaText
            ));
        }
        return new LyricsLine(
                target.startTimeMs,
                target.endTimeMs,
                target.text,
                target.syllables,
                target.speaker,
                target.speakerColor,
                target.speakerFallback,
                target.kind,
                parts,
                pronunciation,
                translation,
                target.furiganaText
        );
    }

    private LyricsResult mergeFuriganaIntoResult(LyricsResult target, LyricsResult furiganaSource) {
        if (target == null || furiganaSource == null || target.lines.isEmpty()) {
            return target;
        }
        List<LyricsLine> lines = new ArrayList<>();
        int count = target.lines.size();
        for (int index = 0; index < count; index++) {
            LyricsLine targetLine = target.lines.get(index);
            LyricsLine furiganaLine = index < furiganaSource.lines.size()
                    ? furiganaSource.lines.get(index)
                    : null;
            lines.add(mergeFuriganaIntoLine(targetLine, furiganaLine));
        }
        return new LyricsResult(
                lines,
                target.providerLabel,
                target.detail,
                target.karaoke,
                target.isrc,
                target.spotifyTrackId,
                target.contributors,
                target.providerId,
                target.selectionPolicyKey,
                target.syncType,
                target.syncPoints,
                target.pronunciationProviderLabel,
                target.translationProviderLabel
        );
    }

    private LyricsLine mergeFuriganaIntoLine(LyricsLine target, LyricsLine furiganaSource) {
        if (target == null) {
            return null;
        }
        String lineFurigana = nonEmpty(
                furiganaSource == null ? "" : furiganaSource.furiganaText,
                target.furiganaText
        );
        if (target.vocalParts == null || target.vocalParts.isEmpty()) {
            return target.withSupplements(target.pronunciationText, target.translationText, lineFurigana);
        }
        List<LyricsLine.VocalPart> parts = new ArrayList<>();
        for (int index = 0; index < target.vocalParts.size(); index++) {
            LyricsLine.VocalPart targetPart = target.vocalParts.get(index);
            LyricsLine.VocalPart sourcePart = furiganaSource != null
                    && furiganaSource.vocalParts != null
                    && index < furiganaSource.vocalParts.size()
                    ? furiganaSource.vocalParts.get(index)
                    : null;
            String partFurigana = nonEmpty(
                    sourcePart == null ? "" : sourcePart.furiganaText,
                    targetPart.furiganaText
            );
            if (partFurigana.isEmpty() && target.vocalParts.size() == 1) {
                partFurigana = lineFurigana;
            }
            parts.add(targetPart.withSupplements(
                    targetPart.pronunciationText,
                    targetPart.translationText,
                    partFurigana
            ));
        }
        return new LyricsLine(
                target.startTimeMs,
                target.endTimeMs,
                target.text,
                target.syllables,
                target.speaker,
                target.speakerColor,
                target.speakerFallback,
                target.kind,
                parts,
                target.pronunciationText,
                target.translationText,
                lineFurigana
        );
    }

    private String nonEmpty(String preferred, String fallback) {
        String value = preferred == null ? "" : preferred.trim();
        if (!value.isEmpty()) {
            return value;
        }
        return fallback == null ? "" : fallback.trim();
    }

    private void setLyricsSupplementLoading(boolean pronunciation, boolean translation) {
        setLyricsSupplementLoading(pronunciation, translation, false);
    }

    private void setLyricsSupplementLoading(boolean pronunciation, boolean translation, boolean furigana) {
        if (lyricsSupplementPronunciationLoading != pronunciation
                || lyricsSupplementTranslationLoading != translation
                || lyricsSupplementFuriganaLoading != furigana) {
            clearPreviewRowsCache();
        }
        if (!pronunciation) pronunciationLoadingProviderName = "";
        if (!translation) translationLoadingProviderName = "";
        lyricsSupplementPronunciationLoading = pronunciation;
        lyricsSupplementTranslationLoading = translation;
        lyricsSupplementFuriganaLoading = furigana;
        if (lyricsView != null) {
            lyricsView.setSupplementLoading(pronunciation, translation, lyricsTranslationRows);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setSupplementLoading(pronunciation, translation, lyricsTranslationRows);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setSupplementLoading(pronunciation, translation, lyricsTranslationRows);
        }
        updateLyricsSupplementLoadingText();
        updateLyricsSupplementLoadingIndicator(
                pronunciation || translation || furigana || lyricsCulturalAnnotationsLoading || metadataTranslationLoading
        );
        updateVinylLoadingIndicator(true);
    }

    private void setCulturalAnnotationsLoading(boolean loading) {
        lyricsCulturalAnnotationsLoading = loading;
        updateLyricsSupplementLoadingText();
        updateLyricsSupplementLoadingIndicator(
                loading
                        || lyricsSupplementPronunciationLoading
                        || lyricsSupplementTranslationLoading
                        || lyricsSupplementFuriganaLoading
                        || metadataTranslationLoading
        );
        updateVinylLoadingIndicator(true);
    }

    private void setMetadataTranslationLoading(boolean loading) {
        metadataTranslationLoading = loading;
        updateLyricsSupplementLoadingText();
        updateLyricsSupplementLoadingIndicator(
                loading
                        || lyricsSupplementPronunciationLoading
                        || lyricsSupplementTranslationLoading
                        || lyricsSupplementFuriganaLoading
                        || lyricsCulturalAnnotationsLoading
        );
        updateVinylLoadingIndicator(true);
    }

    private String vinylLoadingText() {
        if (lyricsCulturalAnnotationsLoading) {
            return ui("loading.cultural_annotations");
        }
        if (metadataTranslationLoading) {
            return ui("loading.translation");
        }
        if (lyricsSupplementTranslationLoading && lyricsSupplementPronunciationLoading) {
            return aiProviderLoadingText(
                    "status.ai_generating_provider_format",
                    "status.ai_generating"
            );
        }
        if (lyricsSupplementTranslationLoading) {
            return aiProviderLoadingText(
                    "loading.translation_provider_format",
                    "loading.translation"
            );
        }
        if (lyricsSupplementPronunciationLoading) {
            return aiProviderLoadingText(
                    "loading.pronunciation_provider_format",
                    "loading.pronunciation"
            );
        }
        if (lyricsSupplementFuriganaLoading) {
            return ui("lyrics.furigana") + " · " + ui("loading.generating");
        }
        if (lyricsLookupInFlight || isLoadingLyricsPreview(currentLyricsResult)) {
            return lyricsLoadingText();
        }
        return "";
    }

    private String lyricsLoadingText() {
        String providerName = lyricsLoadingProviderName == null ? "" : lyricsLoadingProviderName.trim();
        return providerName.isEmpty()
                ? ui("status.lyrics_loading")
                : uiFormat("status.lyrics_loading_provider_format", providerName);
    }

    private String aiProviderLoadingText(String formatKey, String fallbackKey) {
        if (!"loading.translation".equals(fallbackKey)
                && !"loading.pronunciation".equals(fallbackKey)
                && !"status.ai_generating".equals(fallbackKey)) return ui(fallbackKey);
        String providerName;
        if ("loading.translation".equals(fallbackKey)) providerName = translationLoadingProviderName;
        else if ("loading.pronunciation".equals(fallbackKey)) providerName = pronunciationLoadingProviderName;
        else if (translationLoadingProviderName.isEmpty()) providerName = pronunciationLoadingProviderName;
        else if (pronunciationLoadingProviderName.isEmpty()
                || pronunciationLoadingProviderName.equals(translationLoadingProviderName)) {
            providerName = translationLoadingProviderName;
        } else providerName = translationLoadingProviderName + " / " + pronunciationLoadingProviderName;
        return providerName.isEmpty() ? ui(fallbackKey) : uiFormat(formatKey, providerName);
    }

    private String supplementLoadingText() {
        if (lyricsCulturalAnnotationsLoading) {
            return ui("loading.cultural_annotations");
        }
        if (metadataTranslationLoading) {
            return ui("loading.translation");
        }
        if (lyricsSupplementTranslationLoading && lyricsSupplementPronunciationLoading) {
            return aiProviderLoadingText(
                    "status.ai_generating_provider_format",
                    "status.ai_generating"
            );
        }
        if (lyricsSupplementTranslationLoading) {
            return aiProviderLoadingText(
                    "loading.translation_provider_format",
                    "loading.translation"
            );
        }
        if (lyricsSupplementPronunciationLoading) {
            return aiProviderLoadingText(
                    "loading.pronunciation_provider_format",
                    "loading.pronunciation"
            );
        }
        if (lyricsSupplementFuriganaLoading) {
            return ui("lyrics.furigana") + " · " + ui("loading.generating");
        }
        if (lyricsWordSyncLoading) {
            return ui("loading.word_sync");
        }
        if (pronunciationSyncLoading) {
            return ui("loading.pronunciation_sync");
        }
        if (pronunciationSyncFailed) {
            return ui("status.pronunciation_sync_failed");
        }
        if (lyricsWordSyncFailed) {
            return ui("status.word_sync_failed");
        }
        return "";
    }

    /** The indicator reports a word timing failure only when nothing else is loading. */
    private boolean showingWordSyncFailure() {
        return (lyricsWordSyncFailed || pronunciationSyncFailed)
                && !lyricsWordSyncLoading
                && !pronunciationSyncLoading
                && !lyricsCulturalAnnotationsLoading
                && !metadataTranslationLoading
                && !lyricsSupplementTranslationLoading
                && !lyricsSupplementPronunciationLoading
                && !lyricsSupplementFuriganaLoading;
    }

    private void updateLyricsSupplementLoadingText() {
        updateLyricsSupplementLoadingText(lyricsSupplementLoadingIndicator);
        updateLyricsSupplementLoadingText(landscapeLyricsSupplementLoadingIndicator);
    }

    private void updateLyricsSupplementLoadingText(LinearLayout indicator) {
        if (indicator == null || indicator.getChildCount() < 2) {
            return;
        }
        // Once nothing is left to wait for, the indicator fades out with its last words.
        String text = supplementLoadingText();
        if (text.isEmpty()) {
            return;
        }
        boolean failure = showingWordSyncFailure();
        indicator.getChildAt(0).setVisibility(failure ? View.GONE : View.VISIBLE);
        indicator.setBackground(roundDrawable(failure ? Color.argb(214, 112, 26, 34) : LOADING_PILL_COLOR, dp(14)));
        boolean onlyWordSync = lyricsWordSyncLoading && text.equals(ui("loading.word_sync"));
        indicator.setContentDescription(onlyWordSync ? ui("loading.word_sync_desc") : null);
        View child = indicator.getChildAt(1);
        if (child instanceof TextView) {
            ((TextView) child).setText(text);
            ((TextView) child).setTextColor(failure ? Color.rgb(255, 213, 215) : Color.argb(205, 255, 255, 255));
        }
    }

    private void updateVinylLoadingIndicator(boolean animate) {
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.setLoadingText(vinylLoadingText(), animate);
        }
    }

    private void updateLyricsSupplementLoadingIndicator(boolean visible) {
        visible = visible || lyricsWordSyncLoading || lyricsWordSyncFailed
                || pronunciationSyncLoading || pronunciationSyncFailed;
        updateLyricsRegenerateActions();
        setLoadingIndicatorVisible(lyricsSupplementLoadingIndicator, visible, true);
        setLoadingIndicatorVisible(landscapeLyricsSupplementLoadingIndicator, visible, true);
    }

    private void setLoadingIndicatorVisible(View indicator, boolean visible, boolean animate) {
        if (indicator == null) {
            return;
        }
        indicator.animate().cancel();
        if (visible) {
            if (indicator.getVisibility() != View.VISIBLE) {
                indicator.setAlpha(animate ? 0f : 1f);
                indicator.setScaleX(animate ? 0.96f : 1f);
                indicator.setScaleY(animate ? 0.96f : 1f);
                indicator.setVisibility(View.VISIBLE);
            }
            if (animate) {
                indicator.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(160L)
                        .start();
            }
            return;
        }
        if (indicator.getVisibility() == View.VISIBLE) {
            if (!animate) {
                indicator.setVisibility(View.GONE);
                indicator.setAlpha(1f);
                indicator.setScaleX(1f);
                indicator.setScaleY(1f);
                return;
            }
            indicator.animate()
                    .alpha(0f)
                    .scaleX(0.96f)
                    .scaleY(0.96f)
                    .setDuration(140L)
                    .withEndAction(() -> {
                        indicator.setVisibility(View.GONE);
                        indicator.setAlpha(1f);
                        indicator.setScaleX(1f);
                        indicator.setScaleY(1f);
                    })
                    .start();
        }
    }

    private void setLyricsResultOnViews(LyricsResult result) {
        updateLyricsRegenerateActions();
        updatePlayerModeRow();
        if (IvLyricsBridge.isEmbedded(this)) {
            IvLyricsBridge.publishLyrics(currentTrack, result, effectiveSelectedSourceLang());
        }
        // Pronunciation-first swaps only what these views show.
        LyricsResult display = pronunciationFirstDisplay(result);
        pronunciationLeadMs = display != null && display != result ? PRONUNCIATION_FIRST_LEAD_MS : 0L;
        // The pronunciation fill only adds timing to the pronunciation rows of these views.
        PronunciationFirst.Fill fill = pronunciationFillFor(result);
        updatePronunciationFirstButton(result);
        schedulePronunciationTiming();
        if (lyricsView != null) {
            configureLyricsViewUiText(lyricsView);
            lyricsView.setLyricsSegmentationLocale(effectiveSelectedSourceLang());
            lyricsView.setLoadingState(lyricsLookupInFlight);
            lyricsView.setResult(display);
            lyricsView.setPronunciationFill(fill);
            applyCulturalAnnotationsToView(lyricsView);
        }
        if (landscapeLyricsView != null) {
            configureLyricsViewUiText(landscapeLyricsView);
            landscapeLyricsView.setLyricsSegmentationLocale(effectiveSelectedSourceLang());
            landscapeLyricsView.setLoadingState(lyricsLookupInFlight);
            landscapeLyricsView.setResult(display);
            landscapeLyricsView.setPronunciationFill(fill);
            applyCulturalAnnotationsToView(landscapeLyricsView);
        }
        if (pictureInPictureLyricsView != null) {
            configureLyricsViewUiText(pictureInPictureLyricsView);
            pictureInPictureLyricsView.setLyricsSegmentationLocale(effectiveSelectedSourceLang());
            pictureInPictureLyricsView.setLoadingState(lyricsLookupInFlight);
            pictureInPictureLyricsView.setResult(display);
            pictureInPictureLyricsView.setPronunciationFill(fill);
        }
        updateLyricsProviderAttribution(result);
        updateLyricsContributorCredit(result);
        requestCreatorSupportPresentations(result);
        applyLandscapeNoLyricsLayout(true);
    }

    private void applyCulturalAnnotationsToViews() {
        applyCulturalAnnotationsToView(lyricsView);
        applyCulturalAnnotationsToView(landscapeLyricsView);
        applyCulturalAnnotationsToVinylView();
    }

    private void applyCulturalAnnotationsToView(LyricsView view) {
        if (view == null || aiLyricsSettings == null) {
            return;
        }
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        view.setCulturalAnnotations(
                snapshot.culturalAnnotationsEnabled
                        ? currentCulturalAnnotations
                        : Collections.emptyList(),
                snapshot.culturalAnnotationsFontFamily,
                snapshot.culturalAnnotationsFontSize,
                snapshot.culturalAnnotationsFontWeight,
                snapshot.culturalAnnotationsOpacity
        );
    }

    private void applyCulturalAnnotationsToVinylView() {
        if (vinylPlayerModeView == null || aiLyricsSettings == null) {
            return;
        }
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        vinylPlayerModeView.setCulturalAnnotationStyle(
                snapshot.culturalAnnotationsEnabled,
                snapshot.culturalAnnotationsVinylFontFamily,
                snapshot.culturalAnnotationsVinylFontSize,
                snapshot.culturalAnnotationsVinylFontWeight,
                snapshot.culturalAnnotationsVinylOpacity
        );
        long playerPosition = currentTrack == null ? 0L : currentPlaybackPosition(currentTrack);
        long duration = currentTrack == null ? 0L : currentTrack.durationMs;
        updateLyricPreview(lyricsPlaybackPosition(playerPosition, duration));
    }

    private ProviderAttributionView createLyricsProviderAttributionView(boolean includeContributor) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER);
        container.setAlpha(0.45f);
        container.setVisibility(View.GONE);
        container.setClickable(false);
        container.setFocusable(false);
        container.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        TextView label = label(
                ui("lyrics.provider_attribution_label"),
                9f,
                Color.argb(160, 255, 255, 255),
                AppFonts.semiBold(this)
        );
        label.setSingleLine(true);
        label.setAllCaps(true);
        label.setLetterSpacing(0.04f);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        container.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        TextView value = label("", 11f, Color.argb(190, 255, 255, 255), AppFonts.regular(this));
        value.setSingleLine(true);
        value.setEllipsize(TextUtils.TruncateAt.END);
        value.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        valueParams.leftMargin = dp(6);
        container.addView(value, valueParams);

        TextView separator = null;
        TextView contributor = null;
        if (includeContributor) {
            separator = label("•", 9f, Color.argb(132, 255, 255, 255), AppFonts.regular(this));
            separator.setSingleLine(true);
            separator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            separator.setVisibility(View.GONE);
            LinearLayout.LayoutParams separatorParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            separatorParams.leftMargin = dp(7);
            separatorParams.rightMargin = dp(7);
            container.addView(separator, separatorParams);

            contributor = label("", 10f, Color.argb(174, 255, 255, 255), AppFonts.regular(this));
            contributor.setSingleLine(true);
            contributor.setEllipsize(TextUtils.TruncateAt.END);
            contributor.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            contributor.setVisibility(View.GONE);
            container.addView(contributor, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
        }
        return new ProviderAttributionView(container, label, value, separator, contributor);
    }

    private void updateLyricsProviderAttribution(LyricsResult result) {
        String provider = LyricsProviderAttribution.displayName(result);
        updateLyricsProviderAttributionView(lyricsProviderAttributionView, provider, "");
        updateLyricsProviderAttributionView(
                landscapeLyricsProviderAttributionView,
                provider,
                provider.isEmpty() || result == null
                        ? ""
                        : contributorCreditText(result.contributors, 3, false)
        );
    }

    private void updateLyricsProviderAttributionView(
            ProviderAttributionView attribution,
            CharSequence provider,
            CharSequence contributorCredit
    ) {
        if (attribution == null) {
            return;
        }
        CharSequence value = provider == null ? "" : provider;
        String valueDescription = value.toString().trim();
        CharSequence credit = contributorCredit == null ? "" : contributorCredit;
        if (valueDescription.isEmpty()) {
            credit = "";
        }
        String creditDescription = credit.toString().trim();
        attribution.value.setText(value);
        attribution.label.setVisibility(valueDescription.isEmpty() ? View.GONE : View.VISIBLE);
        attribution.value.setVisibility(valueDescription.isEmpty() ? View.GONE : View.VISIBLE);
        if (attribution.contributor != null) {
            attribution.contributor.setText(credit);
            attribution.contributor.setVisibility(creditDescription.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (attribution.separator != null) {
            attribution.separator.setVisibility(
                    !valueDescription.isEmpty() && !creditDescription.isEmpty() ? View.VISIBLE : View.GONE
            );
        }

        String providerDescription = valueDescription.isEmpty()
                ? ""
                : ui("lyrics.provider_attribution_label") + " " + valueDescription;
        String description = creditDescription.isEmpty()
                ? providerDescription
                : providerDescription + ", " + creditDescription;
        attribution.container.setContentDescription(description.isEmpty() ? null : description);
        attribution.container.setVisibility(description.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void updateLyricsContributorCredit(LyricsResult result) {
        if (lyricsContributorView == null) {
            return;
        }
        List<LyricsResult.SyncContributor> contributors = result == null
                ? Collections.emptyList()
                : result.contributors;
        if (contributors.isEmpty()) {
            lyricsContributorView.setVisibility(View.GONE);
            lyricsContributorView.setText("");
            lyricsContributorView.setOnClickListener(null);
            lyricsContributorView.setClickable(false);
            lyricsContributorView.setLinksClickable(false);
            lyricsContributorView.setMovementMethod(null);
            return;
        }

        int visibleContributorLimit = 3;
        boolean hasLinkedContributor = hasLinkedContributor(contributors, visibleContributorLimit);
        lyricsContributorView.setText(contributorCreditText(contributors, visibleContributorLimit, hasLinkedContributor));
        lyricsContributorView.setVisibility(View.VISIBLE);
        lyricsContributorView.setOnClickListener(null);
        if (!hasLinkedContributor) {
            lyricsContributorView.setMovementMethod(null);
            lyricsContributorView.setClickable(false);
            lyricsContributorView.setLinksClickable(false);
            lyricsContributorView.setTextColor(Color.argb(92, 255, 255, 255));
            return;
        }
        lyricsContributorView.setMovementMethod(LinkMovementMethod.getInstance());
        lyricsContributorView.setHighlightColor(Color.TRANSPARENT);
        lyricsContributorView.setLinksClickable(true);
        lyricsContributorView.setTextColor(Color.argb(118, 255, 255, 255));
        lyricsContributorView.setClickable(true);
    }

    private SpannableString contributorCreditText(
            List<LyricsResult.SyncContributor> contributors,
            int limit,
            boolean allowProfileLinks
    ) {
        String names = contributorNames(contributors, limit);
        SpannableString text = new SpannableString(uiFormat("lyrics.credit_sync_by_format", names));
        if (contributors == null || contributors.isEmpty()) {
            return text;
        }
        int namesStart = text.toString().indexOf(names);
        if (namesStart < 0) {
            return text;
        }
        int count = Math.min(Math.max(1, limit), contributors.size());
        int searchFrom = namesStart;
        for (int index = 0; index < count; index++) {
            LyricsResult.SyncContributor contributor = contributors.get(index);
            if (contributor == null || contributor.name.isEmpty()) {
                continue;
            }
            String displayName = contributorDisplayName(contributor);
            int start = text.toString().indexOf(displayName, searchFrom);
            if (start < 0) {
                continue;
            }
            int end = start + displayName.length();
            CreatorSupportRepository.Presentation support =
                    creatorSupportPresentations.get(contributor.userHash);
            if (support != null && support.hasDecoration()) {
                text.setSpan(
                        new SupporterNameSpan(support),
                        start,
                        end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                );
            }
            if (allowProfileLinks
                    && !contributor.anonymous
                    && contributor.profileAvailable
                    && !contributor.userHash.isEmpty()) {
                text.setSpan(new ClickableSpan() {
                    @Override
                    public void onClick(View widget) {
                        openSyncContributorProfile(contributor);
                    }

                    @Override
                    public void updateDrawState(TextPaint ds) {
                        super.updateDrawState(ds);
                        if (support == null || !support.hasDecoration()) {
                            ds.setColor(Color.argb(150, 255, 255, 255));
                        }
                        ds.setUnderlineText(false);
                    }
                }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            searchFrom = end;
        }
        return text;
    }

    private void requestCreatorSupportPresentations(LyricsResult result) {
        if (creatorSupportRepository == null) {
            return;
        }
        String requestKey = creatorSupportRequestKey(result);
        if (requestKey.isEmpty()) {
            creatorSupportPresentations.clear();
            creatorSupportInFlightKey = "";
            creatorSupportResolvedKey = "";
            return;
        }
        if (requestKey.equals(creatorSupportInFlightKey) || requestKey.equals(creatorSupportResolvedKey)) {
            return;
        }

        creatorSupportInFlightKey = requestKey;
        long generation = ++creatorSupportGeneration;
        creatorSupportRepository.load(result.contributors, presentations -> handler.post(() -> {
            if (generation != creatorSupportGeneration
                    || !requestKey.equals(creatorSupportRequestKey(currentLyricsResult))) {
                return;
            }
            creatorSupportPresentations.clear();
            creatorSupportPresentations.putAll(presentations);
            creatorSupportInFlightKey = "";
            creatorSupportResolvedKey = requestKey;
            updateLyricsProviderAttribution(currentLyricsResult);
            updateLyricsContributorCredit(currentLyricsResult);
        }));
    }

    private String creatorSupportRequestKey(LyricsResult result) {
        if (result == null || result.contributors.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder(currentLyricsKey == null ? "" : currentLyricsKey);
        int count = Math.min(3, result.contributors.size());
        for (int index = 0; index < count; index++) {
            LyricsResult.SyncContributor contributor = result.contributors.get(index);
            if (contributor != null && !contributor.userHash.isEmpty()) {
                builder.append('|').append(contributor.userHash);
            }
        }
        return builder.indexOf("|") < 0 ? "" : builder.toString();
    }

    private String contributorNames(List<LyricsResult.SyncContributor> contributors, int limit) {
        if (contributors == null || contributors.isEmpty()) {
            return "";
        }
        int count = Math.min(Math.max(1, limit), contributors.size());
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < count; index++) {
            LyricsResult.SyncContributor contributor = contributors.get(index);
            if (contributor == null || contributor.name.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(", ");
            }
			builder.append(contributorDisplayName(contributor));
        }
        if (contributors.size() > count) {
            builder.append(" +").append(contributors.size() - count);
        }
        return builder.toString();
    }

    private boolean hasLinkedContributor(List<LyricsResult.SyncContributor> contributors, int limit) {
        if (contributors == null) {
            return false;
        }
        int count = Math.min(Math.max(1, limit), contributors.size());
        for (int index = 0; index < count; index++) {
            LyricsResult.SyncContributor contributor = contributors.get(index);
            if (contributor != null
                    && !contributor.anonymous
                    && contributor.profileAvailable
                    && !contributor.userHash.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private String contributorDisplayName(LyricsResult.SyncContributor contributor) {
        if (contributor == null || contributor.anonymous || contributor.isPrivate) {
            return ui("lyrics.credit_anonymous");
        }
        String name = contributor.name == null ? "" : contributor.name.trim();
        return name.isEmpty() ? ui("lyrics.credit_anonymous") : name;
    }

    private void openSyncContributorProfile(LyricsResult.SyncContributor contributor) {
        if (contributor == null
                || contributor.anonymous
                || contributor.isPrivate
                || contributor.userHash.isEmpty()) {
            return;
        }
        String fallbackUrl = syncContributorProfileUrl(contributor.userHash);
        // The player controls run on seekExecutor and must not wait for this request.
        creatorPrivacyExecutor.execute(() -> {
            String url = "";
            try {
                url = fetchSyncContributorProfileUrl(contributor.userHash, fallbackUrl);
            } catch (Exception error) {
                String message = "sync creator profile lookup failed: " + error.getMessage();
                handler.post(() -> appendLog(message));
            }
            String finalUrl = url;
            handler.post(() -> {
                if (finalUrl != null && !finalUrl.trim().isEmpty()) {
                    openContributorProfileUrl(finalUrl);
                }
            });
        });
    }

    private void openContributorProfileUrl(String url) {
        openInAppBrowser(url);
    }

    private String fetchSyncContributorProfileUrl(String userHash, String fallbackUrl) throws Exception {
        URL endpoint = new URL(CREATOR_PROFILE_ENDPOINT + "?userHash=" + Uri.encode(userHash));
        HttpURLConnection connection = (HttpURLConnection) endpoint.openConnection();
        connection.setConnectTimeout(8_000);
        connection.setReadTimeout(12_000);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "ivLyrics-Android/0.1");
        connection.setRequestProperty("Origin", SYNC_DATA_SPOTIFY_ORIGIN);
        connection.setRequestProperty("Referer", SYNC_DATA_SPOTIFY_REFERER);
        connection.setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate");
        connection.setRequestProperty("Pragma", "no-cache");
        try {
            int status = connection.getResponseCode();
            if (status == HttpURLConnection.HTTP_UNAUTHORIZED
                    || status == HttpURLConnection.HTTP_FORBIDDEN
                    || status == HttpURLConnection.HTTP_NOT_FOUND) {
                return "";
            }
            if (status < 200 || status >= 300) {
                throw new IOException("HTTP " + status);
            }
            JSONObject root = new JSONObject(readSyncContributorProfileBody(connection.getInputStream()));
            JSONObject data = root.optJSONObject("data");
            if (!root.optBoolean("success", false) || data == null) {
                return "";
            }
            if (data.optBoolean("anonymous", false)
                    || data.optBoolean("isPrivate", false)
                    || (data.has("profilePublic") && !data.optBoolean("profilePublic", true))) {
                return "";
            }
            String identifier = "";
            JSONObject account = data.optJSONObject("account");
            if (account != null) {
                identifier = account.optString("username", "").trim();
            }
            if (identifier.isEmpty()) {
                identifier = data.optString("nickname", "").trim();
            }
            if (identifier.isEmpty()) {
                identifier = data.optString("userHash", "").trim();
            }
            if (identifier.isEmpty()) {
                return fallbackUrl;
            }
            return syncContributorProfileUrl(identifier);
        } finally {
            connection.disconnect();
        }
    }

    private String readSyncContributorProfileBody(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            char[] buffer = new char[2048];
            int read;
            while ((read = reader.read(buffer)) >= 0) {
                builder.append(buffer, 0, read);
            }
        }
        return builder.toString();
    }

    private String syncContributorProfileUrl(String identifier) {
        String safeIdentifier = identifier == null ? "" : identifier.replaceFirst("^@+", "").trim();
        if (safeIdentifier.isEmpty()) {
            return "https://lyrics.ivl.is";
        }
        return "https://lyrics.ivl.is/@" + Uri.encode(safeIdentifier);
    }

    private void configureLyricsViewUiText(LyricsView view) {
        if (view == null) {
            return;
        }
        view.setUiText(
                ui("status.lyrics_loading"),
                ui("lyrics.empty_none"),
                ui("interlude.prelude"),
                ui("interlude.break"),
                ui("interlude.postlude")
        );
    }

    private void setLyricsTrackDurationOnViews(long durationMs) {
        long lyricsDurationMs = lyricsTrackDuration(durationMs);
        if (lyricsView != null) {
            lyricsView.setTrackDuration(lyricsDurationMs);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setTrackDuration(lyricsDurationMs);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setTrackDuration(lyricsDurationMs);
        }
    }

    private void setLyricsPlaybackPositionOnViews(long positionMs) {
        if (lyricsView != null) {
            lyricsView.setPlaybackPosition(positionMs);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setPlaybackPosition(positionMs);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setPlaybackPosition(positionMs);
        }
    }

    private void setLyricsPlaybackPositionOnActiveView(long positionMs) {
        if (isPictureInPictureUiActive()) {
            if (pictureInPictureLyricsView != null) {
                pictureInPictureLyricsView.setPlaybackPosition(positionMs);
            }
            return;
        }
        if (isLandscapeLayout()) {
            if (landscapeLyricsView != null) {
                landscapeLyricsView.setPlaybackPosition(positionMs);
            }
            return;
        }
        if (lyricsPageVisible && lyricsView != null) {
            lyricsView.setPlaybackPosition(positionMs);
        }
    }

    /** The frame clock's position for the visible lyric renderer; see {@link LyricsView#setPlaybackFrame}. */
    private void setLyricsFramePositionOnActiveView(double positionMs, long frameTimeNanos) {
        if (isPictureInPictureUiActive()) {
            if (pictureInPictureLyricsView != null) {
                pictureInPictureLyricsView.setPlaybackFrame(positionMs, frameTimeNanos);
            }
            return;
        }
        if (isLandscapeLayout()) {
            if (landscapeLyricsView != null) {
                landscapeLyricsView.setPlaybackFrame(positionMs, frameTimeNanos);
            }
            return;
        }
        if (lyricsView != null && (lyricsPageVisible || isClosingLyricsPageShown())) {
            lyricsView.setPlaybackFrame(positionMs, frameTimeNanos);
        }
    }

    /**
     * A closed lyrics page slides away for its close animation and is hidden only when that
     * ends. Until then it still shows the lyrics, which follow the frame clock as they did
     * while it was open.
     */
    private boolean isClosingLyricsPageShown() {
        return lyricsPage != null && lyricsPage.getVisibility() == View.VISIBLE && lyricsView.isShown();
    }

    /**
     * Previews receive new rows every 250 ms and extrapolate in between; anchor that
     * extrapolation to each frame's exact clock while they are on screen.
     */
    private void setLyricPreviewFramePosition(double positionMs, long frameTimeNanos) {
        if (lyricPreviewView != null && lyricPreviewView.isShown()) {
            lyricPreviewView.setPlaybackFrame(positionMs, frameTimeNanos);
        }
        if (vinylPlayerModeView != null && vinylModeVisible && vinylPlayerModeView.lyricView().isShown()) {
            vinylPlayerModeView.lyricView().setPlaybackFrame(positionMs, frameTimeNanos);
        }
    }

    private void setAutoInstrumentalBreakOnViews(boolean enabled) {
        if (lyricsView != null) {
            lyricsView.setAutoInstrumentalBreakEnabled(enabled);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setAutoInstrumentalBreakEnabled(enabled);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setAutoInstrumentalBreakEnabled(enabled);
        }
    }

    private void setInterludeLabelsOnViews(boolean enabled) {
        if (lyricsView != null) {
            lyricsView.setInterludeLabelsEnabled(enabled);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setInterludeLabelsEnabled(enabled);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setInterludeLabelsEnabled(enabled);
        }
    }

    private void setSyncedLyricsKaraokeAnimationOnViews(boolean enabled) {
        if (lyricsView != null) {
            lyricsView.setSyncedLyricsKaraokeAnimationEnabled(enabled);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setSyncedLyricsKaraokeAnimationEnabled(enabled);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setSyncedLyricsKaraokeAnimationEnabled(enabled);
        }
    }

    private void setKaraokeBounceEffectOnViews(boolean enabled) {
        if (lyricsView != null) {
            lyricsView.setKaraokeBounceEffectEnabled(enabled);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setKaraokeBounceEffectEnabled(enabled);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setKaraokeBounceEffectEnabled(enabled);
        }
        if (lyricPreviewView != null) {
            lyricPreviewView.setKaraokeBounceEffectEnabled(enabled);
        }
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.lyricView().setKaraokeBounceEffectEnabled(enabled);
        }
    }

    private void setKaraokeExpressiveMotionOnViews(boolean enabled) {
        if (lyricsView != null) {
            lyricsView.setKaraokeExpressiveMotion(enabled);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setKaraokeExpressiveMotion(enabled);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setKaraokeExpressiveMotion(enabled);
        }
        if (lyricPreviewView != null) {
            lyricPreviewView.setKaraokeExpressiveMotion(enabled);
        }
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.lyricView().setKaraokeExpressiveMotion(enabled);
        }
    }

    private void setKaraokeDisplayGranularityOnViews(String granularity) {
        if (lyricsView != null) {
            lyricsView.setKaraokeDisplayGranularity(granularity);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setKaraokeDisplayGranularity(granularity);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setKaraokeDisplayGranularity(granularity);
        }
        if (lyricPreviewView != null) {
            lyricPreviewView.setKaraokeDisplayGranularity(granularity);
        }
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.lyricView().setKaraokeDisplayGranularity(granularity);
        }
    }

    private void setJapaneseFuriganaOnViews(boolean enabled) {
        if (lyricsView != null) {
            lyricsView.setJapaneseFuriganaEnabled(enabled);
        }
        if (landscapeLyricsView != null) {
            landscapeLyricsView.setJapaneseFuriganaEnabled(enabled);
        }
        if (pictureInPictureLyricsView != null) {
            pictureInPictureLyricsView.setJapaneseFuriganaEnabled(enabled);
        }
    }

    private String textOf(EditText input) {
        return input == null || input.getText() == null ? "" : input.getText().toString().trim();
    }

    private int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private float parseFloat(String value, float fallback) {
        try {
            return Float.parseFloat(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private void updatePermissionState() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        if (permissionButton == null) {
            updateOnboardingPermissionState();
            updateOverlayPermissionButton();
            return;
        }
        boolean enabled = NowPlayingService.isNotificationAccessEnabled(this);
        permissionButton.setVisibility(enabled ? View.GONE : View.VISIBLE);
        updateOnboardingPermissionState();
        updateOverlayPermissionButton();
    }

    private void updateOnboardingPermissionState() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        boolean enabled = NowPlayingService.isNotificationAccessEnabled(this);
        if (onboardingPermissionStatusView != null) {
            onboardingPermissionStatusView.setText(enabled
                    ? ui("onboarding.permission_status_enabled")
                    : ui("onboarding.permission_status_required"));
            onboardingPermissionStatusView.setCompoundDrawablesRelativeWithIntrinsicBounds(onboardingKit.icon(
                    enabled ? "check" : "warn", enabled ? onboardingKit.p.ok : onboardingKit.p.warn, 22f), null, null, null);
            onboardingPermissionHint.setVisibility(enabled ? View.GONE : View.VISIBLE);
        }
        if (onboardingStep == 1) updateOnboardingActionState();
    }

    private void openMediaPermissionSettings() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }

    private void updateOverlayPermissionButton() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        if (spotifyDetectionPermissionButton != null) {
            boolean enabled = isSpotifyDetectionAccessEnabled();
            spotifyDetectionPermissionButton.setText(enabled
                    ? ui("button.accessibility_permission_enabled")
                    : ui("button.open_accessibility_permission"));
            spotifyDetectionPermissionButton.setAlpha(enabled ? 0.9f : 1f);
        }
        if (overlayPermissionButton != null) {
            boolean enabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
            overlayPermissionButton.setText(enabled
                    ? ui("button.overlay_permission_enabled")
                    : ui("button.open_overlay_permission"));
            overlayPermissionButton.setAlpha(enabled ? 0.9f : 1f);
        }
    }

    private boolean isSpotifyDetectionAccessEnabled() {
        AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        if (manager == null) {
            return false;
        }
        ComponentName expected = new ComponentName(this, SpotifyForegroundAccessibilityService.class);
        List<AccessibilityServiceInfo> services = manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_GENERIC
        );
        if (services == null) {
            return false;
        }
        for (AccessibilityServiceInfo service : services) {
            if (service == null || service.getId() == null) {
                continue;
            }
            ComponentName componentName = ComponentName.unflattenFromString(service.getId());
            if (expected.equals(componentName)) {
                return true;
            }
        }
        return false;
    }

    private void openOverlayPermissionSettings() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        Intent intent = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
        );
        if (!tryStartActivity(intent)) {
            showSavedToast(ui("toast.overlay_permission_needed"));
        }
    }

    private void openSpotifyDetectionPermissionSettings() {
        if (IvLyricsBridge.isEmbedded(this)) return;
        Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        if (!tryStartActivity(intent)) {
            showSavedToast(ui("toast.accessibility_permission_needed"));
        }
    }

    private void updatePlaybackUi(long frameTimeNanos) {
        playbackFrameTimeNanos = frameTimeNanos;
        TrackSnapshot snapshot = currentTrack != null ? currentTrack : NowPlayingService.getLatestSnapshot();
        if (snapshot == null || !snapshot.hasUsableMetadata()) {
            return;
        }
        long position = currentPlaybackPosition(snapshot);
        // Lyric renderers paint the playback clock at this frame's vsync, without rounding.
        double lyricsFramePosition = lyricsPlaybackFramePosition(
                currentPlaybackFramePosition(snapshot, frameTimeNanos), snapshot.durationMs);
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.setPlayback(position, snapshot.durationMs, snapshot.playing);
        }
        long lyricsPosition = lyricsPlaybackPosition(position, snapshot.durationMs);
        setLyricsFramePositionOnActiveView(lyricsFramePosition, frameTimeNanos);
        if (playerProgressView != null && playerProgressView.isShown()) {
            playerProgressView.setProgress(position, snapshot.durationMs);
        }

        long now = SystemClock.uptimeMillis();
        if (now - lastProgressUiUpdateMs >= 250L) {
            lastProgressUiUpdateMs = now;
            updatePlaybackTimes(position, snapshot.durationMs);
            updateLyricPreview(lyricsPosition);
            if (playPauseButton != null) playPauseButton.setPlaying(snapshot.playing);
            updateYouTubeBackgroundPlaybackState();
        }
        setLyricPreviewFramePosition(lyricsFramePosition, frameTimeNanos);
    }

    private void updateProgressViews(long position, long duration) {
        if (playerProgressView != null) {
            playerProgressView.setProgress(position, duration);
        }
        updatePlaybackTimes(position, duration);
    }

    /** While the bar is dragged the times belong to the finger. */
    private void updatePlaybackTimes(long position, long duration) {
        if (playerProgressView == null || !playerProgressView.isDragging()) updateProgressLabels(position, duration);
    }

    private void updateProgressLabels(long position, long duration) {
        // Called every 250 ms; the labels change once a second, and an equal setText still
        // lays the label out again and repaints it.
        if (elapsedView != null) {
            setTextIfChanged(elapsedView, formatTime(position));
        }
        if (remainingView != null) {
            setTextIfChanged(remainingView, formatRemaining(position, duration));
        }
        if (debugProgressView != null) {
            setTextIfChanged(debugProgressView, formatTime(position) + " / " + formatTime(duration));
        }
    }

    private static void setTextIfChanged(TextView view, CharSequence text) {
        if (!TextUtils.equals(view.getText(), text)) view.setText(text);
    }

    private void updateLyricPreview(long positionMs) {
        if (lyricPreviewView == null && vinylPlayerModeView == null) {
            return;
        }
        updateVinylLoadingIndicator(true);
        int previewItems = aiLyricsSettings == null
                ? AiLyricsSettings.PREVIEW_ITEM_ORIGINAL
                : aiLyricsSettings.snapshot().previewItems;
        if (previewItems == AiLyricsSettings.PREVIEW_ITEM_NONE) {
            clearPreviewRowsCache();
            if (lyricPreviewContainer != null) {
                lyricPreviewContainer.setVisibility(View.GONE);
            }
            resetEmptyLyricsPreviewTimer();
            clearLyricPreviewViews();
            return;
        }
        if (lyricPreviewContainer != null) {
            lyricPreviewContainer.setVisibility(lyricsSearchEntryVisible ? View.GONE : View.VISIBLE);
        }
        if (currentLyricsResult == null || currentLyricsResult.lines.isEmpty()) {
            clearPreviewRowsCache();
            String detail = currentLyricsResult == null ? "" : currentLyricsResult.detail;
            boolean loading = isLoadingLyricsPreview(currentLyricsResult);
            if (!loading && aiLyricsSettings != null && !aiLyricsSettings.showLyricsNotFound()) {
                clearLyricPreviewViews();
                return;
            }
            if (currentLyricsResult != null && !loading && shouldHideEmptyLyricsPreview(detail)) {
                clearLyricPreviewViews();
                return;
            }
            if (loading || currentLyricsResult == null) {
                resetEmptyLyricsPreviewTimer();
            }
            List<MainLyricPreviewView.PreviewLine> rows = new ArrayList<>();
            rows.add(emptyPreviewLine(detail));
            setLyricPreviewOnViews(rows, positionMs, 0L, 0L, loading);
            return;
        }
        resetEmptyLyricsPreviewTimer();
        PreviewEntry entry = previewEntryAt(positionMs);
        if (entry == null) {
            clearPreviewRowsCache();
            List<MainLyricPreviewView.PreviewLine> rows = new ArrayList<>();
            rows.add(new MainLyricPreviewView.PreviewLine(ui("status.lyrics_waiting"), true));
            setLyricPreviewOnViews(rows, positionMs, 0L, 0L, false);
            return;
        }
        if (entry.isInterlude()) {
            clearPreviewRowsCache();
            List<MainLyricPreviewView.PreviewLine> rows = new ArrayList<>();
            rows.add(MainLyricPreviewView.PreviewLine.interlude(interludePreviewLabel(entry.interludeKind)));
            setLyricPreviewOnViews(
                    rows,
                    positionMs,
                    entry.startTimeMs,
                    entry.endTimeMs,
                    currentTrack != null && currentTrack.playing
            );
            return;
        }
        LyricsLine line = entry.line;
        List<MainLyricPreviewView.PreviewLine> rows = previewLines(entry.lines, previewItems);
        setLyricPreviewOnViews(
                rows,
                positionMs,
                entry.startTimeMs,
                entry.endTimeMs,
                currentTrack != null && currentTrack.playing,
                line
        );
    }

    private void clearLyricPreviewViews() {
        if (lyricPreviewView != null) {
            lyricPreviewView.clear();
        }
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.lyricView().clear();
        }
    }

    private void setLyricPreviewOnViews(
            List<MainLyricPreviewView.PreviewLine> rows,
            long positionMs,
            long lineStartMs,
            long lineEndMs,
            boolean playing
    ) {
        setLyricPreviewOnViews(rows, positionMs, lineStartMs, lineEndMs, playing, null);
    }

    private void setLyricPreviewOnViews(
            List<MainLyricPreviewView.PreviewLine> rows,
            long positionMs,
            long lineStartMs,
            long lineEndMs,
            boolean playing,
            LyricsLine sourceLine
    ) {
        if (lyricPreviewView != null) {
            lyricPreviewView.setLyricsSegmentationLocale(effectiveSelectedSourceLang());
            lyricPreviewView.setPreview(rows, positionMs, lineStartMs, lineEndMs, playing);
        }
        if (vinylPlayerModeView != null) {
            vinylPlayerModeView.lyricView().setLyricsSegmentationLocale(effectiveSelectedSourceLang());
            vinylPlayerModeView.lyricView().setPreview(
                    vinylPreviewRows(rows, sourceLine),
                    positionMs,
                    lineStartMs,
                    lineEndMs,
                    playing
            );
        }
        // A loading/effect row may arrive asynchronously while the paused host is asleep.
        if (playbackNeedsFrames()) requestPlaybackFrame();
    }

    private List<MainLyricPreviewView.PreviewLine> vinylPreviewRows(
            List<MainLyricPreviewView.PreviewLine> rows,
            LyricsLine sourceLine
    ) {
        if (rows == null || rows.isEmpty() || sourceLine == null || aiLyricsSettings == null) {
            return rows == null ? Collections.emptyList() : rows;
        }
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        if (!snapshot.culturalAnnotationsEnabled || currentCulturalAnnotations.isEmpty()) {
            return rows;
        }
        int lineIndex = currentLyricsResult == null ? -1 : currentLyricsResult.lines.indexOf(sourceLine);
        if (lineIndex < 0) {
            return rows;
        }
        PreviewText original = originalPreviewText(sourceLine);
        List<CulturalAnnotation> annotations = CulturalAnnotation.forLine(
                currentCulturalAnnotations,
                lineIndex,
                original.text
        );
        if (annotations.isEmpty()) {
            return rows;
        }

        List<MainLyricPreviewView.PreviewLine> result = new ArrayList<>(rows);
        for (int index = 0; index < result.size(); index++) {
            MainLyricPreviewView.PreviewLine row = result.get(index);
            if (!AiLyricsSettings.TYPO_MAIN_PREVIEW_ORIGINAL.equals(row.slotId)) {
                continue;
            }
            result.set(index, MainLyricPreviewView.PreviewLine.annotatedCopy(
                    row,
                    CulturalAnnotation.annotateText(row.text, annotations),
                    CulturalAnnotation.annotateSyllables(
                            original.text,
                            row.syllables,
                            annotations
                    )
            ));
            break;
        }
        for (int index = 0; index < annotations.size(); index++) {
            result.add(MainLyricPreviewView.PreviewLine.cultural(
                    (index + 1) + ". " + annotations.get(index).note
            ));
        }
        return result;
    }

    private MainLyricPreviewView.PreviewLine emptyPreviewLine(String detail) {
        if (lyricsLookupInFlight || isLoadingLyricsPreview(currentLyricsResult)) {
            return MainLyricPreviewView.PreviewLine.loading(lyricsLoadingText());
        }
        String text = detail == null || detail.isEmpty() ? ui("status.lyrics_waiting") : detail;
        return new MainLyricPreviewView.PreviewLine(text, true);
    }

    /** The result is the placeholder shown while lyrics load; its text may be in any UI language. */
    private boolean isLoadingLyricsPreview(LyricsResult result) {
        return result != null && result.loading && result.lines.isEmpty();
    }

    private boolean shouldHideEmptyLyricsPreview(String detail) {
        String key = buildEmptyLyricsPreviewKey(detail);
        long now = SystemClock.uptimeMillis();
        if (!key.equals(emptyLyricsPreviewKey)) {
            emptyLyricsPreviewKey = key;
            emptyLyricsPreviewShownAtMs = now;
            scheduleEmptyLyricsPreviewClear();
            return false;
        }
        long elapsed = now - emptyLyricsPreviewShownAtMs;
        if (elapsed < EMPTY_LYRICS_PREVIEW_VISIBLE_MS) {
            scheduleEmptyLyricsPreviewClear();
            return false;
        }
        return true;
    }

    private String buildEmptyLyricsPreviewKey(String detail) {
        String trackKey = currentTrack == null ? "" : currentTrack.stableKey();
        String message = detail == null ? "" : detail.trim();
        return trackKey + "\n" + message;
    }

    private void scheduleEmptyLyricsPreviewClear() {
        handler.removeCallbacks(emptyLyricsPreviewClearRunnable);
        long elapsed = SystemClock.uptimeMillis() - emptyLyricsPreviewShownAtMs;
        long delay = Math.max(0L, EMPTY_LYRICS_PREVIEW_VISIBLE_MS - elapsed);
        handler.postDelayed(emptyLyricsPreviewClearRunnable, delay);
    }

    private void clearExpiredEmptyLyricsPreview() {
        if ((lyricPreviewView == null && vinylPlayerModeView == null) || emptyLyricsPreviewKey.isEmpty()) {
            return;
        }
        if (currentLyricsResult == null || !currentLyricsResult.lines.isEmpty()) {
            resetEmptyLyricsPreviewTimer();
            return;
        }
        String detail = currentLyricsResult.detail;
        if (isLoadingLyricsPreview(currentLyricsResult) || !buildEmptyLyricsPreviewKey(detail).equals(emptyLyricsPreviewKey)) {
            return;
        }
        if (SystemClock.uptimeMillis() - emptyLyricsPreviewShownAtMs >= EMPTY_LYRICS_PREVIEW_VISIBLE_MS) {
            clearLyricPreviewViews();
        }
    }

    private void resetEmptyLyricsPreviewTimer() {
        if (emptyLyricsPreviewKey.isEmpty() && emptyLyricsPreviewShownAtMs == 0L) {
            return;
        }
        emptyLyricsPreviewKey = "";
        emptyLyricsPreviewShownAtMs = 0L;
        handler.removeCallbacks(emptyLyricsPreviewClearRunnable);
    }

    private PreviewEntry previewEntryAt(long positionMs) {
        List<LyricsLine> lines = currentLyricsResult.lines;
        int lineCount = lines.size();
        LyricsLine firstUntimedLine = null;
        List<LyricsLine> matchingTimedLines = new ArrayList<>();
        PreviewEntry matchingMarker = null;
        LyricsLine fallbackLine = null;
        for (int index = 0; index < lineCount; index++) {
            LyricsLine line = lines.get(index);
            if (line == null) {
                continue;
            }

            boolean timed = line.isTimed();
            if (!timed) {
                if (firstUntimedLine == null
                        && !isPreviewInterludeMarkerText(previewInterludeCandidateText(line))) {
                    firstUntimedLine = line;
                }
                continue;
            }

            boolean interludeMarker = isPreviewInterludeMarkerText(previewInterludeCandidateText(line));
            if (interludeMarker) {
                PreviewEntry markerEntry = markerInterludeEntry(line, index, lineCount);
                if (markerEntry != null && markerEntry.contains(positionMs)) {
                    matchingMarker = markerEntry;
                }
                continue;
            }

            if (positionMs >= line.startTimeMs && positionMs < line.endTimeMs) {
                matchingTimedLines.add(line);
            }
            if (positionMs >= line.startTimeMs) {
                fallbackLine = line;
            }
        }

        if (firstUntimedLine != null) {
            return PreviewEntry.line(firstUntimedLine);
        }

        if (!matchingTimedLines.isEmpty()) {
            return PreviewEntry.lines(matchingTimedLines);
        }
        // A marker in another stream must not hide vocals that are still singing.
        if (matchingMarker != null) return matchingMarker;

        PreviewEntry prelude = preludeEntry(positionMs);
        if (prelude != null) {
            return prelude;
        }

        PreviewEntry trailingInterlude = trailingInterludeEntry(positionMs);
        if (trailingInterlude != null) {
            return trailingInterlude;
        }

        return fallbackLine == null ? null : PreviewEntry.line(fallbackLine);
    }

    private PreviewEntry markerInterludeEntry(LyricsLine line, int lineIndex, int lineCount) {
        long endTimeMs = Math.max(line.endTimeMs, nextPreviewRenderableLineStartAfter(lineIndex));
        long durationMs = endTimeMs > line.startTimeMs ? endTimeMs - line.startTimeMs : 0L;
        long minimumDurationMs = isPreviewMusicNoteInterludeMarkerText(previewInterludeCandidateText(line))
                ? 0L
                : PREVIEW_INTERLUDE_MIN_DURATION_MS;
        if (durationMs <= minimumDurationMs) {
            return null;
        }
        return PreviewEntry.interlude(line.startTimeMs, endTimeMs, previewInstrumentalKind(lineIndex, lineCount));
    }

    private PreviewEntry preludeEntry(long positionMs) {
        int firstIndex = firstPreviewRenderableLineIndex();
        if (firstIndex < 0) {
            return null;
        }
        LyricsLine firstLine = currentLyricsResult.lines.get(firstIndex);
        if (firstLine == null || !firstLine.isTimed() || positionMs >= firstLine.startTimeMs) {
            return null;
        }
        long startTimeMs = 0L;
        long endTimeMs = firstLine.startTimeMs;
        if (endTimeMs - startTimeMs <= PREVIEW_INTERLUDE_MIN_DURATION_MS) {
            return null;
        }
        return PreviewEntry.interlude(startTimeMs, endTimeMs, "prelude");
    }

    private PreviewEntry trailingInterludeEntry(long positionMs) {
        if (!previewAutoInstrumentalBreakEnabled()) {
            return null;
        }
        List<LyricsLine> lines = currentLyricsResult.lines;
        int lineCount = lines.size();
        long latestLyricEnd = -1L;
        for (int index = 0; index < lineCount; index++) {
            LyricsLine line = lines.get(index);
            if (line == null || !line.isTimed() || isPreviewInterludeMarkerText(previewInterludeCandidateText(line))) {
                continue;
            }
            latestLyricEnd = Math.max(latestLyricEnd, previewLastLyricEndTime(line));
            long lyricEndTime = latestLyricEnd;
            if (lyricEndTime < 0L) {
                continue;
            }
            long startTimeMs = lyricEndTime + PREVIEW_TRAILING_INTERLUDE_DELAY_MS;
            long nextLyricStartTime = nextPreviewRenderableLineStartAfter(index);
            long endTimeMs = nextLyricStartTime > startTimeMs
                    ? nextLyricStartTime
                    : (index >= Math.max(0, lineCount - 1) ? previewTrackDurationMs() : 0L);
            long durationMs = endTimeMs > startTimeMs ? endTimeMs - startTimeMs : 0L;
            if (durationMs <= PREVIEW_INTERLUDE_MIN_DURATION_MS) {
                continue;
            }
            if (positionMs >= startTimeMs && positionMs < endTimeMs) {
                return PreviewEntry.interlude(startTimeMs, endTimeMs, nextLyricStartTime > 0L ? "break" : "postlude");
            }
        }
        return null;
    }

    private int firstPreviewRenderableLineIndex() {
        List<LyricsLine> lines = currentLyricsResult.lines;
        for (int index = 0; index < lines.size(); index++) {
            LyricsLine line = lines.get(index);
            if (line == null || !line.isTimed()) {
                continue;
            }
            if (!isPreviewInterludeMarkerText(previewInterludeCandidateText(line))) {
                return index;
            }
        }
        return -1;
    }

    private long nextPreviewRenderableLineStartAfter(int lineIndex) {
        List<LyricsLine> lines = currentLyricsResult.lines;
        for (int index = Math.max(0, lineIndex + 1); index < lines.size(); index++) {
            LyricsLine candidate = lines.get(index);
            if (candidate == null || !candidate.isTimed()) {
                continue;
            }
            if (isPreviewInterludeMarkerText(previewInterludeCandidateText(candidate))) {
                continue;
            }
            return candidate.startTimeMs;
        }
        return 0L;
    }

    private long previewLastLyricEndTime(LyricsLine line) {
        if (line == null) {
            return -1L;
        }
        long lastEnd = previewMaxSyllableEnd(line.syllables, line.endTimeMs);
        if (line.vocalParts != null) {
            for (LyricsLine.VocalPart part : line.vocalParts) {
                lastEnd = Math.max(lastEnd, previewMaxSyllableEnd(part.syllables, line.endTimeMs));
            }
        }
        if (lastEnd >= 0L) {
            return lastEnd;
        }
        return line.endTimeMs > line.startTimeMs ? line.endTimeMs : -1L;
    }

    private long previewMaxSyllableEnd(List<LyricsLine.Syllable> syllables, long fallbackLineEndMs) {
        if (syllables == null || syllables.isEmpty()) {
            return -1L;
        }
        long lastEnd = -1L;
        for (LyricsLine.Syllable syllable : syllables) {
            if (syllable == null) {
                continue;
            }
            long endTime = syllable.endTimeMs > syllable.startTimeMs ? syllable.endTimeMs : fallbackLineEndMs;
            if (endTime >= syllable.startTimeMs) {
                lastEnd = Math.max(lastEnd, endTime);
            }
        }
        return lastEnd;
    }

    private String previewInstrumentalKind(int lineIndex, int lineCount) {
        if (lineIndex == 0) {
            return "prelude";
        }
        if (lineIndex == Math.max(0, lineCount - 1)) {
            return "postlude";
        }
        return "break";
    }

    private String interludePreviewLabel(String kind) {
        if (!interludeLabelsEnabled()) {
            return "";
        }
        if ("prelude".equals(kind)) {
            return ui("interlude.prelude");
        }
        if ("postlude".equals(kind)) {
            return ui("interlude.postlude");
        }
        return ui("interlude.break");
    }

    private boolean interludeLabelsEnabled() {
        return aiLyricsSettings == null || aiLyricsSettings.snapshot().interludeLabelsEnabled;
    }

    private String previewInterludeCandidateText(LyricsLine line) {
        if (line == null) {
            return "";
        }
        String text = line.text == null ? "" : line.text;
        if (!text.trim().isEmpty()) {
            return text;
        }
        StringBuilder builder = new StringBuilder();
        if (line.vocalParts != null) {
            for (LyricsLine.VocalPart part : line.vocalParts) {
                if (part != null && part.text != null) {
                    builder.append(part.text);
                }
            }
        }
        return builder.toString();
    }

    private boolean isPreviewInterludeMarkerText(String text) {
        if (text == null || text.isEmpty()) {
            return true;
        }

        int start = 0;
        int end = text.length();
        while (start < end) {
            if (text.charAt(start) <= ' ') {
                start++;
            } else if (isPreviewHtmlSpaceEntity(text, start, end)) {
                start += 6;
            } else {
                break;
            }
        }
        while (end > start) {
            if (text.charAt(end - 1) <= ' ') {
                end--;
            } else if (isPreviewHtmlSpaceEntityEndingAt(text, start, end)) {
                end -= 6;
            } else {
                break;
            }
        }

        for (int offset = start; offset < end; ) {
            if (isPreviewHtmlSpaceEntity(text, offset, end)) {
                offset += 6;
                continue;
            }
            int codePoint = text.codePointAt(offset);
            if (!isPreviewInterludeMarkerCodePoint(codePoint)) {
                return false;
            }
            offset += Character.charCount(codePoint);
        }
        return true;
    }

    private boolean isPreviewMusicNoteInterludeMarkerText(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }

        boolean containsMusicNote = false;
        for (int offset = 0; offset < text.length(); ) {
            if (isPreviewHtmlSpaceEntity(text, offset, text.length())) {
                offset += 6;
                continue;
            }
            int codePoint = text.codePointAt(offset);
            if (!isPreviewInterludeMarkerCodePoint(codePoint)) {
                return false;
            }
            containsMusicNote |= isPreviewMusicNoteCodePoint(codePoint);
            offset += Character.charCount(codePoint);
        }
        return containsMusicNote;
    }

    private boolean isPreviewMusicNoteCodePoint(int codePoint) {
        return codePoint >= 0x2669 && codePoint <= 0x266C;
    }

    private boolean isPreviewHtmlSpaceEntity(String text, int offset, int end) {
        return end - offset >= 6
                && (text.startsWith("&nbsp;", offset) || text.startsWith("&NBSP;", offset));
    }

    private boolean isPreviewHtmlSpaceEntityEndingAt(String text, int start, int end) {
        return end - start >= 6 && isPreviewHtmlSpaceEntity(text, end - 6, end);
    }

    private boolean isPreviewInterludeMarkerCodePoint(int codePoint) {
        return Character.isWhitespace(codePoint)
                || codePoint == 0x00A0
                || (codePoint >= 0x200B && codePoint <= 0x200D)
                || codePoint == 0xFEFF
                || (codePoint >= 0x2669 && codePoint <= 0x266C);
    }

    private boolean previewAutoInstrumentalBreakEnabled() {
        return aiLyricsSettings == null || aiLyricsSettings.snapshot().autoInstrumentalBreakEnabled;
    }

    private long previewTrackDurationMs() {
        return currentTrack == null ? 0L : currentTrack.durationMs;
    }

    private List<MainLyricPreviewView.PreviewLine> previewLines(List<LyricsLine> activeLines, int previewItems) {
        AiLyricsSettings.Snapshot settings = aiLyricsSettings == null ? null : aiLyricsSettings.snapshot();
        String sourceLang = effectiveSelectedSourceLang();
        if (cachedPreviewRowsLines.equals(activeLines)
                && cachedPreviewRowsSettings == settings
                && cachedPreviewRowsItems == previewItems
                && cachedPreviewRowsGenerating == aiLyricsGenerating
                && cachedPreviewRowsSourceLang.equals(sourceLang)) {
            return cachedPreviewRows;
        }

        List<MainLyricPreviewView.PreviewLine> rows = new ArrayList<>();
        for (LyricsLine line : activeLines) rows.addAll(buildPreviewLines(line, previewItems));
        cachedPreviewRowsLines = new ArrayList<>(activeLines);
        cachedPreviewRowsSettings = settings;
        cachedPreviewRowsSourceLang = sourceLang;
        cachedPreviewRowsItems = previewItems;
        cachedPreviewRowsGenerating = aiLyricsGenerating;
        cachedPreviewRows = rows;
        return rows;
    }

    private List<MainLyricPreviewView.PreviewLine> buildPreviewLines(LyricsLine line, int previewItems) {
        List<MainLyricPreviewView.PreviewLine> rows = new ArrayList<>();
        PreviewText original = originalPreviewText(line);
        if (AiLyricsSettings.previewItemEnabled(previewItems, AiLyricsSettings.PREVIEW_ITEM_ORIGINAL)) {
            addPreviewRow(rows, original.text, original.rubyText, original.syllables, original.kind, AiLyricsSettings.TYPO_MAIN_PREVIEW_ORIGINAL);
        }
        if (AiLyricsSettings.previewItemEnabled(previewItems, AiLyricsSettings.PREVIEW_ITEM_PRONUNCIATION)) {
            addSupplementPreviewRow(
                    rows,
                    line.pronunciationText,
                    aiProviderLoadingText(
                            "loading.pronunciation_provider_format",
                            "loading.pronunciation"
                    ),
                    original.text,
                    original.rubyText,
                    original.syllables,
                    original.kind,
                    isPreviewSupplementGenerating(AiLyricsSettings.PREVIEW_ITEM_PRONUNCIATION, line),
                    AiLyricsSettings.TYPO_MAIN_PREVIEW_PRONUNCIATION
            );
        }
        if (AiLyricsSettings.previewItemEnabled(previewItems, AiLyricsSettings.PREVIEW_ITEM_TRANSLATION)) {
            addSupplementPreviewRow(
                    rows,
                    line.translationText,
                    aiProviderLoadingText(
                            "loading.translation_provider_format",
                            "loading.translation"
                    ),
                    original.text,
                    original.rubyText,
                    original.syllables,
                    original.kind,
                    isPreviewSupplementGenerating(AiLyricsSettings.PREVIEW_ITEM_TRANSLATION, line),
                    AiLyricsSettings.TYPO_MAIN_PREVIEW_TRANSLATION
            );
        }
        if (rows.isEmpty()) {
            addPreviewRow(rows, original.text, original.rubyText, original.syllables, original.kind, AiLyricsSettings.TYPO_MAIN_PREVIEW_ORIGINAL);
        }
        for (int index = 0; index < rows.size(); index++) {
            rows.set(index, rows.get(index).withPlaybackWindow(line.startTimeMs, line.endTimeMs));
        }
        return rows;
    }

    private void clearPreviewRowsCache() {
        cachedPreviewRowsLines = Collections.emptyList();
        cachedPreviewRowsSettings = null;
        cachedPreviewRowsSourceLang = "";
        cachedPreviewRowsItems = -1;
        cachedPreviewRowsGenerating = false;
        cachedPreviewRows = Collections.emptyList();
    }

    private void addSupplementPreviewRow(
            List<MainLyricPreviewView.PreviewLine> rows,
            String text,
            String generatingText,
            String fallback,
            String fallbackRubyText,
            List<LyricsLine.Syllable> fallbackSyllables,
            String fallbackKind,
            boolean generating,
            String slotId
    ) {
        String value = text == null ? "" : text.trim();
        String rubyText = "";
        List<LyricsLine.Syllable> syllables = Collections.emptyList();
        String kind = "vocal";
        if (value.isEmpty()) {
            if (generating) {
                value = generatingText;
            } else {
                value = fallback;
                rubyText = fallbackRubyText == null ? "" : fallbackRubyText.trim();
                syllables = fallbackSyllables == null ? Collections.emptyList() : fallbackSyllables;
                kind = fallbackKind;
            }
        }
        if (samePreviewTextAlreadyShown(rows, value)) {
            return;
        }
        addPreviewRow(rows, value, rubyText, syllables, kind, slotId);
    }

    private void addPreviewRow(List<MainLyricPreviewView.PreviewLine> rows, String text) {
        addPreviewRow(rows, text, Collections.emptyList(), "vocal");
    }

    private void addPreviewRow(
            List<MainLyricPreviewView.PreviewLine> rows,
            String text,
            List<LyricsLine.Syllable> syllables
    ) {
        addPreviewRow(rows, text, syllables, "vocal");
    }

    private void addPreviewRow(
            List<MainLyricPreviewView.PreviewLine> rows,
            String text,
            List<LyricsLine.Syllable> syllables,
            String kind
    ) {
        addPreviewRow(rows, text, syllables, kind, rows.isEmpty()
                ? AiLyricsSettings.TYPO_MAIN_PREVIEW_ORIGINAL
                : AiLyricsSettings.TYPO_MAIN_PREVIEW_PRONUNCIATION);
    }

    private void addPreviewRow(
            List<MainLyricPreviewView.PreviewLine> rows,
            String text,
            List<LyricsLine.Syllable> syllables,
            String kind,
            String slotId
    ) {
        addPreviewRow(rows, text, "", syllables, kind, slotId);
    }

    private void addPreviewRow(
            List<MainLyricPreviewView.PreviewLine> rows,
            String text,
            String rubyText,
            List<LyricsLine.Syllable> syllables,
            String kind,
            String slotId
    ) {
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) {
            return;
        }
        rows.add(new MainLyricPreviewView.PreviewLine(value, rubyText, rows.isEmpty(), syllables, kind, slotId));
    }

    private boolean samePreviewTextAlreadyShown(List<MainLyricPreviewView.PreviewLine> rows, String text) {
        String value = text == null ? "" : text.trim();
        for (MainLyricPreviewView.PreviewLine row : rows) {
            if (row.text.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private boolean isPreviewSupplementGenerating(int item, LyricsLine line) {
        if (!aiLyricsGenerating || aiLyricsSettings == null) {
            return false;
        }
        AiLyricsSettings.Snapshot snapshot = aiLyricsSettings.snapshot();
        String source = effectiveSelectedSourceLang();
        AiLyricsSettings.LanguageRule rule = snapshot.ruleForSource(source);
        if (item == AiLyricsSettings.PREVIEW_ITEM_TRANSLATION) {
            String target = snapshot.resolveTargetLanguage(source);
            return lyricsSupplementTranslationLoading && rule.translationEnabled
                    && !snapshot.shouldSkipTranslation(source, target, Collections.singletonList(line));
        }
        if (item == AiLyricsSettings.PREVIEW_ITEM_PRONUNCIATION) {
            return lyricsSupplementPronunciationLoading && rule.pronunciationEnabled;
        }
        return false;
    }

    private boolean shouldGenerateJapaneseFurigana(AiLyricsSettings.Snapshot snapshot, String sourceLang) {
        return snapshot != null
                && snapshot.japaneseFuriganaEnabled
                && "ja".equalsIgnoreCase(AiLyricsSettings.normalizeLanguageCode(sourceLang))
                && lyricsContainKanji(currentBaseLyricsResult);
    }

    private boolean lyricsContainKanji(LyricsResult result) {
        if (result == null || result.lines == null) {
            return false;
        }
        for (LyricsLine line : result.lines) {
            if (line == null) {
                continue;
            }
            if (containsKanji(line.text)) {
                return true;
            }
            if (line.vocalParts != null) {
                for (LyricsLine.VocalPart part : line.vocalParts) {
                    if (part != null && containsKanji(part.text)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean containsKanji(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (int offset = 0; offset < text.length(); ) {
            int codePoint = text.codePointAt(offset);
            if ((codePoint >= 0x3400 && codePoint <= 0x4DBF)
                    || (codePoint >= 0x4E00 && codePoint <= 0x9FFF)
                    || (codePoint >= 0xF900 && codePoint <= 0xFAFF)) {
                return true;
            }
            offset += Character.charCount(codePoint);
        }
        return false;
    }

    private PreviewText originalPreviewText(LyricsLine line) {
        if (!hasMultiplePreviewVocalParts(line) && line.text != null && !line.text.trim().isEmpty()) {
            String text = line.text.trim();
            return new PreviewText(text, previewLineRubyText(line), karaokeSyllablesForText(text, line.syllables), line.kind);
        }
        StringBuilder builder = new StringBuilder();
        StringBuilder rubyBuilder = new StringBuilder();
        List<LyricsLine.Syllable> syllables = new ArrayList<>();
        boolean syllablesUsable = true;
        for (LyricsLine.VocalPart part : line.vocalParts) {
            if (part.text == null || part.text.trim().isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
                rubyBuilder.append(' ');
                syllables.add(spaceSyllable(syllables, part));
            }
            String partText = part.text.trim();
            builder.append(partText);
            rubyBuilder.append(previewPartRubyText(part, partText));
            List<LyricsLine.Syllable> partSyllables = karaokeSyllablesForText(partText, part.syllables);
            if (partSyllables.isEmpty()) {
                syllablesUsable = false;
            }
            syllables.addAll(partSyllables);
        }
        if (builder.length() == 0) {
            return new PreviewText("♪", "", Collections.emptyList(), line.kind);
        }
        return new PreviewText(
                builder.toString(),
                rubyBuilder.toString(),
                syllablesUsable ? syllables : Collections.emptyList(),
                line.kind
        );
    }

    private String previewLineRubyText(LyricsLine line) {
        if (!previewJapaneseFuriganaEnabled() || line == null) {
            return "";
        }
        return line.furiganaText == null ? "" : line.furiganaText.trim();
    }

    private String previewPartRubyText(LyricsLine.VocalPart part, String fallbackText) {
        if (!previewJapaneseFuriganaEnabled() || part == null) {
            return fallbackText == null ? "" : fallbackText;
        }
        String rubyText = part.furiganaText == null ? "" : part.furiganaText.trim();
        return rubyText.isEmpty() ? (fallbackText == null ? "" : fallbackText) : rubyText;
    }

    private boolean previewJapaneseFuriganaEnabled() {
        return aiLyricsSettings != null && aiLyricsSettings.snapshot().japaneseFuriganaEnabled;
    }

    private boolean hasMultiplePreviewVocalParts(LyricsLine line) {
        if (line == null || line.vocalParts == null) {
            return false;
        }
        int count = 0;
        for (LyricsLine.VocalPart part : line.vocalParts) {
            if (part != null && part.text != null && !part.text.trim().isEmpty()) {
                count++;
                if (count > 1) {
                    return true;
                }
            }
        }
        return false;
    }

    private List<LyricsLine.Syllable> karaokeSyllablesForText(String text, List<LyricsLine.Syllable> syllables) {
        if (text == null || syllables == null || syllables.isEmpty()) {
            return Collections.emptyList();
        }
        String value = text.trim();
        if (value.isEmpty()) {
            return Collections.emptyList();
        }
        StringBuilder builder = new StringBuilder();
        List<LyricsLine.Syllable> usable = new ArrayList<>();
        for (LyricsLine.Syllable syllable : syllables) {
            if (syllable == null || syllable.text == null || syllable.text.isEmpty()) {
                continue;
            }
            builder.append(syllable.text);
            usable.add(syllable);
        }
        return builder.toString().trim().equals(value) ? trimPreviewSyllables(usable) : Collections.emptyList();
    }

    private List<LyricsLine.Syllable> trimPreviewSyllables(List<LyricsLine.Syllable> syllables) {
        if (syllables == null || syllables.isEmpty()) {
            return Collections.emptyList();
        }
        int start = 0;
        int end = syllables.size() - 1;
        while (start <= end && isWhitespaceSyllable(syllables.get(start))) {
            start++;
        }
        while (end >= start && isWhitespaceSyllable(syllables.get(end))) {
            end--;
        }
        if (start > end) {
            return Collections.emptyList();
        }
        return new ArrayList<>(syllables.subList(start, end + 1));
    }

    private boolean isWhitespaceSyllable(LyricsLine.Syllable syllable) {
        if (syllable == null || syllable.text == null || syllable.text.isEmpty()) {
            return true;
        }
        String value = syllable.text;
        for (int offset = 0; offset < value.length(); ) {
            int codePoint = value.codePointAt(offset);
            if (!Character.isWhitespace(codePoint)) {
                return false;
            }
            offset += Character.charCount(codePoint);
        }
        return true;
    }

    private LyricsLine.Syllable spaceSyllable(List<LyricsLine.Syllable> previous, LyricsLine.VocalPart nextPart) {
        long start = previous == null || previous.isEmpty()
                ? (nextPart == null ? 0L : nextPart.startTimeMs)
                : previous.get(previous.size() - 1).endTimeMs;
        long end = nextPart == null ? start : Math.max(start, nextPart.startTimeMs);
        return new LyricsLine.Syllable(" ", start, end);
    }

    private void showLyricsPage(boolean show) {
        if (IvLyricsBridge.isEmbedded(this)) {
            if (!show) {
                finish();
            } else if (lyricsPage != null) {
                lyricsPage.animate().cancel();
                lyricsPage.setVisibility(View.VISIBLE);
                lyricsPage.setTranslationY(0f);
                lyricsPageVisible = true;
                if (mainPage != null) mainPage.setVisibility(View.INVISIBLE);
            }
            return;
        }
        if (isLandscapeLayout()) {
            if (lyricsPage != null) {
                lyricsPage.setVisibility(View.GONE);
                lyricsPage.setTranslationY(0f);
            }
            if (mainPage != null) {
                clearMainPageRevealClip();
            }
            stopLyricsPageSlide();
            lyricsPageVisible = false;
            return;
        }
        if (lyricsPage == null || mainPage == null || show == lyricsPageVisible) {
            return;
        }
        lastBackPressElapsedMs = 0L;
        lyricsPageVisible = show;
        int height = getResources().getDisplayMetrics().heightPixels;
        lyricsPage.animate().cancel();
        mainPage.animate().cancel();
        int slide = beginLyricsPageSlide();

        if (show) {
            resetLyricsPageDragTopPadding(false);
            lyricsPage.setVisibility(View.VISIBLE);
            lyricsPage.bringToFront();
            setLyricsPageCornerRadius(28);
            if (debugPanel != null && debugPanel.getVisibility() == View.VISIBLE) {
                debugPanel.bringToFront();
            }
            // After the system has recreated the app the page opens again behind settings that were open over it.
            if (isSettingsPanelVisible()) settingsPanel.bringToFront();
            lyricsPage.setTranslationY(height);
            lyricsPage.setAlpha(1f);
            applyMainPageRevealClip(height);
            lyricsPage.animate()
                    .translationY(0f)
                    .setInterpolator(SettingsMotion.EMPHASIZED)
                    .setUpdateListener(animation -> applyMainPageRevealClip(lyricsPage.getTranslationY()))
                    .setDuration(330L)
                    .withEndAction(() -> {
                        endLyricsPageSlide(slide);
                        applyMainPageRevealClip(0f);
                        setLyricsPageCornerRadius(0);
                        resetLyricsPageDragTopPadding(false);
                        coverMainPage();
                        maybeShowLyricsMetaTip();
                        requestDefaultRemoteFocus(true);
                    })
                    .start();
        } else {
            dismissLyricsMetaTip();
            setLyricsPageCornerRadius(28);
            lyricsPage.setAlpha(1f);
            applyMainPageRevealClip(lyricsPage.getTranslationY());
            lyricsPage.animate()
                    .translationY(height)
                    .setInterpolator(new DecelerateInterpolator(1.2f))
                    .setUpdateListener(animation -> applyMainPageRevealClip(lyricsPage.getTranslationY()))
                    .setDuration(280L)
                    .withEndAction(() -> {
                        endLyricsPageSlide(slide);
                        lyricsPage.setVisibility(View.GONE);
                        lyricsPage.setTranslationY(0f);
                        clearMainPageRevealClip();
                        setLyricsPageCornerRadius(0);
                        resetLyricsPageDragTopPadding(false);
                        requestDefaultRemoteFocus(true);
                    })
                    .start();
        }
    }

    private boolean isInAppBrowserVisible() {
        return inAppBrowserPage != null
                && inAppBrowserVisible
                && inAppBrowserPage.getVisibility() == View.VISIBLE;
    }

    private void destroyInAppBrowserWebView() {
        stopInAppBrowserSkeletonAnimation();
        if (inAppBrowserWebView == null) {
            return;
        }
        inAppBrowserWebView.stopLoading();
        inAppBrowserWebView.destroy();
        inAppBrowserWebView = null;
    }

    private void openInAppBrowser(String url) {
        String safeUrl = url == null ? "" : url.trim();
        if (safeUrl.isEmpty() || inAppBrowserPage == null || isDestroyed()) {
            return;
        }
        if (!InAppBrowserUrlPolicy.isAllowedInitialUrl(safeUrl, creatorPrivacyLoginInProgress)) {
            appendLog("blocked untrusted in-app browser URL");
            if (InAppBrowserUrlPolicy.isExternalHttpUrl(safeUrl)) {
                openExternalBrowserUrl(safeUrl);
            }
            return;
        }
        inAppBrowserInitialUrl = safeUrl;
        if (inAppBrowserWebView == null) addInAppBrowserWebView();
        applyInAppBrowserChromeTheme();
        showInAppBrowserLoading(true);
        inAppBrowserWebView.stopLoading();
        inAppBrowserWebView.clearHistory();
        inAppBrowserWebView.loadUrl(safeUrl);
        showInAppBrowser(true);
    }

    private void showInAppBrowser(boolean show) {
        if (!show && creatorPrivacyLoginInProgress) {
            creatorPrivacyLoginInProgress = false;
            if (creatorPrivacyRepository != null) {
                creatorPrivacyRepository.cancelDiscordLogin();
            }
            updateCreatorPrivacyControls();
            inAppBrowserCloseEndedLogin = true;
        }
        if (inAppBrowserPage == null || show == inAppBrowserVisible) {
            return;
        }
        lastBackPressElapsedMs = 0L;
        inAppBrowserVisible = show;
        int height = getResources().getDisplayMetrics().heightPixels;
        inAppBrowserPage.animate().cancel();
        int slide = beginInAppBrowserSlide();
        if (show) {
            inAppBrowserCloseEndedLogin = false;
            updateInAppBrowserSheetLayout();
            inAppBrowserPage.setVisibility(View.VISIBLE);
            inAppBrowserPage.bringToFront();
            inAppBrowserPage.setTranslationY(height);
            inAppBrowserPage.animate()
                    .translationY(0f)
                    .setDuration(320L)
                    .withEndAction(() -> endInAppBrowserSlide(slide))
                    .start();
            return;
        }
        inAppBrowserPage.animate()
                .translationY(height)
                .setDuration(260L)
                .withEndAction(() -> {
                    endInAppBrowserSlide(slide);
                    inAppBrowserPage.setVisibility(View.GONE);
                    inAppBrowserPage.setTranslationY(0f);
                    // A page still loading would pulse its hidden skeleton on every frame.
                    stopInAppBrowserSkeletonAnimation();
                })
                .start();
    }

    private void updateInAppBrowserSheetLayout() {
        if (inAppBrowserSheet == null) {
            return;
        }
        ViewGroup.LayoutParams rawParams = inAppBrowserSheet.getLayoutParams();
        if (!(rawParams instanceof FrameLayout.LayoutParams)) {
            return;
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) rawParams;
        int topMargin = inAppBrowserSheetTopMarginPx();
        if (params.topMargin == topMargin) {
            return;
        }
        params.topMargin = topMargin;
        inAppBrowserSheet.setLayoutParams(params);
    }

    private void applyInAppBrowserChromeTheme() {
        int background = inAppBrowserBackgroundColor();
        if (inAppBrowserSheet != null) {
            inAppBrowserSheet.setBackground(topRoundDrawable(background, dp(24)));
        }
        if (inAppBrowserWebView != null) {
            inAppBrowserWebView.setBackgroundColor(background);
        }
        if (inAppBrowserHandleView != null) {
            inAppBrowserHandleView.setBackground(roundDrawable(inAppBrowserHandleColor(), dp(1.5f)));
        }
        rebuildInAppBrowserLoadingView();
    }

    private void rebuildInAppBrowserLoadingView() {
        if (inAppBrowserSheet == null) {
            return;
        }
        boolean wasVisible = inAppBrowserLoadingView != null && inAppBrowserLoadingView.getVisibility() == View.VISIBLE;
        if (inAppBrowserLoadingView != null) {
            inAppBrowserSheet.removeView(inAppBrowserLoadingView);
        }
        inAppBrowserLoadingView = buildInAppBrowserLoadingView();
        inAppBrowserLoadingView.setVisibility(wasVisible ? View.VISIBLE : View.GONE);
        inAppBrowserSheet.addView(inAppBrowserLoadingView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        if (inAppBrowserHandleTouchTarget != null) {
            inAppBrowserHandleTouchTarget.bringToFront();
        }
        if (wasVisible) {
            startInAppBrowserSkeletonAnimation();
        }
    }

    private int inAppBrowserBackgroundColor() {
        return isDeviceNightMode() ? Color.rgb(14, 17, 22) : Color.rgb(251, 251, 252);
    }

    private int inAppBrowserSurfaceColor() {
        return isDeviceNightMode() ? Color.rgb(25, 28, 34) : Color.WHITE;
    }

    private int inAppBrowserSkeletonColor() {
        return isDeviceNightMode() ? Color.rgb(45, 49, 58) : Color.rgb(236, 238, 241);
    }

    private int inAppBrowserSkeletonStrongColor() {
        return isDeviceNightMode() ? Color.rgb(58, 63, 72) : Color.rgb(224, 227, 232);
    }

    private int inAppBrowserHandleColor() {
        return isDeviceNightMode() ? Color.argb(86, 255, 255, 255) : Color.argb(78, 14, 17, 22);
    }

    private boolean isDeviceNightMode() {
        int mask = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mask == Configuration.UI_MODE_NIGHT_YES;
    }

    private int inAppBrowserSheetTopMarginPx() {
        int topInset = inAppBrowserTopInsetPx;
        int margin = topInset + dp(2);
        return Math.max(dp(isLandscapeLayout() ? 8 : 18), margin);
    }

    @SuppressWarnings("deprecation")
    private int statusBarInsetPx() {
        Window window = getWindow();
        View decor = window == null ? null : window.getDecorView();
        WindowInsets insets = decor == null ? null : decor.getRootWindowInsets();
        if (insets == null) {
            return 0;
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? insets.getInsets(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()).top
                : insets.getSystemWindowInsetTop();
    }

    private void injectInAppBrowserProfileCss(WebView view, String url) {
        if (view == null || !isLyricsProfileUrl(url)) {
            return;
        }
        String theme = isDeviceNightMode() ? "dark" : "light";
        String css = ".login-btn,"
                + ".credit[href*=\"github.com/ivLis-Studio/ivLyrics\"],"
                + ".theme-toggle,"
                + ".topbar .handle,"
                + ".topbar .handle .dot{display:none!important;}"
                + "html,body,.page,.shell,.profile,.tracks,.track,*{"
                + "-webkit-user-select:none!important;"
                + "user-select:none!important;"
                + "-webkit-touch-callout:none!important;}"
                + "img,a{"
                + "-webkit-user-drag:none!important;"
                + "user-drag:none!important;}"
                + ".page{padding-bottom:28px!important;}";
        String js = "(function(){"
                + "var theme=" + JSONObject.quote(theme) + ";"
                + "try{localStorage.setItem('ivlyrics_profile_theme',theme);}catch(error){}"
                + "document.documentElement.dataset.theme=theme;"
                + "document.documentElement.style.colorScheme=theme;"
                + "var id='ivlyrics-android-profile-style';"
                + "var old=document.getElementById(id);"
                + "if(old){old.remove();}"
                + "var style=document.createElement('style');"
                + "style.id=id;"
                + "style.textContent=" + JSONObject.quote(css) + ";"
                + "(document.head||document.documentElement).appendChild(style);"
                + "var block=function(event){event.preventDefault();return false;};"
                + "document.addEventListener('contextmenu',block,true);"
                + "document.addEventListener('selectstart',block,true);"
                + "document.addEventListener('dragstart',block,true);"
                + "document.oncontextmenu=function(){return false;};"
                + "})();";
        view.evaluateJavascript(js, null);
    }

    private boolean isLyricsProfileUrl(String url) {
        try {
            Uri uri = Uri.parse(url == null ? "" : url.trim());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath();
            return "lyrics.ivl.is".equals(host) && path.startsWith("/@");
        } catch (Exception ignored) {
            return false;
        }
    }

    private FrameLayout buildInAppBrowserLoadingView() {
        inAppBrowserSkeletonPulseViews.clear();
        FrameLayout overlay = new FrameLayout(this);
        overlay.setClickable(true);
        overlay.setBackgroundColor(inAppBrowserBackgroundColor());

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setPadding(dp(16), dp(28), dp(16), dp(18));
        overlay.addView(shell, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout topbar = new LinearLayout(this);
        topbar.setOrientation(LinearLayout.HORIZONTAL);
        topbar.setGravity(Gravity.CENTER_VERTICAL);
        shell.addView(topbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
        ));
        topbar.addView(skeletonBlock(inAppBrowserSkeletonStrongColor(), 118, 16, 8));
        View spacer = new View(this);
        topbar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        topbar.addView(skeletonBlock(inAppBrowserSkeletonColor(), 40, 34, 17));
        topbar.addView(skeletonBlock(inAppBrowserSkeletonColor(), 76, 34, 17), leftMargin(wrapFixed(dp(76), dp(34)), dp(8)));

        LinearLayout profile = new LinearLayout(this);
        profile.setOrientation(LinearLayout.VERTICAL);
        profile.setPadding(dp(20), dp(20), dp(20), dp(18));
        profile.setBackground(roundDrawable(inAppBrowserSurfaceColor(), dp(22)));
        LinearLayout.LayoutParams profileParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        profileParams.topMargin = dp(10);
        shell.addView(profile, profileParams);

        LinearLayout profileTop = new LinearLayout(this);
        profileTop.setGravity(Gravity.CENTER_VERTICAL);
        profileTop.setOrientation(LinearLayout.HORIZONTAL);
        profile.addView(profileTop, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(82)
        ));
        profileTop.addView(skeletonBlock(inAppBrowserSkeletonStrongColor(), 78, 78, 39));
        LinearLayout profileText = new LinearLayout(this);
        profileText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams profileTextParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        profileTextParams.leftMargin = dp(16);
        profileTop.addView(profileText, profileTextParams);
        profileText.addView(skeletonBlock(inAppBrowserSkeletonStrongColor(), 142, 24, 10));
        profileText.addView(skeletonBlock(inAppBrowserSkeletonColor(), 190, 14, 7), topMargin(wrapFixed(dp(190), dp(14)), dp(10)));
        profileText.addView(skeletonBlock(inAppBrowserSkeletonColor(), 98, 14, 7), topMargin(wrapFixed(dp(98), dp(14)), dp(8)));

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams statsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(54)
        );
        statsParams.topMargin = dp(18);
        profile.addView(stats, statsParams);
        stats.addView(skeletonBlock(inAppBrowserSkeletonColor(), 0, 54, 14), new LinearLayout.LayoutParams(0, dp(54), 1f));
        stats.addView(skeletonBlock(inAppBrowserSkeletonColor(), 0, 54, 14), leftMargin(new LinearLayout.LayoutParams(0, dp(54), 1f), dp(10)));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tabsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(40)
        );
        tabsParams.topMargin = dp(16);
        shell.addView(tabs, tabsParams);
        tabs.addView(skeletonBlock(inAppBrowserSkeletonStrongColor(), 92, 34, 17));
        tabs.addView(skeletonBlock(inAppBrowserSkeletonColor(), 82, 34, 17), leftMargin(wrapFixed(dp(82), dp(34)), dp(8)));

        for (int index = 0; index < 5; index++) {
            shell.addView(buildInAppBrowserSkeletonTrack(index), topMargin(matchWrap(), dp(index == 0 ? 10 : 9)));
        }
        return overlay;
    }

    private LinearLayout buildInAppBrowserSkeletonTrack(int index) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(12), dp(12));
        row.setBackground(roundDrawable(inAppBrowserSurfaceColor(), dp(18)));
        row.addView(skeletonBlock(inAppBrowserSkeletonColor(), 44, 44, 14));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textParams.leftMargin = dp(12);
        row.addView(text, textParams);
        text.addView(skeletonBlock(inAppBrowserSkeletonStrongColor(), index % 2 == 0 ? 184 : 138, 17, 8));
        text.addView(skeletonBlock(inAppBrowserSkeletonColor(), index % 3 == 0 ? 126 : 162, 13, 7), topMargin(wrapFixed(dp(index % 3 == 0 ? 126 : 162), dp(13)), dp(9)));
        row.addView(skeletonBlock(inAppBrowserSkeletonColor(), 34, 34, 17));
        return row;
    }

    private View skeletonBlock(int color, int widthDp, int heightDp, int radiusDp) {
        View view = new View(this);
        view.setBackground(roundDrawable(color, dp(radiusDp)));
        view.setAlpha(0.78f);
        inAppBrowserSkeletonPulseViews.add(view);
        if (widthDp > 0 && heightDp > 0) {
            view.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), dp(heightDp)));
        }
        return view;
    }

    private LinearLayout.LayoutParams wrapFixed(int widthPx, int heightPx) {
        return new LinearLayout.LayoutParams(widthPx, heightPx);
    }

    private void showInAppBrowserLoading(boolean show) {
        if (inAppBrowserLoadingView == null) {
            return;
        }
        inAppBrowserLoadingView.animate().cancel();
        if (show) {
            inAppBrowserLoadingView.setAlpha(1f);
            inAppBrowserLoadingView.setVisibility(View.VISIBLE);
            inAppBrowserLoadingView.bringToFront();
            if (inAppBrowserHandleTouchTarget != null) {
                inAppBrowserHandleTouchTarget.bringToFront();
            }
            startInAppBrowserSkeletonAnimation();
            return;
        }
        inAppBrowserLoadingView.animate()
                .alpha(0f)
                .setDuration(160L)
                .withEndAction(() -> {
                    inAppBrowserLoadingView.setVisibility(View.GONE);
                    inAppBrowserLoadingView.setAlpha(1f);
                    stopInAppBrowserSkeletonAnimation();
                })
                .start();
    }

    private void startInAppBrowserSkeletonAnimation() {
        if (inAppBrowserSkeletonAnimator != null && inAppBrowserSkeletonAnimator.isStarted()) {
            return;
        }
        inAppBrowserSkeletonAnimator = ValueAnimator.ofFloat(0.58f, 1f);
        inAppBrowserSkeletonAnimator.setDuration(860L);
        inAppBrowserSkeletonAnimator.setRepeatCount(ValueAnimator.INFINITE);
        inAppBrowserSkeletonAnimator.setRepeatMode(ValueAnimator.REVERSE);
        inAppBrowserSkeletonAnimator.addUpdateListener(animation -> {
            float alpha = (float) animation.getAnimatedValue();
            for (int index = 0; index < inAppBrowserSkeletonPulseViews.size(); index++) {
                inAppBrowserSkeletonPulseViews.get(index).setAlpha(alpha);
            }
        });
        inAppBrowserSkeletonAnimator.start();
    }

    private void stopInAppBrowserSkeletonAnimation() {
        if (inAppBrowserSkeletonAnimator == null) {
            return;
        }
        inAppBrowserSkeletonAnimator.cancel();
        inAppBrowserSkeletonAnimator = null;
    }

    private void attachInAppBrowserSwipe(View view) {
        view.setClickable(true);
        view.setOnTouchListener((target, event) -> {
            if (pageVelocityTracker != null) {
                pageVelocityTracker.addMovement(event);
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    recyclePageVelocityTracker();
                    pageVelocityTracker = VelocityTracker.obtain();
                    pageVelocityTracker.addMovement(event);
                    pageDragStartY = event.getRawY();
                    pageDragStartTranslationY = inAppBrowserPage == null ? 0f : inAppBrowserPage.getTranslationY();
                    pageDragging = false;
                    beginInAppBrowserTouch();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dy = event.getRawY() - pageDragStartY;
                    if (Math.abs(dy) > dp(10)) {
                        pageDragging = true;
                    }
                    if (inAppBrowserSlideTouch) {
                        carrySlidingInAppBrowser(event.getRawY(), Math.abs(dy) > dp(10));
                    } else if (inAppBrowserVisible) {
                        applyInAppBrowserDragTranslation(Math.max(0f, pageDragStartTranslationY + dy));
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    float releaseVelocityY = pageVelocityY();
                    if (inAppBrowserSlideTouch) {
                        endSlidingInAppBrowserTouch(releaseVelocityY);
                    } else if (pageDragging && inAppBrowserVisible) {
                        settleInAppBrowserDrag(releaseVelocityY);
                    } else {
                        target.performClick();
                    }
                    settleInAppBrowserLeftMidway(releaseVelocityY);
                    recyclePageVelocityTracker();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    pageDragging = false;
                    if (inAppBrowserSlideTouch) {
                        endSlidingInAppBrowserTouch(0f);
                    } else if (inAppBrowserVisible) {
                        settleInAppBrowserDrag(0f);
                    }
                    settleInAppBrowserLeftMidway(0f);
                    recyclePageVelocityTracker();
                    return true;
                default:
                    return true;
            }
        });
    }

    private void attachInAppBrowserContentSwipe(AccessibleWebView view) {
        view.setOnTouchListener((target, event) -> {
            if (pageVelocityTracker != null) {
                pageVelocityTracker.addMovement(event);
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    recyclePageVelocityTracker();
                    pageVelocityTracker = VelocityTracker.obtain();
                    pageVelocityTracker.addMovement(event);
                    pageDragStartX = event.getRawX();
                    pageDragStartY = event.getRawY();
                    pageDragStartTranslationY = inAppBrowserPage == null ? 0f : inAppBrowserPage.getTranslationY();
                    pageDragging = false;
                    beginInAppBrowserTouch();
                    // A touch on a sliding sheet belongs to the slide: the page gets no tap or scroll.
                    return inAppBrowserSlideTouch;
                case MotionEvent.ACTION_MOVE: {
                    float dx = event.getRawX() - pageDragStartX;
                    float dy = event.getRawY() - pageDragStartY;
                    if (inAppBrowserSlideTouch) {
                        carrySlidingInAppBrowser(event.getRawY(),
                                Math.abs(dy) > dp(14) && Math.abs(dy) > Math.abs(dx) * 1.2f);
                        return true;
                    }
                    if (!pageDragging) {
                        boolean downwardIntent = dy > dp(14) && dy > Math.abs(dx) * 1.2f;
                        if (!inAppBrowserVisible || !downwardIntent || target.canScrollVertically(-1)) {
                            return false;
                        }
                        pageDragging = true;
                        if (target.getParent() != null) {
                            target.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                    }
                    applyInAppBrowserDragTranslation(Math.max(0f, pageDragStartTranslationY + dy));
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    if (target.getParent() != null) {
                        target.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    if (inAppBrowserSlideTouch) {
                        float releaseVelocityY = pageVelocityY();
                        endSlidingInAppBrowserTouch(releaseVelocityY);
                        settleInAppBrowserLeftMidway(releaseVelocityY);
                        recyclePageVelocityTracker();
                        return true;
                    }
                    if (!pageDragging) {
                        target.performClick();
                        recyclePageVelocityTracker();
                        return false;
                    }
                    settleInAppBrowserDrag(pageVelocityY());
                    recyclePageVelocityTracker();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    if (target.getParent() != null) {
                        target.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    if (inAppBrowserSlideTouch) {
                        endSlidingInAppBrowserTouch(0f);
                        settleInAppBrowserLeftMidway(0f);
                        pageDragging = false;
                        recyclePageVelocityTracker();
                        return true;
                    }
                    if (pageDragging && inAppBrowserVisible) {
                        settleInAppBrowserDrag(0f);
                    }
                    pageDragging = false;
                    recyclePageVelocityTracker();
                    return false;
                default:
                    return inAppBrowserSlideTouch;
            }
        });
    }

    private void applyInAppBrowserDragTranslation(float translationY) {
        if (inAppBrowserPage == null) {
            return;
        }
        int height = getResources().getDisplayMetrics().heightPixels;
        inAppBrowserPage.setTranslationY(Math.max(0f, Math.min(height, translationY)));
    }

    private void settleInAppBrowserDrag(float velocityY) {
        if (inAppBrowserPage == null) {
            return;
        }
        int height = getResources().getDisplayMetrics().heightPixels;
        float translationY = Math.max(0f, inAppBrowserPage.getTranslationY());
        boolean shouldClose = translationY > height * 0.24f || (velocityY > dp(1100) && translationY > dp(36));
        if (shouldClose) {
            showInAppBrowser(false);
            return;
        }
        // Only a settle that moves the sheet is a slide; from rest nothing moves.
        int slide = translationY > 0.5f ? beginInAppBrowserSlide() : -1;
        if (slide < 0) {
            stopInAppBrowserSlide();
        }
        inAppBrowserPage.animate()
                .translationY(0f)
                .setDuration(210L)
                .withEndAction(() -> endInAppBrowserSlide(slide))
                .start();
    }

    /**
     * As {@link #beginPageTouch} for the in-app browser sheet's handle and page: a touch-down
     * stops the sheet's motion, except while it slides open, closed or back on its own, which
     * stopping left it wherever it was.
     */
    private void beginInAppBrowserTouch() {
        inAppBrowserSlideCarried = false;
        inAppBrowserSlideTouch = isInAppBrowserSliding();
        if (inAppBrowserSlideTouch) {
            return;
        }
        if (inAppBrowserPage != null) {
            inAppBrowserPage.animate().cancel();
        }
        stopInAppBrowserSlide();
    }

    /**
     * As {@link #carrySlidingLyricsPage}: once that touch is a drag while the slide still runs,
     * the sheet stops where the slide has brought it and follows the finger from there. A close
     * that ended a Discord login is left to finish, since that login could not resume.
     */
    private void carrySlidingInAppBrowser(float rawY, boolean dragging) {
        if (!inAppBrowserSlideCarried) {
            if (!dragging || !isInAppBrowserSliding() || (!inAppBrowserVisible && inAppBrowserCloseEndedLogin)) {
                return;
            }
            inAppBrowserPage.animate().cancel();
            stopInAppBrowserSlide();
            inAppBrowserVisible = true;
            inAppBrowserSlideCarried = true;
            pageDragStartY = rawY;
            pageDragStartTranslationY = inAppBrowserPage.getTranslationY();
        }
        if (inAppBrowserVisible) {
            applyInAppBrowserDragTranslation(pageDragStartTranslationY + (rawY - pageDragStartY));
        }
    }

    /** That touch ends: a sheet it carries settles by the usual rule; otherwise its slide went on. */
    private void endSlidingInAppBrowserTouch(float velocityY) {
        boolean carried = inAppBrowserSlideCarried;
        inAppBrowserSlideTouch = false;
        inAppBrowserSlideCarried = false;
        if (carried && inAppBrowserVisible) {
            settleInAppBrowserDrag(velocityY);
        }
    }

    /**
     * No touch on the sheet ends with it between its rest states. If neither its own slide nor
     * a settle moves it on (a handle tap drags it by the finger's few pixels of travel), it
     * settles from where it is.
     */
    private void settleInAppBrowserLeftMidway(float velocityY) {
        if (inAppBrowserPage == null || inAppBrowserSliding || inAppBrowserPage.getVisibility() != View.VISIBLE) {
            return;
        }
        if (!inAppBrowserVisible) {
            // A close that something stopped: it continues from where it is.
            inAppBrowserVisible = true;
            showInAppBrowser(false);
        } else if (inAppBrowserPage.getTranslationY() > 0.5f) {
            settleInAppBrowserDrag(velocityY);
        }
    }

    /** The sheet is moving on its own (open, close or settle), not following a finger. */
    private boolean isInAppBrowserSliding() {
        return inAppBrowserSliding && inAppBrowserPage != null && inAppBrowserPage.getVisibility() == View.VISIBLE;
    }

    private int beginInAppBrowserSlide() {
        inAppBrowserSliding = true;
        return ++inAppBrowserSlide;
    }

    private void endInAppBrowserSlide(int slide) {
        if (slide == inAppBrowserSlide) {
            inAppBrowserSliding = false;
        }
    }

    /** The slide was canceled, or the sheet was rebuilt at rest. */
    private void stopInAppBrowserSlide() {
        inAppBrowserSlide++;
        inAppBrowserSliding = false;
    }

    private boolean shouldOpenBrowserNavigationExternally(String url) {
        String safeUrl = url == null ? "" : url.trim();
        if (safeUrl.isEmpty() || "about:blank".equalsIgnoreCase(safeUrl)) {
            return false;
        }
        if (!InAppBrowserUrlPolicy.isExternalHttpUrl(safeUrl)) {
            appendLog("blocked non-HTTP in-app browser navigation");
            return true;
        }
        if (normalizeBrowserUrl(safeUrl).equals(normalizeBrowserUrl(inAppBrowserInitialUrl))) {
            return false;
        }
        if (isSameLyricsProfileNavigation(safeUrl, inAppBrowserInitialUrl)) {
            return false;
        }
        openExternalBrowserUrl(safeUrl);
        return true;
    }

    private boolean consumeCreatorPrivacyLoginRedirect(String url) {
        if (!creatorPrivacyLoginInProgress) {
            return false;
        }
        try {
            Uri uri = Uri.parse(url == null ? "" : url.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (!"spotify".equals(scheme) || !"ivlyrics".equals(host)) {
                return false;
            }
            String action = uri.getQueryParameter("action");
            String loginToken = uri.getQueryParameter("loginToken");
            if (!"discord-auth".equals(action) || loginToken == null || loginToken.trim().isEmpty()) {
                return false;
            }
            finishCreatorPrivacyLogin(loginToken);
            return true;
        } catch (Exception error) {
            appendLog("creator privacy login redirect failed: " + error.getMessage());
            return false;
        }
    }

    private boolean isCreatorPrivacyLoginWebUrl(String url) {
        return InAppBrowserUrlPolicy.isAllowedCreatorLoginUrl(url);
    }

    private boolean isSameLyricsProfileNavigation(String nextUrl, String initialUrl) {
        String nextPath = lyricsProfilePath(nextUrl);
        String initialPath = lyricsProfilePath(initialUrl);
        return !nextPath.isEmpty() && nextPath.equals(initialPath);
    }

    private String lyricsProfilePath(String url) {
        try {
            Uri uri = Uri.parse(url == null ? "" : url.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (!("http".equals(scheme) || "https".equals(scheme)) || !"lyrics.ivl.is".equals(host)) {
                return "";
            }
            String path = uri.getPath() == null ? "" : uri.getPath();
            while (path.endsWith("/") && path.length() > 1) {
                path = path.substring(0, path.length() - 1);
            }
            if (!path.startsWith("/@") || path.indexOf('/', 2) >= 0) {
                return "";
            }
            return path;
        } catch (Exception ignored) {
            return "";
        }
    }

    private String normalizeBrowserUrl(String url) {
        try {
            Uri uri = Uri.parse(url == null ? "" : url.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath();
            while (path.endsWith("/") && path.length() > 1) {
                path = path.substring(0, path.length() - 1);
            }
            String query = uri.getQuery() == null ? "" : "?" + uri.getQuery();
            return scheme + "://" + host + path + query;
        } catch (Exception ignored) {
            return url == null ? "" : url.trim();
        }
    }

    private void openExternalBrowserUrl(String url) {
        if (!InAppBrowserUrlPolicy.isExternalHttpUrl(url)) {
            appendLog("blocked non-HTTP external browser URL");
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception error) {
            appendLog("external browser open failed: " + error.getMessage());
        }
    }

    private void attachPageSwipe(View view, boolean opensLyrics, boolean tapOpens) {
        if (opensLyrics && isLandscapeLayout()) {
            return;
        }
        view.setOnTouchListener((target, event) -> {
            if (pageVelocityTracker != null) {
                pageVelocityTracker.addMovement(event);
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    recyclePageVelocityTracker();
                    pageVelocityTracker = VelocityTracker.obtain();
                    pageVelocityTracker.addMovement(event);
                    pageDragStartY = event.getRawY();
                    hostLyricsDragging = false;
                    pageDragStartTranslationY = lyricsActivityHost != null
                            ? rootView.getTranslationY()
                            : (lyricsPage == null ? 0f : lyricsPage.getTranslationY());
                    pageDragging = false;
                    beginPageTouch();
                    if (!opensLyrics) {
                        pressHostDragHandle();
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dy = event.getRawY() - pageDragStartY;
                    if (Math.abs(dy) > dp(12)) {
                        pageDragging = true;
                    }
                    if (pageSlideTouch) {
                        carrySlidingLyricsPage(event.getRawY());
                    } else if (!opensLyrics && lyricsPageVisible) {
                        float translation = Math.max(0f, pageDragStartTranslationY + dy);
                        applyLyricsDragTranslation(translation);
                    }
                    return true;
                case MotionEvent.ACTION_UP: {
                    float releaseVelocityY = pageVelocityY();
                    float releaseDy = event.getRawY() - pageDragStartY;
                    if (pageSlideTouch) {
                        endSlidingPageTouch(releaseVelocityY);
                    } else if (opensLyrics) {
                        if (releaseDy < -dp(56) || (tapOpens && !pageDragging)) {
                            showLyricsPage(true);
                            target.performClick();
                        }
                    } else if (lyricsPageVisible) {
                        settleLyricsDrag(releaseVelocityY);
                    }
                    settleLyricsPageLeftMidway(releaseVelocityY);
                    recyclePageVelocityTracker();
                    releaseHostDragHandle();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    pageDragging = false;
                    if (pageSlideTouch) {
                        endSlidingPageTouch(0f);
                    } else if (!opensLyrics && lyricsPageVisible) {
                        settleLyricsDrag(0f);
                    }
                    settleLyricsPageLeftMidway(0f);
                    recyclePageVelocityTracker();
                    releaseHostDragHandle();
                    return true;
                default:
                    return true;
            }
        });
    }

    private void attachLyricsMetaSwipe(View view) {
        makeRemoteFocusable(view);
        view.setClickable(true);
        view.setOnClickListener(target -> handleLyricsMetaTap());
        view.setOnLongClickListener(target -> {
            handleLyricsMetaLongPress(target);
            return true;
        });
        view.setOnTouchListener((target, event) -> {
            if (pageVelocityTracker != null) {
                pageVelocityTracker.addMovement(event);
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    recyclePageVelocityTracker();
                    pageVelocityTracker = VelocityTracker.obtain();
                    pageVelocityTracker.addMovement(event);
                    pageDragStartY = event.getRawY();
                    hostLyricsDragging = false;
                    pageDragStartTranslationY = lyricsActivityHost != null
                            ? rootView.getTranslationY()
                            : (lyricsPage == null ? 0f : lyricsPage.getTranslationY());
                    pageDragging = false;
                    beginPageTouch();
                    if (pageSlideTouch) {
                        // The title slides away beneath the finger: no long press, no click.
                        cancelLyricsMetaLongPress();
                        lyricsMetaLongPressTriggered = false;
                    } else {
                        scheduleLyricsMetaLongPress(target);
                    }
                    if (target.getParent() != null) {
                        target.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    pressHostDragHandle();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    if (lyricsMetaLongPressTriggered) {
                        return true;
                    }
                    float dy = event.getRawY() - pageDragStartY;
                    if (Math.abs(dy) > dp(12)) {
                        pageDragging = true;
                        cancelLyricsMetaLongPress();
                    }
                    if (pageSlideTouch) {
                        carrySlidingLyricsPage(event.getRawY());
                    } else if (lyricsPageVisible) {
                        applyLyricsDragTranslation(Math.max(0f, pageDragStartTranslationY + dy));
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    float releaseVelocityY = pageVelocityY();
                    cancelLyricsMetaLongPress();
                    if (target.getParent() != null) {
                        target.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    if (pageSlideTouch) {
                        endSlidingPageTouch(releaseVelocityY);
                    } else if (lyricsMetaLongPressTriggered) {
                        lyricsMetaLongPressTriggered = false;
                    } else if (pageDragging && lyricsPageVisible) {
                        settleLyricsDrag(releaseVelocityY);
                    } else {
                        target.performClick();
                    }
                    settleLyricsPageLeftMidway(releaseVelocityY);
                    recyclePageVelocityTracker();
                    releaseHostDragHandle();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    cancelLyricsMetaLongPress();
                    lyricsMetaLongPressTriggered = false;
                    if (target.getParent() != null) {
                        target.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    pageDragging = false;
                    if (pageSlideTouch) {
                        endSlidingPageTouch(0f);
                    } else if (lyricsPageVisible) {
                        settleLyricsDrag(0f);
                    }
                    settleLyricsPageLeftMidway(0f);
                    recyclePageVelocityTracker();
                    releaseHostDragHandle();
                    return true;
                default:
                    return true;
            }
        });
    }

    /** A drag of the hosted page may follow this touch; the host can prepare what it reveals. */
    private void pressHostDragHandle() {
        // Each touch-down starts a new gesture, even if an earlier one never reported its end.
        if (lyricsActivityHost == null || !lyricsPageVisible) {
            return;
        }
        hostDragHandlePressed = true;
        lyricsActivityHost.dragHandlePressed();
    }

    private void releaseHostDragHandle() {
        if (!hostDragHandlePressed) {
            return;
        }
        hostDragHandlePressed = false;
        if (lyricsActivityHost != null) {
            lyricsActivityHost.dragHandleReleased();
        }
    }

    /**
     * A touch-down on the page or one of its drag handles stops the page's motion, as it always
     * has, except while the standalone page slides open, closed or back on its own: stopping
     * that slide left the page wherever it was. Such a touch leaves the slide running; see
     * {@link #carrySlidingLyricsPage}.
     */
    private void beginPageTouch() {
        pageSlideCarried = false;
        pageSlideTouch = isLyricsPageSliding();
        if (pageSlideTouch) {
            return;
        }
        if (lyricsPage != null) {
            lyricsPage.animate().cancel();
        }
        stopLyricsPageSlide();
        if (mainPage != null) {
            mainPage.animate().cancel();
        }
    }

    /**
     * Once a touch that began on the sliding page moves like a drag while the slide still runs,
     * the page stops where the slide has brought it and follows the finger from there: the
     * finger's travel before that point does not move it, and its top padding stays as it slid,
     * so nothing jumps. A touch that has not moved that far leaves the slide alone.
     */
    private void carrySlidingLyricsPage(float rawY) {
        if (!pageSlideCarried) {
            if (Math.abs(rawY - pageDragStartY) <= dp(12) || !isLyricsPageSliding()) {
                return;
            }
            lyricsPage.animate().cancel();
            stopLyricsPageSlide();
            lyricsPageVisible = true;
            pageSlideCarried = true;
            pageDragStartY = rawY;
            pageDragStartTranslationY = lyricsPage.getTranslationY();
        }
        if (lyricsPageVisible) {
            applyLyricsDragTranslation(pageDragStartTranslationY + (rawY - pageDragStartY));
        }
    }

    /** That touch ends: a page it carries settles by the usual rule; otherwise its slide went on. */
    private void endSlidingPageTouch(float velocityY) {
        boolean carried = pageSlideCarried;
        pageSlideTouch = false;
        pageSlideCarried = false;
        if (carried && lyricsPageVisible) {
            settleLyricsDrag(velocityY);
        }
    }

    /**
     * No page touch ends with the standalone page between its rest states. If neither its own
     * slide nor a settle moves it on (a title tap or long press drags it by the finger's few
     * pixels of travel), it settles from where it is.
     */
    private void settleLyricsPageLeftMidway(float velocityY) {
        if (lyricsActivityHost != null || IvLyricsBridge.isEmbedded(this) || isLandscapeLayout()
                || lyricsPage == null || mainPage == null || lyricsPageSliding
                || lyricsPage.getVisibility() != View.VISIBLE) {
            return;
        }
        if (!lyricsPageVisible) {
            // A close that something stopped: it continues from where it is.
            lyricsPageVisible = true;
            showLyricsPage(false);
        } else if (lyricsPage.getTranslationY() > 0.5f) {
            settleLyricsDrag(velocityY);
        }
    }

    /** The standalone page is moving on its own (open, close or settle), not following a finger. */
    private boolean isLyricsPageSliding() {
        return lyricsPageSliding && lyricsActivityHost == null && lyricsPage != null
                && lyricsPage.getVisibility() == View.VISIBLE;
    }

    private int beginLyricsPageSlide() {
        lyricsPageSliding = true;
        return ++lyricsPageSlide;
    }

    private void endLyricsPageSlide(int slide) {
        if (slide == lyricsPageSlide) {
            lyricsPageSliding = false;
        }
    }

    /** The slide was canceled, or the page was hidden or rebuilt at rest. */
    private void stopLyricsPageSlide() {
        lyricsPageSlide++;
        lyricsPageSliding = false;
    }

    private static final class AccessibleWebView extends WebView {
        AccessibleWebView(Context context) {
            super(context);
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }
    }

    private void updateArtworkTapHint(View view) {
        if (view == null) return;
        boolean opensLp = aiLyricsSettings == null || aiLyricsSettings.albumArtOpenLp();
        view.setContentDescription(opensLp
                ? ui("vinyl.open_hint") + ". " + ui("vinyl.tmi_hint")
                : ui("vinyl.tmi_hint"));
    }

    private void attachArtworkSwipe(View view) {
        makeRemoteFocusable(view);
        view.setClickable(true);
        view.setLongClickable(true);
        updateArtworkTapHint(view);
        view.setOnClickListener(target -> {
            if (aiLyricsSettings == null || aiLyricsSettings.albumArtOpenLp()) showVinylMode(true);
        });
        view.setOnTouchListener((target, event) -> {
            if (artworkVelocityTracker != null) {
                artworkVelocityTracker.addMovement(event);
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    recycleArtworkVelocityTracker();
                    artworkVelocityTracker = VelocityTracker.obtain();
                    artworkVelocityTracker.addMovement(event);
                    artworkSwipeStartX = event.getRawX();
                    artworkSwipeStartY = event.getRawY();
                    artworkSwipeDragging = false;
                    scheduleArtworkLongPress(target);
                    target.animate().cancel();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = event.getRawX() - artworkSwipeStartX;
                    float dy = event.getRawY() - artworkSwipeStartY;
                    if (Math.hypot(dx, dy) > dp(12)) {
                        cancelArtworkLongPress();
                    }
                    if (!artworkSwipeDragging && Math.abs(dx) > dp(16) && Math.abs(dx) > Math.abs(dy) * 1.15f) {
                        artworkSwipeDragging = true;
                        cancelArtworkLongPress();
                        if (target.getParent() != null) {
                            target.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                    }
                    if (artworkSwipeDragging) {
                        float maxOffset = Math.max(dp(26), target.getWidth() * 0.12f);
                        float offset = Math.max(-maxOffset, Math.min(maxOffset, dx * 0.16f));
                        target.setTranslationX(offset);
                        target.setRotation(offset / Math.max(1f, maxOffset) * 1.6f);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    cancelArtworkLongPress();
                    if (artworkLongPressTriggered) {
                        artworkLongPressTriggered = false;
                        settleArtworkSwipe(target);
                        recycleArtworkVelocityTracker();
                        return true;
                    }
                    float dx = event.getRawX() - artworkSwipeStartX;
                    float dy = event.getRawY() - artworkSwipeStartY;
                    float velocityX = artworkVelocityX();
                    boolean shouldSwitch = artworkSwipeDragging
                            && (Math.abs(dx) > target.getWidth() * 0.18f || Math.abs(velocityX) > dp(900));
                    if (shouldSwitch) {
                        runTransportCommand(dx < 0f
                                ? () -> NowPlayingService.skipToNext()
                                : () -> NowPlayingService.skipToPrevious());
                    } else if (!artworkSwipeDragging && Math.hypot(dx, dy) <= dp(12)) {
                        target.performClick();
                    }
                    settleArtworkSwipe(target);
                    recycleArtworkVelocityTracker();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    cancelArtworkLongPress();
                    artworkLongPressTriggered = false;
                    settleArtworkSwipe(target);
                    recycleArtworkVelocityTracker();
                    return true;
                default:
                    return true;
            }
        });
    }

    private void scheduleArtworkLongPress(View target) {
        cancelArtworkLongPress();
        artworkLongPressTriggered = false;
        artworkLongPressRunnable = () -> {
            artworkLongPressRunnable = null;
            artworkLongPressTriggered = true;
            if (target != null) {
                target.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            }
            showTmiForCurrentTrack(false);
        };
        handler.postDelayed(artworkLongPressRunnable, ViewConfiguration.getLongPressTimeout());
    }

    private void cancelArtworkLongPress() {
        if (artworkLongPressRunnable != null) {
            handler.removeCallbacks(artworkLongPressRunnable);
            artworkLongPressRunnable = null;
        }
    }

    private void settleArtworkSwipe(View target) {
        artworkSwipeDragging = false;
        if (target.getParent() != null) {
            target.getParent().requestDisallowInterceptTouchEvent(false);
        }
        target.animate()
                .translationX(0f)
                .rotation(0f)
                .setDuration(150L)
                .start();
    }

    private float artworkVelocityX() {
        if (artworkVelocityTracker == null) {
            return 0f;
        }
        artworkVelocityTracker.computeCurrentVelocity(1000);
        return artworkVelocityTracker.getXVelocity();
    }

    private void recycleArtworkVelocityTracker() {
        if (artworkVelocityTracker != null) {
            artworkVelocityTracker.recycle();
            artworkVelocityTracker = null;
        }
    }

    private void applyLyricsDragTranslation(float translationY) {
        if (lyricsActivityHost != null) {
            // A closing sheet ignores drags, so the page's top padding must not follow them either.
            if (!pageDragging || lyricsActivityHost.isClosing()) return;
            if (!hostLyricsDragging) {
                float dragDistance = translationY - pageDragStartTranslationY;
                lyricsActivityHost.interruptDrag();
                pageDragStartTranslationY = rootView.getTranslationY();
                translationY = Math.max(0f, pageDragStartTranslationY + dragDistance);
                hostLyricsDragging = true;
            }
            lyricsActivityHost.dragTo(translationY);
            applyLyricsPageDragTopPadding(translationY);
            return;
        }
        if (lyricsPage == null || mainPage == null) {
            return;
        }
        int height = getResources().getDisplayMetrics().heightPixels;
        float boundedTranslation = Math.max(0f, Math.min(height, translationY));
        lyricsPage.setAlpha(1f);
        lyricsPage.setTranslationY(boundedTranslation);
        setLyricsPageCornerRadius(boundedTranslation > 1f ? 28 : 0);
        if (!pageSlideCarried) {
            // A page carried out of its slide keeps the top padding it slid with.
            applyLyricsPageDragTopPadding(boundedTranslation);
        }
        applyMainPageRevealClip(boundedTranslation);
    }

    private void applyLyricsPageDragTopPadding(float translationY) {
        if (lyricsPageContent == null) {
            return;
        }
        if (lyricsPageContentPaddingAnimator != null) {
            lyricsPageContentPaddingAnimator.cancel();
            lyricsPageContentPaddingAnimator = null;
        }
        float progress = Math.max(0f, Math.min(1f,
                translationY / Math.max(1f, dp(LYRICS_PAGE_TOP_PADDING_SHRINK_DISTANCE_DP))));
        int expanded = dp(LYRICS_PAGE_TOP_PADDING_EXPANDED_DP);
        int compact = dp(LYRICS_PAGE_TOP_PADDING_COMPACT_DP);
        int topPadding = Math.round(expanded + ((compact - expanded) * progress));
        setLyricsPageContentTopPadding(topPadding);
    }

    private void resetLyricsPageDragTopPadding(boolean animate) {
        int expanded = dp(LYRICS_PAGE_TOP_PADDING_EXPANDED_DP);
        if (!animate || lyricsPageContent == null) {
            if (lyricsPageContentPaddingAnimator != null) {
                lyricsPageContentPaddingAnimator.cancel();
                lyricsPageContentPaddingAnimator = null;
            }
            setLyricsPageContentTopPadding(expanded);
            return;
        }
        int start = lyricsPageContentTopPaddingPx >= 0
                ? lyricsPageContentTopPaddingPx
                : lyricsPageContent.getPaddingTop();
        if (start == expanded) {
            return;
        }
        if (lyricsPageContentPaddingAnimator != null) {
            lyricsPageContentPaddingAnimator.cancel();
        }
        lyricsPageContentPaddingAnimator = ValueAnimator.ofInt(start, expanded);
        lyricsPageContentPaddingAnimator.setDuration(210L);
        lyricsPageContentPaddingAnimator.addUpdateListener(animator ->
                setLyricsPageContentTopPadding((Integer) animator.getAnimatedValue()));
        lyricsPageContentPaddingAnimator.start();
    }

    private void setLyricsPageContentTopPadding(int topPadding) {
        if (lyricsPageContent == null || lyricsPageContentTopPaddingPx == topPadding) {
            return;
        }
        lyricsPageContentTopPaddingPx = topPadding;
        lyricsPageContent.setPadding(
                lyricsPageContent.getPaddingLeft(),
                topPadding,
                lyricsPageContent.getPaddingRight(),
                lyricsPageContent.getPaddingBottom()
        );
    }

    private void settleLyricsDrag(float velocityY) {
        if (lyricsActivityHost != null) {
            if (!hostLyricsDragging) return;
            hostLyricsDragging = false;
            lyricsActivityHost.settle(velocityY, this::finishHostedLyricsImmediately);
            resetLyricsPageDragTopPadding(true);
            return;
        }
        if (lyricsPage == null || mainPage == null) {
            return;
        }
        int height = getResources().getDisplayMetrics().heightPixels;
        float translationY = Math.max(0f, lyricsPage.getTranslationY());
        boolean shouldClose = translationY > height * 0.30f || (velocityY > dp(1200) && translationY > dp(42));
        if (shouldClose) {
            showLyricsPage(false);
            return;
        }
        // Only a settle that moves the page is a slide; from rest nothing moves.
        int slide = translationY > 0.5f ? beginLyricsPageSlide() : -1;
        if (slide < 0) {
            stopLyricsPageSlide();
        }
        lyricsPage.animate()
                .translationY(0f)
                .setInterpolator(SettingsMotion.EMPHASIZED)
                .setUpdateListener(animation -> applyMainPageRevealClip(lyricsPage.getTranslationY()))
                .setDuration(210L)
                .withEndAction(() -> {
                    endLyricsPageSlide(slide);
                    applyMainPageRevealClip(0f);
                    setLyricsPageCornerRadius(0);
                    coverMainPage();
                })
                .start();
        resetLyricsPageDragTopPadding(true);
    }

    private void applyMainPageRevealClip(float translationY) {
        if (mainPage == null) {
            return;
        }
        int width = mainPage.getWidth() > 0
                ? mainPage.getWidth()
                : getResources().getDisplayMetrics().widthPixels;
        int height = getResources().getDisplayMetrics().heightPixels;
        int revealHeight = Math.max(0, Math.min(height, Math.round(translationY)));
        if (revealHeight > 0) {
            uncoverMainPage();
        }
        mainPage.setAlpha(1f);
        if (revealHeight >= height - 1) {
            mainPage.setClipBounds(null);
            return;
        }
        mainPageRevealClip.set(0, 0, width, revealHeight);
        mainPage.setClipBounds(mainPageRevealClip);
    }

    private void clearMainPageRevealClip() {
        if (mainPage == null) {
            return;
        }
        uncoverMainPage();
        mainPage.setAlpha(1f);
        mainPage.setClipBounds(null);
    }

    /**
     * The lyrics page came to rest fully open, and the player page's reveal clip is empty, so
     * none of it can show. It stops drawing (embedded mode hides it the same way), and its
     * progress bar and lyric preview skip their per-frame updates while hidden.
     */
    private void coverMainPage() {
        if (mainPage == null || coveredMainPage == mainPage || IvLyricsBridge.isEmbedded(this)
                || !lyricsPageVisible || lyricsPage == null || lyricsPage.getVisibility() != View.VISIBLE
                || Math.abs(lyricsPage.getTranslationY()) > 0.5f || mainPage.getVisibility() != View.VISIBLE) {
            return;
        }
        Rect clip = mainPage.getClipBounds();
        if (clip == null || !clip.isEmpty()) {
            return;
        }
        coveredMainPage = mainPage;
        mainPage.setVisibility(View.INVISIBLE);
        logMainPageCover(true);
    }

    /** Before any frame that reveals part of the player page: it repaints the current state. */
    private void uncoverMainPage() {
        View covered = coveredMainPage;
        if (covered == null) {
            return;
        }
        coveredMainPage = null;
        if (covered != mainPage) {
            return;
        }
        if (mainPage.getVisibility() == View.INVISIBLE && !vinylModeVisible && !motionModeVisible) {
            mainPage.setVisibility(View.VISIBLE);
        }
        refreshMainPagePlayback();
        logMainPageCover(false);
    }

    /** The per-frame part of updatePlaybackUi for the player page, at the latest frame clock. */
    private void refreshMainPagePlayback() {
        requestPlaybackFrame();
        TrackSnapshot snapshot = currentTrack != null ? currentTrack : NowPlayingService.getLatestSnapshot();
        if (snapshot == null || !snapshot.hasUsableMetadata()) {
            return;
        }
        if (playerProgressView != null && playerProgressView.isShown()) {
            playerProgressView.setProgress(currentPlaybackPosition(snapshot), snapshot.durationMs);
        }
        long frameTimeNanos = System.nanoTime();
        if (frameTimeNanos > 0L) {
            setLyricPreviewFramePosition(lyricsPlaybackFramePosition(
                    currentPlaybackFramePosition(snapshot, frameTimeNanos), snapshot.durationMs), frameTimeNanos);
        }
    }

    private void logMainPageCover(boolean covered) {
        if (!LyricsFrameProbe.enabled(this)) {
            return;
        }
        StringBuilder line = new StringBuilder(40).append(covered ? "MAINCOVER" : "MAINUNCOVER").append(" draw=");
        LyricsFrameProbe.appendFixed(line, System.nanoTime() / 1_000_000d, 3);
        LyricsFrameProbe.log(line);
    }

    private float pageVelocityY() {
        if (pageVelocityTracker == null) {
            return 0f;
        }
        pageVelocityTracker.computeCurrentVelocity(1000);
        return pageVelocityTracker.getYVelocity();
    }

    private void recyclePageVelocityTracker() {
        if (pageVelocityTracker != null) {
            pageVelocityTracker.recycle();
            pageVelocityTracker = null;
        }
    }

    private void seekToPosition(long positionMs) {
        TrackSnapshot snapshot = currentTrack != null ? currentTrack : NowPlayingService.getLatestSnapshot();
        long duration = snapshot == null ? 0L : snapshot.durationMs;
        long target = playerPositionForLyricsTime(positionMs, duration);
        seekPlayerToPositionInternal(target, duration);
    }

    private void seekPlayerToPosition(long positionMs) {
        TrackSnapshot snapshot = currentTrack != null ? currentTrack : NowPlayingService.getLatestSnapshot();
        long duration = snapshot == null ? 0L : snapshot.durationMs;
        long target = duration > 0L
                ? Math.max(0L, Math.min(duration, positionMs))
                : Math.max(0L, positionMs);
        seekPlayerToPositionInternal(target, duration);
    }

    private void seekPlayerToPositionInternal(long target, long duration) {
        TrackSnapshot snapshot = currentTrack != null ? currentTrack : NowPlayingService.getLatestSnapshot();
        NowPlayingService.registerExplicitSeek(snapshot, target);
        long now = SystemClock.uptimeMillis();
        pendingSeekPositionMs = target;
        pendingSeekUptimeMs = now;
        requestPlaybackFrame();
        long lyricsPosition = lyricsPlaybackPosition(target, duration);
        setLyricsPlaybackPositionOnViews(lyricsPosition);
        updateLyricPreview(lyricsPosition);
        updateProgressViews(target, duration);
        updateYouTubeBackgroundPlaybackState();
        if (now - lastSeekCommandUptimeMs < 220L && Math.abs(target - lastSeekCommandPositionMs) < 700L) {
            return;
        }
        lastSeekCommandUptimeMs = now;
        lastSeekCommandPositionMs = target;
        String trackKey = snapshot == null ? "" : snapshot.stableKey();
        runTransportCommand(() -> NowPlayingService.seekTo(trackKey, target));
    }

    @Override
    public void onExplicitSeek(String trackKey, long positionMs, long elapsedRealtimeMs) {
        spotifyDjLyricsTimeline.registerExplicitSeek(trackKey, positionMs, elapsedRealtimeMs);
    }

    private void runTransportCommand(Runnable command) {
        if (command == null || seekExecutor.isShutdown()) {
            return;
        }
        seekExecutor.execute(() -> {
            try {
                command.run();
                handler.post(this::requestNowPlayingRefreshBurst);
            } catch (RuntimeException ignored) {
                // Media session commands can fail if the player disappears during the request.
            }
        });
    }

    private void requestNowPlayingRefreshBurst() {
        NowPlayingService.requestRefresh(this);
        handler.postDelayed(() -> NowPlayingService.requestRefresh(this), 90L);
        handler.postDelayed(() -> NowPlayingService.requestRefresh(this), 260L);
        handler.postDelayed(() -> NowPlayingService.requestRefresh(this), 620L);
    }

    private long currentPlaybackPosition(TrackSnapshot snapshot) {
        long position = snapshot.positionNow();
        if (pendingSeekPositionMs >= 0L) {
            long now = SystemClock.uptimeMillis();
            long elapsed = Math.max(0L, now - pendingSeekUptimeMs);
            long optimisticPosition = pendingSeekPositionMs + (snapshot.playing ? elapsed : 0L);
            if (snapshot.durationMs > 0L) {
                optimisticPosition = Math.min(snapshot.durationMs, optimisticPosition);
            }
            boolean acknowledged = Math.abs(position - pendingSeekPositionMs) <= PENDING_SEEK_ACK_TOLERANCE_MS
                    || Math.abs(position - optimisticPosition) <= PENDING_SEEK_ACK_TOLERANCE_MS;
            if (acknowledged) {
                pendingSeekPositionMs = -1L;
            } else if (elapsed <= PENDING_SEEK_HOLD_MS) {
                position = optimisticPosition;
            } else {
                pendingSeekPositionMs = -1L;
            }
        }
        return snapshot.durationMs > 0L
                ? Math.max(0L, Math.min(snapshot.durationMs, position))
                : Math.max(0L, position);
    }

    private long currentLyricsPlaybackPosition(TrackSnapshot snapshot) {
        if (snapshot == null) {
            return 0L;
        }
        return lyricsPlaybackPosition(currentPlaybackPosition(snapshot), snapshot.durationMs);
    }

    /**
     * {@link #currentPlaybackPosition} at a frame's vsync time, without rounding. Call it
     * after currentPlaybackPosition(), which resolves a pending seek for this frame.
     */
    private double currentPlaybackFramePosition(TrackSnapshot snapshot, long frameTimeNanos) {
        double position;
        if (pendingSeekPositionMs >= 0L) {
            double elapsed = Math.max(0d, frameTimeNanos / 1_000_000d - pendingSeekUptimeMs);
            position = pendingSeekPositionMs + (snapshot.playing ? elapsed : 0d);
        } else {
            position = snapshot.positionAtFrame(frameTimeNanos);
        }
        return snapshot.durationMs > 0L
                ? Math.max(0d, Math.min(snapshot.durationMs, position))
                : Math.max(0d, position);
    }

    private void updateArtwork(Bitmap artwork, String artworkKey) {
        currentArtworkBitmap = artwork;
        if (vinylPlayerModeView != null && currentTrack != null) {
            vinylPlayerModeView.setArtwork(currentTrack.stableKey(), artwork);
        }
        if (backgroundView != null) {
            backgroundView.setArtwork(artwork, artworkKey);
        }
        if (pictureInPictureBackgroundView != null) {
            pictureInPictureBackgroundView.setArtwork(artwork, artworkKey);
        }
        for (ImageView cover : new ImageView[]{artworkView, lyricsArtworkView, pictureInPictureArtworkView}) {
            // Without a key there is no song, and no cover will come.
            if (cover != null) CoverDrawable.show(cover, artwork, !artworkKey.isEmpty());
        }
        updateSettingsHomeArtwork();
    }

    private void toggleDebugPanel() {
        if (debugPanel == null) {
            return;
        }
        boolean show = debugPanel.getVisibility() != View.VISIBLE;
        debugPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            debugPanel.bringToFront();
        }
        requestDefaultRemoteFocus(true);
    }

    private boolean isDebugPanelVisible() {
        return debugPanel != null && debugPanel.getVisibility() == View.VISIBLE;
    }

    private void resetLogs(String firstLine) {
        logLines.clear();
        appendLog(firstLine);
    }

    private void appendLog(String message) {
        if (logView == null) {
            return;
        }
        String safeMessage = message == null ? "" : message.trim();
        if (safeMessage.isEmpty()) {
            return;
        }
        logLines.add(formatLogLine(safeMessage));
        while (logLines.size() > MAX_LOG_LINES) {
            logLines.remove(0);
        }

        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < logLines.size(); index++) {
            if (index > 0) {
                builder.append('\n');
            }
            builder.append(logLines.get(index));
        }
        logView.setText(builder.toString());
        if (logScrollView != null) {
            logScrollView.post(() -> logScrollView.fullScroll(View.FOCUS_DOWN));
        }
    }

    private String formatLogLine(String message) {
        return formatTime(System.currentTimeMillis() % 3_600_000L) + "  " + message;
    }

    private String ui(String key) {
        return AppI18n.t(aiLyricsSettings == null ? "ko" : aiLyricsSettings.snapshot().uiLang, key);
    }

    private String uiFormat(String key, Object... args) {
        return String.format(Locale.ROOT, ui(key), args);
    }

    /** Text in the app's UI language for controls a host module adds, such as Spotify's sing-along button. */
    protected final String localizedText(String key) {
        return ui(key);
    }

    private TextView label(String value, float sizeSp, int color, Typeface typeface) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(sizeSp);
        view.setTypeface(typeface);
        view.setIncludeFontPadding(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Korean and Japanese lines break between phrases instead of inside a word.
            view.setLineBreakWordStyle(android.graphics.text.LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE);
        }
        return view;
    }

    private TextView slidingLabel(String value, float sizeSp, int color, Typeface typeface) {
        SlidingTextView view = new SlidingTextView(this);
        view.setEdgeFadeEnabled(false);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(sizeSp);
        view.setTypeface(typeface);
        view.setIncludeFontPadding(false);
        return view;
    }

    private <T extends View> T makeRemoteFocusable(T view) {
        if (view == null) {
            return null;
        }
        view.setFocusable(true);
        view.setFocusableInTouchMode(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            view.setDefaultFocusHighlightEnabled(true);
        }
        return view;
    }

    private LinearLayout createLyricsSupplementLoadingIndicator() {
        LinearLayout indicator = new LinearLayout(this);
        indicator.setOrientation(LinearLayout.HORIZONTAL);
        indicator.setGravity(Gravity.CENTER);
        indicator.setPadding(dp(8), 0, dp(9), 0);
        indicator.setBackground(roundDrawable(LOADING_PILL_COLOR, dp(14)));
        indicator.setVisibility(View.GONE);

        ProgressBar loadingSpinner = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        loadingSpinner.setIndeterminate(true);
        if (loadingSpinner.getIndeterminateDrawable() != null) {
            loadingSpinner.getIndeterminateDrawable().setTint(Color.argb(210, 255, 255, 255));
        }
        indicator.addView(loadingSpinner, new LinearLayout.LayoutParams(dp(14), dp(14)));

        TextView loadingText = label(supplementLoadingText(), 11.5f, Color.argb(205, 255, 255, 255), AppFonts.semiBold(this));
        loadingText.setSingleLine(true);
        loadingText.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams loadingTextParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        loadingTextParams.leftMargin = dp(5);
        indicator.addView(loadingText, loadingTextParams);
        return indicator;
    }

    private ImageButton iconButton(int drawableRes, int sizeDp, int iconSizeDp, int iconColor, int backgroundColor, String description) {
        ImageButton view = new ImageButton(this);
        makeRemoteFocusable(view);
        view.setImageResource(drawableRes);
        view.setColorFilter(iconColor);
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setContentDescription(description);
        view.setBackground(backgroundColor == Color.TRANSPARENT
                ? roundDrawable(Color.argb(1, 255, 255, 255), dp(sizeDp / 2f))
                : roundDrawable(backgroundColor, dp(sizeDp / 2f)));
        int padding = Math.max(0, Math.round((dp(sizeDp) - dp(iconSizeDp)) * 0.5f));
        view.setPadding(padding, padding, padding, padding);
        view.setMinimumWidth(dp(sizeDp));
        view.setMinimumHeight(dp(sizeDp));
        return view;
    }

    private void clipRound(ImageView view, int radiusDp) {
        clipRoundView(view, radiusDp);
    }

    private void clipRoundView(View target, int radiusDp) {
        target.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(radiusDp));
            }
        });
        target.setClipToOutline(true);
    }

    private void clipTopRoundView(View target, int radiusDp) {
        target.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int radius = dp(radiusDp);
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + radius, radius);
            }
        });
        target.setClipToOutline(true);
    }

    private void setLyricsPageCornerRadius(int radiusDp) {
        if (lyricsPage == null || lyricsPageCornerRadiusDp == radiusDp) {
            return;
        }
        lyricsPageCornerRadiusDp = radiusDp;
        if (radiusDp <= 0) {
            lyricsPage.setClipToOutline(false);
            lyricsPage.setOutlineProvider(null);
            return;
        }
        clipRoundView(lyricsPage, radiusDp);
    }

    private Drawable albumFallbackDrawable() {
        return CoverDrawable.placeholder(this, Color.rgb(34, 35, 40), dp(14));
    }

    private GradientDrawable roundDrawable(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private GradientDrawable topRoundDrawable(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadii(new float[]{
                radius, radius,
                radius, radius,
                0f, 0f,
                0f, 0f
        });
        return drawable;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams topMargin(LinearLayout.LayoutParams params, int topMargin) {
        params.topMargin = topMargin;
        return params;
    }

    private LinearLayout.LayoutParams leftMargin(LinearLayout.LayoutParams params, int leftMargin) {
        params.leftMargin = leftMargin;
        return params;
    }

    private LinearLayout.LayoutParams fixedControlParams(int sizeDp, int sideMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp));
        params.leftMargin = dp(sideMarginDp);
        params.rightMargin = dp(sideMarginDp);
        params.gravity = Gravity.CENTER_VERTICAL;
        return params;
    }

    private View flexSpacer(float weight) {
        View view = new View(this);
        view.setMinimumHeight(0);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private String packageSuffix(String packageName) {
        return packageName == null || packageName.isEmpty() ? "" : " / package=" + packageName;
    }

    private String artworkDebug(TrackSnapshot snapshot) {
        if (snapshot == null) {
            return "none";
        }
        if (snapshot.artwork != null) {
            return "bitmap "
                    + snapshot.artwork.getWidth()
                    + "x"
                    + snapshot.artwork.getHeight()
                    + (snapshot.artworkUri.isEmpty() ? "" : " / uri=" + snapshot.artworkUri);
        }
        return snapshot.artworkUri.isEmpty() ? "none" : "uri pending " + snapshot.artworkUri;
    }

    private String formatTime(long ms) {
        long totalSeconds = Math.max(0L, ms / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return minutes + ":" + (seconds < 10L ? "0" : "") + seconds;
    }

    private String formatRemaining(long position, long duration) {
        if (duration <= 0L) {
            return "-0:00";
        }
        return "-" + formatTime(Math.max(0L, duration - position));
    }

    private interface OffsetAdjuster {
        void adjust(int deltaMs);
    }

    private static final class SupporterNameSpan extends ReplacementSpan {
        private final CreatorSupportRepository.Presentation presentation;

        SupporterNameSpan(CreatorSupportRepository.Presentation presentation) {
            this.presentation = presentation;
        }

        @Override
        public int getSize(
                Paint paint,
                CharSequence text,
                int start,
                int end,
                Paint.FontMetricsInt fontMetrics
        ) {
            if (fontMetrics != null) {
                paint.getFontMetricsInt(fontMetrics);
            }
            return Math.round(paint.measureText(text, start, end));
        }

        @Override
        public void draw(
                Canvas canvas,
                CharSequence text,
                int start,
                int end,
                float x,
                int top,
                int y,
                int bottom,
                Paint paint
        ) {
            Paint styledPaint = new Paint(paint);
            float width = Math.max(1f, styledPaint.measureText(text, start, end));
            if (presentation.usesGradient()) {
                double radians = Math.toRadians(presentation.gradientAngle);
                float directionX = (float) Math.sin(radians);
                float directionY = (float) -Math.cos(radians);
                float centerX = x + width / 2f;
                float centerY = (top + bottom) / 2f;
                float projection = Math.abs(directionX) * width / 2f
                        + Math.abs(directionY) * Math.max(1f, bottom - top) / 2f;
                styledPaint.setShader(new LinearGradient(
                        centerX - directionX * projection,
                        centerY - directionY * projection,
                        centerX + directionX * projection,
                        centerY + directionY * projection,
                        Color.parseColor(presentation.gradientStartColor),
                        Color.parseColor(presentation.gradientEndColor),
                        Shader.TileMode.CLAMP
                ));
            } else {
                styledPaint.setShader(null);
                styledPaint.setColor(Color.parseColor(presentation.solidColor));
            }
            canvas.drawText(text, start, end, x, y, styledPaint);
        }
    }

    private static final class ProviderAttributionView {
        final LinearLayout container;
        final TextView label;
        final TextView value;
        final TextView separator;
        final TextView contributor;

        ProviderAttributionView(
                LinearLayout container,
                TextView label,
                TextView value,
                TextView separator,
                TextView contributor
        ) {
            this.container = container;
            this.label = label;
            this.value = value;
            this.separator = separator;
            this.contributor = contributor;
        }
    }

    private static final class LanguageChoice {
        final String code;
        final String label;
        final String keywords;

        LanguageChoice(String code, String label) {
            this(code, label, "");
        }

        LanguageChoice(String code, String label, String keywords) {
            this.code = code;
            this.label = label;
            this.keywords = keywords;
        }
    }

    private static final class PreviewChoice {
        final String label;
        final int item;

        PreviewChoice(String label, int item) {
            this.label = label;
            this.item = item;
        }
    }

    private static final class PreviewText {
        final String text;
        final String rubyText;
        final List<LyricsLine.Syllable> syllables;
        final String kind;

        PreviewText(String text, String rubyText, List<LyricsLine.Syllable> syllables, String kind) {
            this.text = text == null ? "" : text;
            this.rubyText = rubyText == null ? "" : rubyText;
            this.syllables = syllables == null ? Collections.emptyList() : new ArrayList<>(syllables);
            this.kind = kind == null || kind.trim().isEmpty() ? "vocal" : kind.trim();
        }
    }

    private static final class PreviewEntry {
        final LyricsLine line;
        final List<LyricsLine> lines;
        final long startTimeMs;
        final long endTimeMs;
        final String interludeKind;

        private PreviewEntry(List<LyricsLine> lines, long startTimeMs, long endTimeMs, String interludeKind) {
            this.lines = Collections.unmodifiableList(new ArrayList<>(lines));
            this.line = lines.isEmpty() ? null : lines.get(0);
            this.startTimeMs = Math.max(0L, startTimeMs);
            this.endTimeMs = Math.max(this.startTimeMs, endTimeMs);
            this.interludeKind = interludeKind == null ? "" : interludeKind;
        }

        static PreviewEntry line(LyricsLine line) {
            return lines(line == null ? Collections.emptyList() : Collections.singletonList(line));
        }

        static PreviewEntry lines(List<LyricsLine> lines) {
            long start = Long.MAX_VALUE;
            long end = 0L;
            for (LyricsLine line : lines) {
                start = Math.min(start, line.startTimeMs);
                end = Math.max(end, line.endTimeMs);
            }
            return new PreviewEntry(lines, start == Long.MAX_VALUE ? 0L : start, end, "");
        }

        static PreviewEntry interlude(long startTimeMs, long endTimeMs, String kind) {
            return new PreviewEntry(Collections.emptyList(), startTimeMs, endTimeMs, kind);
        }

        boolean isInterlude() {
            return line == null && !interludeKind.isEmpty();
        }

        boolean contains(long positionMs) {
            return positionMs >= startTimeMs && positionMs < endTimeMs;
        }
    }
}
