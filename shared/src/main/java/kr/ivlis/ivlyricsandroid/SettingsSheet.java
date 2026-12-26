package kr.ivlis.ivlyricsandroid;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * A sheet that rises from the bottom of the window: a list of choices, a confirmation, a form or a page to read.
 * It is dismissed by dragging it down, touching outside it or going back.
 */
class SettingsSheet extends Dialog {
    interface ChoiceListener {
        void onChoice(String value);
    }

    /** Lists longer than this can be searched. */
    private static final int SEARCHABLE = 12;
    /** Sheets on screen, the newest last. */
    private static final List<SettingsSheet> OPEN = new ArrayList<>();

    private final SettingsKit kit;
    private final String title;
    private final Frame frame;
    private final LinearLayout panel;
    private final LinearLayout header;
    private final LinearLayout titleRow;
    private final TextView detail;
    /** Where the description stands in a window that is too short to keep it above the content. */
    private final LinearLayout scrolledDetail;
    private final LinearLayout body;
    private final LinearLayout footer;
    /** The part that scrolls: the editor's form, or the list of choices. */
    private View content;
    /** The list row to start at, until the list knows its height. */
    private int startAt = -1;
    private String current;
    private EditText firstInput;
    private boolean outsideCancels;
    private boolean fullHeight;
    private boolean closing;
    private long settledAt;

    SettingsSheet(Context context, SettingsKit kit, String title, String description) {
        super(context, android.R.style.Theme_Translucent_NoTitleBar);
        this.kit = kit;
        this.title = title;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        frame = new Frame(context);
        SettingsKit.noAutofill(frame);
        panel = kit.vertical();
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(kit.p.surface);
        float radius = kit.dp(26);
        surface.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
        panel.setBackground(surface);
        // Touches between the controls stay in the sheet. A clickable panel would be a control to screen readers.
        panel.setOnTouchListener((view, event) -> true);
        setPaneTitle(title);

        header = kit.vertical();
        View grip = new View(context);
        grip.setBackground(kit.rect(kit.p.surface4, 2f));
        LinearLayout.LayoutParams gripParams = new LinearLayout.LayoutParams(kit.dp(32), kit.dp(4));
        gripParams.gravity = Gravity.CENTER_HORIZONTAL;
        gripParams.topMargin = kit.dp(10);
        gripParams.bottomMargin = kit.dp(8);
        header.addView(grip, gripParams);
        titleRow = kit.horizontal();
        titleRow.setPaddingRelative(kit.dp(24), kit.dp(8), kit.dp(24), 0);
        header.addView(titleRow, SettingsKit.matchWrap());
        if (title != null && !title.isEmpty()) {
            TextView heading = kit.text(title, 19f, kit.p.text, kit.bold);
            heading.setLineSpacing(kit.dp(2), 1f);
            SettingsKit.heading(heading);
            titleRow.addView(heading, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        detail = description == null || description.trim().isEmpty() ? null : kit.rowDescription(description);
        if (detail != null) {
            detail.setTextSize(14f);
            detail.setPaddingRelative(kit.dp(24), kit.dp(8), kit.dp(24), 0);
            header.addView(detail, SettingsKit.matchWrap());
        }
        header.addView(new View(context), new LinearLayout.LayoutParams(1, kit.dp(12)));
        panel.addView(header, SettingsKit.matchWrap());

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, 0, 0, kit.dp(12));
        scrolledDetail = kit.vertical();
        body = kit.vertical();
        LinearLayout column = kit.vertical();
        column.addView(scrolledDetail, SettingsKit.matchWrap());
        column.addView(body, SettingsKit.matchWrap());
        scroll.addView(column, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content = scroll;
        panel.addView(scroll, SettingsKit.matchWrap());
        footer = kit.vertical();
        footer.setVisibility(View.GONE);
        footer.setPaddingRelative(kit.dp(20), kit.dp(4), kit.dp(20), kit.dp(16));
        panel.addView(footer, SettingsKit.matchWrap());
        frame.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        setContentView(frame, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setCanceledOnTouchOutside(true);
        frame.setOnClickListener(view -> {
            if (outsideCancels) cancel();
        });
        // Only a finger reaches the area outside; keys and screen readers go back instead.
        frame.setFocusable(false);
        frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override public void setCanceledOnTouchOutside(boolean cancel) {
        super.setCanceledOnTouchOutside(cancel);
        outsideCancels = cancel;
    }

    /** Where a caller puts the controls of an editor. */
    LinearLayout body() {
        return body;
    }

    /** What a screen reader calls this sheet when it opens. */
    final void setPaneTitle(String title) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) panel.setAccessibilityPaneTitle(title);
    }

    /** Takes the whole height from the start, for content that arrives while the sheet is open. */
    final void fillHeight() {
        fullHeight = true;
    }

    /** Replaces everything under the content. */
    final void setFooter(View view) {
        footer.removeAllViews();
        footer.setVisibility(View.VISIBLE);
        footer.addView(view, SettingsKit.matchWrap());
    }

    /** Where a caller puts what stands beside the title, such as a picture. */
    LinearLayout titleRow() {
        return titleRow;
    }

    /** A button at the end of the title for a sheet that is not closed by touching outside it. */
    void addCloseButton(String label) {
        ImageButton close = kit.iconButton("close", label, 22f);
        close.setTag("sheet.close");
        close.setOnClickListener(view -> cancel());
        titleRow.setPaddingRelative(kit.dp(24), 0, kit.dp(12), 0);
        titleRow.addView(close, new LinearLayout.LayoutParams(kit.dp(48), kit.dp(48)));
    }

    /** Adds one full-width button under the content; several stand on top of each other. */
    Button addAction(String label, int kind, Runnable action) {
        footer.setVisibility(View.VISIBLE);
        Button button = kit.button(label, kind, null);
        button.setOnClickListener(view -> act(action));
        footer.addView(button, footer.getChildCount() == 0 ? SettingsKit.matchWrap()
                : SettingsKit.topMargin(SettingsKit.matchWrap(), kit.dp(6)));
        return button;
    }

    /** Opens the keyboard on this field together with the sheet. */
    void focusFirst(EditText input) {
        firstInput = input;
    }

    /** Two buttons side by side under the content; they stack when a label needs the whole width. */
    void setActions(String dismissLabel, String actionLabel, boolean danger, Runnable action) {
        footer.removeAllViews();
        footer.setVisibility(View.VISIBLE);
        SettingsKit.ButtonRow row = kit.buttonRow();
        Button dismiss = kit.button(dismissLabel, SettingsKit.BUTTON_NORMAL, null);
        dismiss.setOnClickListener(view -> cancel());
        row.addView(dismiss);
        Button confirm = kit.button(actionLabel, danger ? SettingsKit.BUTTON_DANGER : SettingsKit.BUTTON_PRIMARY, null);
        confirm.setTag("sheet.confirm");
        confirm.setOnClickListener(view -> act(action));
        row.addView(confirm);
        footer.addView(row, SettingsKit.matchWrap());
    }

    /** In a busy moment a second tap is already waiting when the first one takes the sheet away. */
    private void act(Runnable action) {
        if (!closing) action.run();
    }

    /** Fills the sheet with single-choice rows, starting at the current one. A long list can be searched. */
    void setChoices(List<SettingsKit.Option> options, String selected, ChoiceListener listener) {
        ListView list = new ListView(getContext());
        list.setDivider(null);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setVerticalScrollBarEnabled(false);
        list.setClipToPadding(false);
        list.setItemsCanFocus(true);
        list.setPadding(0, 0, 0, kit.dp(12));
        Choices choices = new Choices(options, selected, listener);
        ((ViewGroup) scrolledDetail.getParent()).removeView(scrolledDetail);
        scrolledDetail.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        list.addHeaderView(scrolledDetail, null, false);
        list.setHeaderDividersEnabled(false);
        list.setAdapter(choices);
        if (options.size() > SEARCHABLE) header.addView(searchField(choices), SettingsKit.matchWrap());
        panel.removeView(content);
        content = list;
        panel.addView(list, panel.indexOfChild(footer), SettingsKit.matchWrap());
        current = selected;
        int place = choices.place(selected);
        if (place > 0) startAt = place + list.getHeaderViewsCount();
    }

    private View searchField(Choices choices) {
        LinearLayout box = kit.horizontal();
        box.setBackground(kit.rect(kit.p.surface2, 14f));
        box.setPaddingRelative(kit.dp(14), 0, kit.dp(8), 0);
        ImageView mark = new ImageView(getContext());
        mark.setImageDrawable(kit.icon("search", kit.p.text3, 20f));
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(mark, new LinearLayout.LayoutParams(kit.dp(20), kit.dp(20)));
        EditText input = kit.field(kit.string("button.search"), false, false);
        input.setBackground(null);
        input.setTag("sheet.search");
        input.setContentDescription(kit.string("button.search"));
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable value) { choices.filter(value.toString()); }
        });
        box.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout row = kit.vertical();
        row.setPaddingRelative(kit.dp(20), 0, kit.dp(20), kit.dp(10));
        row.addView(box, SettingsKit.matchWrap());
        return row;
    }

    private final class Choices extends BaseAdapter {
        private final List<SettingsKit.Option> all;
        private final List<SettingsKit.Option> shown;
        private final String selected;
        private final ChoiceListener listener;

        Choices(List<SettingsKit.Option> options, String selected, ChoiceListener listener) {
            this.all = options;
            this.shown = new ArrayList<>(options);
            this.selected = selected;
            this.listener = listener;
        }

        int place(String value) {
            for (int index = 0; index < shown.size(); index++) if (is(shown.get(index), value)) return index;
            return -1;
        }

        void filter(String text) {
            String query = SettingsKit.searchable(text.trim());
            shown.clear();
            for (SettingsKit.Option option : all) {
                String name = option.label + " " + (option.description == null ? "" : option.description) + " " + option.keywords;
                if (SettingsKit.searchable(name).contains(query)) shown.add(option);
            }
            // The field under the finger stays where it is, however few rows are left.
            fullHeight = true;
            notifyDataSetChanged();
        }

        private boolean is(SettingsKit.Option option, String value) {
            return option.value != null && option.value.equalsIgnoreCase(value);
        }

        /** One row says so when a search finds nothing. */
        @Override public int getCount() { return Math.max(1, shown.size()); }
        @Override public SettingsKit.Option getItem(int position) { return shown.isEmpty() ? null : shown.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int position) { return shown.isEmpty() ? 1 : 0; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int position) { return !shown.isEmpty(); }

        @Override public View getView(int position, View reused, ViewGroup parent) {
            if (shown.isEmpty()) {
                TextView nothing = kit.rowDescription(kit.string("settings.no_results"));
                nothing.setPaddingRelative(kit.dp(24), kit.dp(18), kit.dp(24), kit.dp(18));
                nothing.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                return nothing;
            }
            LinearLayout row = reused instanceof LinearLayout ? (LinearLayout) reused : newRow();
            SettingsKit.Option option = shown.get(position);
            boolean on = is(option, selected);
            ViewGroup texts = (ViewGroup) row.getChildAt(0);
            TextView label = (TextView) texts.getChildAt(0);
            label.setText(option.label);
            label.setTextColor(on ? kit.p.accentText : kit.p.text);
            label.setTypeface(on ? kit.semi : kit.regular);
            TextView detail = (TextView) texts.getChildAt(1);
            boolean detailed = option.description != null && !option.description.isEmpty();
            detail.setText(detailed ? option.description : "");
            detail.setVisibility(detailed ? View.VISIBLE : View.GONE);
            row.getChildAt(1).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
            // ListView takes the role from a row it uses again and manages the selection of its rows itself.
            SettingsKit.radioRole(row, () -> on);
            row.setTag(option.value);
            row.setContentDescription(detailed ? option.label + ", " + option.description : option.label);
            row.setOnClickListener(view -> {
                if (closing) return;
                dismiss();
                if (!is(option, selected)) listener.onChoice(option.value);
            });
            return row;
        }

        private LinearLayout newRow() {
            LinearLayout row = kit.horizontal();
            row.setMinimumHeight(kit.dp(56));
            row.setPaddingRelative(kit.dp(24), kit.dp(10), kit.dp(20), kit.dp(10));
            row.setBackground(kit.pressable(kit.rect(0x00000000, 0f), 0f));
            row.setFocusable(true);
            LinearLayout texts = kit.vertical();
            TextView label = kit.text("", 16.5f, kit.p.text, kit.regular);
            label.setLineSpacing(kit.dp(2), 1f);
            texts.addView(label, SettingsKit.matchWrap());
            texts.addView(kit.rowDescription(""), SettingsKit.topMargin(SettingsKit.matchWrap(), kit.dp(4)));
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ImageView mark = new ImageView(getContext());
            mark.setImageDrawable(kit.icon("check", kit.p.accentText, 22f));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(kit.dp(22), kit.dp(22));
            params.setMarginStart(kit.dp(12));
            row.addView(mark, params);
            row.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return row;
        }
    }

    /** Asks before something that cannot be undone. */
    static void confirm(Context context, SettingsKit kit, String title, String message, String cancelLabel,
                        boolean danger, Runnable action) {
        SettingsSheet sheet = new SettingsSheet(context, kit, title, message);
        sheet.setActions(cancelLabel, title, danger, () -> {
            sheet.dismiss();
            action.run();
        });
        sheet.show();
    }

    @Override public void show() {
        for (SettingsSheet other : OPEN) {
            // The second half of a double tap on a row asks for the same sheet again, on a slow phone long after the first.
            if (!other.closing && other.activity() == activity() && TextUtils.equals(title, other.title)) return;
        }
        // A slow phone may take longer for the first frame than the whole way up. The time runs from that frame on.
        settledAt = Long.MAX_VALUE;
        Window window = getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | (firstInput == null ? WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                            : WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.setNavigationBarContrastEnforced(false);
            // Android 8.1 and later let the sheet reach the edges beside a camera cutout.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.getAttributes().layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) window.setDecorFitsSystemWindows(false);
            else frame.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        super.show();
        OPEN.add(this);
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            int mask = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (controller != null) controller.setSystemBarsAppearance(kit.p.dark ? 0 : mask, mask);
        }
        // Resolved for the finished sheet: the frame measures parts of the panel before the panel itself.
        panel.setLayoutDirection(TextUtils.getLayoutDirectionFromLocale(kit.locale));
        if (firstInput != null) firstInput.requestFocus();
        frame.enter();
    }

    /** Whether the sheet was still on its way at the time of a touch or a key, however late that is handled. */
    private boolean arriving(long time) {
        return !closing && time < settledAt;
    }

    /** Takes the sheets of an Activity that is going away with it; their windows would outlive it. */
    static void dismissAll(Activity activity) {
        for (SettingsSheet sheet : new ArrayList<>(OPEN)) if (sheet.activity() == activity) sheet.dismiss();
    }

    private Activity activity() {
        Context owner = getContext();
        while (owner instanceof android.content.ContextWrapper && !(owner instanceof Activity)) {
            owner = ((android.content.ContextWrapper) owner).getBaseContext();
        }
        return owner instanceof Activity ? (Activity) owner : null;
    }

    @Override public void dismiss() {
        Activity owner = activity();
        boolean leaving = owner != null && (owner.isFinishing() || owner.isDestroyed());
        if (closing && !leaving) return;
        closing = true;
        // Without a living Activity the window goes at once, or it would leak.
        if (!isShowing() || leaving || !SettingsMotion.enabled(panel)) removeWindow();
        else frame.leave(this::removeWindow);
    }

    private void removeWindow() {
        OPEN.remove(this);
        // An Activity that ended while the sheet was moving out has already taken the window away.
        if (frame.isAttachedToWindow() || !isShowing()) super.dismiss();
    }

    /** The dimmed area behind the sheet; it also turns a downward drag into a dismissal. */
    private final class Frame extends FrameLayout {
        private final ColorDrawable scrim = new ColorDrawable(Color.BLACK);
        private final int slop;
        private VelocityTracker velocity;
        private float downX;
        private float downY;
        private float dragStart;
        private boolean dragging;
        private boolean ignoring;
        private int topInset;

        Frame(Context context) {
            super(context);
            slop = ViewConfiguration.get(context).getScaledTouchSlop();
            scrim.setAlpha(0);
            setBackground(scrim);
            setOnApplyWindowInsetsListener((view, insets) -> {
                int left = insets.getSystemWindowInsetLeft();
                int right = insets.getSystemWindowInsetRight();
                int bottom = insets.getSystemWindowInsetBottom();
                topInset = insets.getSystemWindowInsetTop();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                    left = safe.left;
                    right = safe.right;
                    bottom = safe.bottom;
                    topInset = safe.top;
                }
                setPadding(left, 0, right, 0);
                panel.setPadding(0, 0, 0, bottom);
                return insets;
            });
        }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) panel.getLayoutParams();
            params.width = Math.min(width, kit.dp(560));
            int exact = MeasureSpec.makeMeasureSpec(params.width, MeasureSpec.EXACTLY);
            int free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            // A strip of the page always stays visible above the sheet; the content scrolls in what is left.
            int limit = MeasureSpec.getSize(heightSpec) - topInset - kit.dp(40) - panel.getPaddingBottom();
            if (footer.getVisibility() != GONE) {
                footer.measure(exact, free);
                limit -= footer.getMeasuredHeight();
            }
            if (detail != null) {
                detail.measure(exact, free);
                header.measure(exact, free);
                int pinned = header.getMeasuredHeight() + (detail.getParent() == header ? 0 : detail.getMeasuredHeight());
                placeDetail(limit - pinned < kit.dp(150));
            }
            header.measure(exact, free);
            limit -= header.getMeasuredHeight();
            // Where that is too little, the strip goes first and then the content: the actions stay whole.
            int least = Math.max(kit.dp(48), Math.min(kit.dp(96), limit + topInset + kit.dp(40)));
            content.measure(exact, MeasureSpec.makeMeasureSpec(Math.max(least, limit),
                    fullHeight ? MeasureSpec.EXACTLY : MeasureSpec.AT_MOST));
            content.getLayoutParams().height = content.getMeasuredHeight();
            if (startAt >= 0) ((ListView) content).setSelectionFromTop(startAt, Math.min(kit.dp(120), content.getMeasuredHeight() / 3));
            startAt = -1;
            super.onMeasure(widthSpec, heightSpec);
        }

        /** With the description pinned, a short window or large text would leave no room for the content. */
        private void placeDetail(boolean scrolls) {
            ViewGroup place = scrolls ? scrolledDetail : header;
            if (detail.getParent() == place) return;
            ((ViewGroup) detail.getParent()).removeView(detail);
            detail.setPaddingRelative(kit.dp(24), scrolls ? 0 : kit.dp(8), kit.dp(24), scrolls ? kit.dp(12) : 0);
            place.addView(detail, scrolls ? 0 : header.indexOfChild(titleRow) + 1, SettingsKit.matchWrap());
        }

        void enter() {
            post(() -> {
                settledAt = SystemClock.uptimeMillis() + SettingsMotion.SHEET_IN_MS;
                focusCurrentChoice();
            });
            if (!MotionPreferences.animationsEnabled(getContext())) {
                scrim.setAlpha(kit.p.dark ? 153 : 102);
                return;
            }
            // Below the window until its height is known. A hidden panel would lose the input focus.
            panel.setTranslationY(getResources().getDisplayMetrics().heightPixels * 2f);
            post(() -> {
                panel.setTranslationY(panel.getHeight());
                panel.animate().translationY(0f).setDuration(SettingsMotion.SHEET_IN_MS)
                        .setInterpolator(SettingsMotion.EMPHASIZED).setUpdateListener(animation -> dim()).start();
            });
        }

        /** Keys start at the current choice. In the search field above it their first press would open a keyboard. */
        private void focusCurrentChoice() {
            if (!(content instanceof ListView) || isInTouchMode()) return;
            View start = null;
            for (int index = 0; index < ((ListView) content).getChildCount(); index++) {
                View row = ((ListView) content).getChildAt(index);
                if (!row.isFocusable()) continue;
                boolean chosen = current != null && current.equalsIgnoreCase(String.valueOf(row.getTag()));
                if (start == null || chosen) start = row;
                if (chosen) break;
            }
            if (start != null) start.requestFocus();
        }

        void leave(Runnable end) {
            panel.animate().cancel();
            float left = 1f - Math.max(0f, Math.min(1f, panel.getTranslationY() / Math.max(1f, panel.getHeight())));
            panel.animate().translationY(panel.getHeight()).setDuration(Math.round(SettingsMotion.SHEET_OUT_MS * Math.max(0.4f, left)))
                    .setInterpolator(SettingsMotion.LEAVE).setUpdateListener(animation -> dim()).withEndAction(end).start();
        }

        private void dim() {
            float open = 1f - Math.max(0f, Math.min(1f, panel.getTranslationY() / Math.max(1f, panel.getHeight())));
            scrim.setAlpha(Math.round((kit.p.dark ? 153 : 102) * open));
        }

        private boolean inPanel(float x, float y) {
            return x >= panel.getLeft() && x < panel.getRight() && y >= panel.getTop();
        }

        /** Touches on a sheet that still arrives or already leaves belong to a double tap on what moved it. */
        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) ignoring = closing || arriving(event.getEventTime());
            return ignoring || super.dispatchTouchEvent(event);
        }

        /** The same goes for the second press of a key that presses. Letters already belong to the sheet. */
        @Override public boolean dispatchKeyEvent(KeyEvent event) {
            boolean press = event.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER || event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    || event.getKeyCode() == KeyEvent.KEYCODE_NUMPAD_ENTER || event.getKeyCode() == KeyEvent.KEYCODE_SPACE;
            return press && (closing || arriving(event.getEventTime())) || super.dispatchKeyEvent(event);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getX();
                    downY = event.getY();
                    dragging = false;
                    track(event, true);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    track(event, false);
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    boolean list = downY >= panel.getTop() + content.getTop() && content.canScrollVertically(-1);
                    if (dy > slop && dy > Math.abs(dx) && inPanel(downX, downY) && !list && !closing) {
                        startDrag(event);
                        return true;
                    }
                    return false;
                default:
                    return false;
            }
        }

        private void startDrag(MotionEvent event) {
            dragging = true;
            dragStart = event.getY() - panel.getTranslationY();
            panel.animate().cancel();
            getParent().requestDisallowInterceptTouchEvent(true);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (!dragging) {
                if (event.getActionMasked() == MotionEvent.ACTION_MOVE && inPanel(downX, downY)
                        && event.getY() - downY > slop && !closing) {
                    track(event, false);
                    startDrag(event);
                }
                return super.onTouchEvent(event);
            }
            track(event, false);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    panel.setTranslationY(Math.max(0f, event.getY() - dragStart));
                    dim();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    velocity.computeCurrentVelocity(1000);
                    boolean away = event.getActionMasked() == MotionEvent.ACTION_UP
                            && (velocity.getYVelocity() > kit.dp(900) || panel.getTranslationY() > panel.getHeight() * 0.35f);
                    if (away) cancel();
                    else panel.animate().translationY(0f).setDuration(SettingsMotion.EXPAND_MS)
                            .setInterpolator(SettingsMotion.EMPHASIZED).setUpdateListener(animation -> dim()).start();
                    return true;
                default:
                    return true;
            }
        }

        private void track(MotionEvent event, boolean restart) {
            if (velocity == null) velocity = VelocityTracker.obtain();
            else if (restart) velocity.clear();
            velocity.addMovement(event);
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (velocity != null) velocity.recycle();
            velocity = null;
        }
    }
}
