package kr.ivlis.ivlyricsandroid;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.MetricAffectingSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Views of the settings screen: groups of rows, value rows, segmented controls, picture tiles, chips,
 * sliders with a numeric field and list actions. Surfaces are told apart by lightness, never by
 * outlines. Every view keeps at least a 48dp touch target, grows with the system font instead of
 * clipping, and follows the layout direction. Colours come from one {@link SettingsPalette}.
 */
final class SettingsKit {
    static final String GROUP_TAG = "settings-kit-group";
    static final int TONE_INFO = 0;
    static final int TONE_WARN = 1;
    static final int TONE_DANGER = 2;
    static final int BUTTON_NORMAL = 0;
    static final int BUTTON_PRIMARY = 1;
    static final int BUTTON_DANGER = 2;
    /** No surface of its own, for a way out beside the main button. */
    static final int BUTTON_TEXT = 3;
    static final int ACTION_NORMAL = 0;
    static final int ACTION_DANGER = 1;
    static final int ACTION_LINK = 2;
    /** Start and end padding of a row, and where titles outside a group line up with its text. */
    static final float ROW_INSET = 20f;
    static final float GROUP_RADIUS = 22f;
    private static final float ROW_RADIUS = 5f;
    private static final float TILE_RADIUS = 11f;
    private static final float LABEL_SP = 16f;
    private static final float DETAIL_SP = 13.5f;

    final Context context;
    final SettingsPalette p;
    final Typeface regular;
    final Typeface semi;
    final Typeface bold;
    /** Called after any control built here changed a value, e.g. to redraw a live preview. */
    Runnable onChange;
    /** The app's own language, which may differ from the system's: it decides glyph shapes and line breaks. */
    final Locale locale;
    /** Whether a line holds so few words, for the window and the font size, that long ones need a hyphen. */
    private final boolean shortLines;

    SettingsKit(Context context, SettingsPalette palette, String language) {
        this.context = context;
        this.p = palette;
        this.regular = AppFonts.regular(context);
        this.semi = AppFonts.semiBold(context);
        this.bold = AppFonts.bold(context);
        this.locale = Locale.forLanguageTag(language);
        android.content.res.Configuration window = context.getResources().getConfiguration();
        this.shortLines = Math.min(window.screenWidthDp, window.screenHeightDp) < 340f * window.fontScale;
    }

    int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    float fontScale() {
        return context.getResources().getConfiguration().fontScale;
    }

    void changed() {
        if (onChange != null) onChange.run();
    }

    // ------------------------------------------------------------------ drawables

    GradientDrawable rect(int fill, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    GradientDrawable rect(int fill, float radiusDp, int stroke, float strokeDp) {
        GradientDrawable drawable = rect(fill, radiusDp);
        if (strokeDp > 0f) drawable.setStroke(Math.max(1, dp(strokeDp)), stroke);
        return drawable;
    }

    GradientDrawable oval(int fill, int sizePx) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(fill);
        drawable.setSize(sizePx, sizePx);
        return drawable;
    }

    /** Touch feedback over content, clipped to the same rounded rectangle. */
    Drawable pressable(Drawable content, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(p.ripple), content, rect(0xFFFFFFFF, radiusDp));
    }

    SvgIcon icon(String name, int color, float sizeDp) {
        SvgIcon icon = new SvgIcon(iconPath(name), color, dp(sizeDp), 1.7f);
        icon.setAutoMirrored(MIRRORED.containsKey(name));
        return icon;
    }

    static ColorStateList states(int disabled, int checked, int normal) {
        return new ColorStateList(new int[][]{
                {-android.R.attr.state_enabled}, {android.R.attr.state_checked}, {}},
                new int[]{disabled, checked, normal});
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    // ------------------------------------------------------------------ text

    TextView text(CharSequence value, float sizeSp, int color, Typeface typeface) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(sizeSp);
        view.setTypeface(typeface);
        view.setIncludeFontPadding(false);
        view.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        keepPhrases(view);
        return view;
    }

    /** Korean and Japanese lines break between phrases instead of inside a word. */
    void keepPhrases(TextView view) {
        view.setTextLocale(locale);
        if (shortLines) view.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            view.setLineBreakWordStyle(android.graphics.text.LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE);
        }
    }

    /** Steps with arrows between them that point the way the app's language is read. */
    String steps(List<String> steps) {
        boolean rtl = TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL;
        // The marks keep the line in its direction where an arrow stands between two names in Latin letters.
        return rtl ? "\u200F" + TextUtils.join("  \u200F←\u200F  ", steps) : TextUtils.join("  →  ", steps);
    }

    /** A text of the app in its own language, for parts that no page writes. */
    String string(String key) {
        return AppI18n.t(locale.toLanguageTag(), key);
    }

    TextView largeTitle(String value) {
        TextView view = text(value, 28f, p.text, bold);
        view.setLetterSpacing(-0.02f);
        view.setLineSpacing(dp(2), 1f);
        view.setPaddingRelative(dp(ROW_INSET), dp(4), dp(ROW_INSET), dp(12));
        heading(view);
        return view;
    }

    TextView brandTitle() {
        TextView view = largeTitle("ivLyrics");
        SpannableString brand = new SpannableString("ivLyrics");
        brand.setSpan(new FontSpan(AppFonts.brand(context, 800)), 0, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        brand.setSpan(new FontSpan(AppFonts.brand(context, 250)), 2, brand.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setText(brand);
        view.setTextDirection(View.TEXT_DIRECTION_LTR);
        return view;
    }

    LinearLayout sectionHeader(String title, String subtitle) {
        LinearLayout header = vertical();
        header.setPaddingRelative(dp(ROW_INSET), 0, dp(ROW_INSET), dp(10));
        TextView titleView = text(title, 14.5f, p.text2, semi);
        titleView.setLineSpacing(dp(2), 1f);
        heading(titleView);
        header.addView(titleView, matchWrap());
        if (subtitle != null && !subtitle.trim().isEmpty()) {
            header.addView(rowDescription(subtitle), topMargin(matchWrap(), dp(6)));
        }
        return header;
    }

    TextView groupLabel(String value) {
        TextView view = text(value, 14.5f, p.text2, semi);
        view.setPaddingRelative(dp(ROW_INSET), 0, dp(ROW_INSET), dp(10));
        return view;
    }

    TextView rowLabel(String value) {
        TextView view = text(value, LABEL_SP, p.text, regular);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    TextView rowDescription(String value) {
        TextView view = text(value, DETAIL_SP, p.text3, regular);
        view.setLineSpacing(dp(3), 1f);
        return view;
    }

    /**
     * Keeps autofill out of a form. No field here is a name, an address or a password of the listener's, but
     * a page with fields would be described to the autofill service whenever it opens, which takes several
     * display frames and includes API keys.
     */
    static void noAutofill(View form) {
        form.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
    }

    static void heading(View view) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) view.setAccessibilityHeading(true);
    }

    /** Names a control after the label beside it. In a control of several parts that is the text field. */
    private static void labelFor(TextView label, View control) {
        View named = firstField(control);
        if (named == null) named = control;
        if (named.getId() == View.NO_ID) named.setId(View.generateViewId());
        label.setLabelFor(named.getId());
    }

    private static View firstField(View view) {
        if (view instanceof EditText) return view;
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        for (int index = 0; index < group.getChildCount(); index++) {
            View field = firstField(group.getChildAt(index));
            if (field != null) return field;
        }
        return null;
    }

    CharSequence labelWithDescription(String title, String description, float titleSp, float descriptionSp) {
        return labelWithDetail(title, description, p.text3, titleSp, descriptionSp);
    }

    private CharSequence labelWithDetail(String title, CharSequence detail, int color, float titleSp, float detailSp) {
        if (detail == null || detail.toString().trim().isEmpty()) return title;
        SpannableString text = new SpannableString(title + "\n" + detail);
        int start = title.length() + 1;
        text.setSpan(new ForegroundColorSpan(color), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new RelativeSizeSpan(detailSp / titleSp), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new FontSpan(regular), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    /** A typeface for part of a label (the description under a switch or action title). */
    static final class FontSpan extends MetricAffectingSpan {
        private final Typeface typeface;

        FontSpan(Typeface typeface) {
            this.typeface = typeface;
        }

        @Override public void updateDrawState(TextPaint paint) {
            paint.setTypeface(typeface);
        }

        @Override public void updateMeasureState(TextPaint paint) {
            paint.setTypeface(typeface);
        }
    }

    // ------------------------------------------------------------------ containers

    LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    LinearLayout horizontal() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    /** Rows on one rounded surface with a hair of the page showing between them; hidden rows leave no gap. */
    LinearLayout group() {
        LinearLayout group = new GroupLayout(context, p.surface, dp(GROUP_RADIUS), dp(ROW_RADIUS), dp(2));
        group.setTag(GROUP_TAG);
        return group;
    }

    FlowLayout flow(float horizontalGapDp, float verticalGapDp) {
        return new FlowLayout(context, dp(horizontalGapDp), dp(verticalGapDp));
    }

    ButtonRow buttonRow() {
        return new ButtonRow(context, dp(10));
    }

    /** Rows inside an expanded row, kept apart by their own padding. */
    LinearLayout dividedList() {
        return vertical();
    }

    ColumnsLayout columns(int maxColumns, float minColumnDp, float gapDp) {
        float scale = Math.max(1f, Math.min(2f, fontScale()));
        return new ColumnsLayout(context, maxColumns, Math.round(dp(minColumnDp) * scale), dp(gapDp));
    }

    static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams topMargin(LinearLayout.LayoutParams params, int margin) {
        params.topMargin = margin;
        return params;
    }

    // ------------------------------------------------------------------ rows

    /** Label and description above a full-width control. */
    LinearLayout stackRow(String label, String description, View control) {
        LinearLayout row = vertical();
        row.setPaddingRelative(dp(ROW_INSET), dp(16), dp(ROW_INSET), dp(16));
        TextView labelView = rowLabel(label);
        row.addView(labelView, matchWrap());
        if (description != null && !description.trim().isEmpty()) {
            row.addView(rowDescription(description), topMargin(matchWrap(), dp(4)));
        }
        if (control != null) {
            labelFor(labelView, control);
            row.addView(control, topMargin(matchWrap(), dp(12)));
        }
        return row;
    }

    /** Label and description beside a compact control; the control moves under the text when space runs out. */
    AdaptiveRow inlineRow(String label, String description, View control) {
        AdaptiveRow row = new AdaptiveRow(context, dp(96), dp(14));
        row.setPaddingRelative(dp(ROW_INSET), dp(8), dp(12), dp(8));
        row.setMinimumHeight(dp(60));
        LinearLayout texts = vertical();
        TextView labelView = rowLabel(label);
        texts.addView(labelView, matchWrap());
        if (description != null && !description.trim().isEmpty()) {
            texts.addView(rowDescription(description), topMargin(matchWrap(), dp(4)));
        }
        row.addView(texts);
        if (control != null) {
            labelFor(labelView, control);
            row.addView(control);
        }
        return row;
    }

    /** A slider under its label; the current value sits beside the label and can be typed. */
    LinearLayout rangeRow(String label, String description, Range range) {
        LinearLayout row = vertical();
        row.setPaddingRelative(dp(ROW_INSET), dp(6), dp(ROW_INSET), dp(4));
        AdaptiveRow head = new AdaptiveRow(context, dp(96), dp(8));
        TextView labelView = rowLabel(label);
        // The slider says its name itself.
        labelFor(labelView, range.input);
        head.addView(labelView);
        head.addView(range.chip);
        row.addView(head, matchWrap());
        if (description != null && !description.trim().isEmpty()) row.addView(rowDescription(description), matchWrap());
        // The value's touch area reaches below its text, so the slider may start inside it.
        row.addView(range.seekBar, topMargin(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), -dp(8)));
        return row;
    }

    /** A setting with its current value underneath, in the state colour. Pressing it opens the choices. */
    ValueRow valueRow(String label) {
        return new ValueRow(label);
    }

    final class ValueRow extends Button {
        private final String label;
        private CharSequence value = "";

        ValueRow(String label) {
            super(SettingsKit.this.context);
            this.label = label;
            plainButton(this);
            setTextSize(LABEL_SP);
            setTypeface(regular);
            setTextColor(p.text);
            setLineSpacing(dp(4), 1f);
            setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            setPaddingRelative(dp(ROW_INSET), dp(13), dp(ROW_INSET), dp(13));
            setMinHeight(dp(60));
            setMinimumHeight(dp(60));
            setBackground(rowPress());
            setText(label);
        }

        void setValue(CharSequence next) {
            CharSequence shown = next == null ? "" : next;
            if (TextUtils.equals(value, shown)) return;
            value = shown;
            showValue();
        }

        CharSequence value() {
            return value;
        }

        /** Without a choice to make, the row only states its value. */
        void setChoosable(boolean choosable) {
            if (isEnabled() == choosable) return;
            setEnabled(choosable);
            showValue();
        }

        private void showValue() {
            setText(labelWithDetail(label, value, isEnabled() ? p.accentText : p.text2, LABEL_SP, 14f));
        }
    }

    /** Touch feedback of a row; the group draws the surface underneath. */
    Drawable rowPress() {
        return pressable(rect(0x00000000, ROW_RADIUS), ROW_RADIUS);
    }

    private void plainButton(Button button) {
        button.setAllCaps(false);
        button.setStateListAnimator(null);
        button.setElevation(0f);
        button.setSingleLine(false);
        button.setMaxLines(Integer.MAX_VALUE);
        button.setEllipsize(null);
        button.setIncludeFontPadding(false);
        keepPhrases(button);
    }

    /** An on/off row: title, description and the switch are one touch target. */
    Switch toggle(String title, String description) {
        Switch view = new Switch(context);
        view.setText(labelWithDescription(title, description, LABEL_SP, DETAIL_SP));
        view.setTextColor(states(p.text4, p.text, p.text));
        view.setTextSize(LABEL_SP);
        view.setTypeface(regular);
        view.setLineSpacing(dp(3), 1f);
        view.setPaddingRelative(dp(ROW_INSET), dp(13), dp(ROW_INSET), dp(13));
        view.setBackground(rowPress());
        styleSwitch(view);
        view.setMinHeight(dp(60));
        view.setMinimumHeight(dp(60));
        return view;
    }

    void styleSwitch(Switch view) {
        view.setShowText(false);
        view.setSplitTrack(false);
        view.setSwitchPadding(dp(18));
        view.setIncludeFontPadding(false);
        keepPhrases(view);
        SettingsControls.apply(view, p);
        view.setSingleLine(false);
        view.setMaxLines(Integer.MAX_VALUE);
        view.setEllipsize(null);
        view.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        view.setMinHeight(dp(48));
        view.setMinimumHeight(dp(48));
        view.setMinimumWidth(dp(48));
    }

    /** A list action. Only links carry a mark: a chevron would promise another page. */
    Button actionRow(String label, String description, int kind) {
        Button button = new Button(context);
        plainButton(button);
        button.setText(description == null || description.trim().isEmpty() ? label
                : labelWithDescription(label, description, LABEL_SP, DETAIL_SP));
        button.setTextSize(LABEL_SP);
        button.setTypeface(regular);
        button.setLineSpacing(dp(3), 1f);
        button.setTextColor(kind == ACTION_DANGER ? p.danger : p.accentText);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        button.setPaddingRelative(dp(ROW_INSET), dp(13), dp(ROW_INSET), dp(13));
        button.setMinHeight(dp(56));
        button.setMinimumHeight(dp(56));
        button.setMinWidth(dp(48));
        button.setMinimumWidth(dp(48));
        if (kind == ACTION_LINK) {
            button.setCompoundDrawablePadding(dp(12));
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, icon("external", p.text3, 18f), null);
        }
        button.setBackground(rowPress());
        return button;
    }

    /** Centres its icon and label together; a plain button would leave the icon at its edge. */
    private static final class IconLabelButton extends Button {
        IconLabelButton(Context context) {
            super(context);
        }

        @Override protected void onDraw(Canvas canvas) {
            android.text.Layout layout = getLayout();
            float widest = 0f;
            for (int line = 0; layout != null && line < layout.getLineCount(); line++) {
                widest = Math.max(widest, layout.getLineWidth(line));
            }
            float spare = Math.max(0f, getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight() - widest);
            canvas.save();
            canvas.translate(getLayoutDirection() == LAYOUT_DIRECTION_RTL ? -spare / 2f : spare / 2f, 0f);
            super.onDraw(canvas);
            canvas.restore();
        }
    }

    /** A filled button for actions inside rows and sheets. */
    Button button(String label, int kind, String iconName) {
        Button button = iconName == null ? new Button(context) : new IconLabelButton(context);
        plainButton(button);
        button.setText(label);
        button.setTextSize(15f);
        button.setTypeface(semi);
        button.setGravity(iconName == null ? Gravity.CENTER : Gravity.CENTER_VERTICAL | Gravity.START);
        button.setPaddingRelative(dp(18), dp(12), dp(18), dp(12));
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setMinWidth(dp(48));
        button.setMinimumWidth(dp(48));
        int textColor = kind == BUTTON_PRIMARY ? p.inkText : kind == BUTTON_DANGER ? p.danger
                : kind == BUTTON_TEXT ? p.text2 : p.text;
        int fill = kind == BUTTON_PRIMARY ? p.ink : kind == BUTTON_DANGER ? p.dangerSoft
                : kind == BUTTON_TEXT ? 0x00000000 : p.surface2;
        button.setTextColor(textColor);
        button.setBackground(pressable(rect(fill, 14f), 14f));
        if (iconName != null) {
            button.setCompoundDrawablePadding(dp(8));
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(icon(iconName, textColor, 18f), null, null, null);
        }
        return button;
    }

    /** A drop-down field with one graphical chevron. */
    Button picker(String value) {
        Button button = new Button(context);
        plainButton(button);
        button.setText(value);
        button.setTextSize(LABEL_SP);
        button.setTypeface(regular);
        button.setTextColor(p.text);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        button.setPaddingRelative(dp(16), dp(13), dp(14), dp(13));
        button.setMinHeight(dp(52));
        button.setMinimumHeight(dp(52));
        button.setMinWidth(dp(48));
        button.setMinimumWidth(dp(48));
        button.setCompoundDrawablePadding(dp(10));
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, icon("down", p.text3, 20f), null);
        button.setBackground(pressable(rect(p.surface2, 14f), 14f));
        return button;
    }

    ImageButton iconButton(String iconName, String description, float iconDp) {
        ImageButton button = new ImageButton(context);
        button.setImageDrawable(icon(iconName, p.text, iconDp));
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setContentDescription(description);
        button.setBackground(pressable(rect(0x00000000, 24f), 24f));
        button.setPadding(0, 0, 0, 0);
        button.setMinimumWidth(dp(48));
        button.setMinimumHeight(dp(48));
        button.setFocusable(true);
        return button;
    }

    EditText field(String hint, boolean multiLine, boolean secret) {
        EditText input = new EditText(context);
        input.setHint(hint);
        input.setHintTextColor(p.text3);
        input.setTextColor(p.text);
        input.setTextSize(LABEL_SP);
        input.setTypeface(regular);
        input.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        input.setGravity(multiLine ? Gravity.TOP | Gravity.START : Gravity.CENTER_VERTICAL | Gravity.START);
        input.setSingleLine(!multiLine);
        int type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        if (multiLine) {
            type |= InputType.TYPE_TEXT_FLAG_MULTI_LINE;
            input.setMinLines(2);
            input.setMaxLines(4);
        }
        if (secret) type |= InputType.TYPE_TEXT_VARIATION_PASSWORD;
        input.setInputType(type);
        input.setBackground(fieldBackground());
        input.setPaddingRelative(dp(16), dp(13), dp(16), dp(13));
        input.setMinHeight(dp(multiLine ? 80 : 50));
        input.setMinimumHeight(dp(multiLine ? 80 : 50));
        input.setMinWidth(dp(48));
        input.setMinimumWidth(dp(48));
        return input;
    }

    Drawable fieldBackground() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, rect(p.surface2, 14f, p.accent, 1.5f));
        states.addState(new int[]{}, rect(p.surface2, 14f));
        return states;
    }

    /** A secret field with a show/hide toggle that keeps the field's own input type flags. */
    View secretField(EditText input, String showLabel, String hideLabel) {
        LinearLayout row = horizontal();
        row.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton eye = iconButton("eye", showLabel, 20f);
        eye.setImageDrawable(icon("eye", p.text3, 20f));
        eye.setOnClickListener(view -> {
            int type = input.getInputType();
            boolean hidden = (type & InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_PASSWORD;
            int selection = input.getSelectionEnd();
            input.setInputType(hidden
                    ? (type & ~InputType.TYPE_MASK_VARIATION) | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : (type & ~InputType.TYPE_MASK_VARIATION) | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            input.setTypeface(regular);
            if (selection >= 0) input.setSelection(Math.min(selection, input.length()));
            eye.setImageDrawable(icon(hidden ? "eyeOff" : "eye", p.text3, 20f));
            eye.setContentDescription(hidden ? hideLabel : showLabel);
        });
        LinearLayout.LayoutParams eyeParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        eyeParams.setMarginStart(dp(6));
        row.addView(eye, eyeParams);
        return row;
    }

    LinearLayout note(CharSequence value, int tone) {
        LinearLayout note = horizontal();
        note.setGravity(Gravity.TOP);
        int fill = tone == TONE_WARN ? p.warnSoft : tone == TONE_DANGER ? p.dangerSoft : p.infoSoft;
        int accent = tone == TONE_WARN ? p.warn : tone == TONE_DANGER ? p.danger : p.info;
        note.setBackground(rect(fill, 14f));
        note.setPaddingRelative(dp(14), dp(13), dp(14), dp(13));
        ImageView mark = new ImageView(context);
        mark.setImageDrawable(icon(tone == TONE_INFO ? "info" : "warn", accent, 17f));
        LinearLayout.LayoutParams markParams = new LinearLayout.LayoutParams(dp(17), dp(17));
        markParams.topMargin = dp(1);
        note.addView(mark, markParams);
        TextView body = text(value, 13.5f, p.text, regular);
        body.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bodyParams.setMarginStart(dp(10));
        note.addView(body, bodyParams);
        return note;
    }

    /** A line that reports a state in words; a turning arc stands beside it while work is running. */
    LinearLayout statusLine(TextView status) {
        LinearLayout line = horizontal();
        line.setPaddingRelative(dp(ROW_INSET), dp(15), dp(ROW_INSET), dp(15));
        line.setMinimumHeight(dp(52));
        status.setTextColor(p.text2);
        status.setTextSize(14.5f);
        status.setTypeface(regular);
        status.setLineSpacing(dp(3), 1f);
        status.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        line.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ProgressBar busy = busyMark();
        busy.setVisibility(View.GONE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(20), dp(20));
        params.setMarginStart(dp(12));
        line.addView(busy, params);
        return line;
    }

    /** Shows or hides the arc of a {@link #statusLine}. */
    static void setBusy(TextView status, boolean busy) {
        if (status == null || !(status.getParent() instanceof ViewGroup)) return;
        ViewGroup line = (ViewGroup) status.getParent();
        View mark = line.getChildAt(line.getChildCount() - 1);
        if (mark instanceof ProgressBar) mark.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    /** Work that is still running, in words. */
    LinearLayout busyLine(String message) {
        LinearLayout line = horizontal();
        line.addView(busyMark(), new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView words = text(message, 14.5f, p.text2, regular);
        words.setLineSpacing(dp(3), 1f);
        words.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        params.setMarginStart(dp(12));
        line.addView(words, params);
        return line;
    }

    ProgressBar busyMark() {
        ProgressBar busy = new ProgressBar(context);
        busy.setIndeterminate(true);
        busy.setIndeterminateTintList(ColorStateList.valueOf(p.text3));
        busy.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return busy;
    }

    // ------------------------------------------------------------------ choices

    static final class Option {
        final String value;
        final String label;
        final String description;
        /** What a search finds the option by, next to the texts it shows. */
        String keywords = "";
        Drawable icon;
        View visual;

        Option(String value, String label) {
            this(value, label, null);
        }

        Option(String value, String label, String description) {
            this.value = value;
            this.label = label;
            this.description = description;
        }

        Option keywords(String words) {
            keywords = words;
            return this;
        }

        Option icon(Drawable drawable) {
            icon = drawable;
            return this;
        }

        Option visual(View view) {
            visual = view;
            return this;
        }
    }

    interface ChoiceListener {
        void onChoice(String value);
    }

    /** A single choice drawn as a segmented control or picture tiles. */
    final class Choice {
        final ViewGroup view;
        final List<Option> options;
        final List<View> items = new ArrayList<>();
        final boolean tiles;
        String selected;

        Choice(ViewGroup view, List<Option> options, boolean tiles) {
            this.view = view;
            this.options = options;
            this.tiles = tiles;
        }

        void select(String value) {
            selected = value;
            for (int index = 0; index < items.size(); index++) {
                View item = items.get(index);
                boolean on = options.get(index).value.equals(value);
                item.setSelected(on);
                if (tiles) {
                    paintTile(item, options.get(index), on);
                } else {
                    paintSegment((TextView) item, options.get(index), on);
                    if (on) ((SegmentedLayout) view).select(item);
                }
            }
        }

        void setEnabled(boolean enabled) {
            for (View item : items) item.setEnabled(enabled);
            view.setAlpha(enabled ? 1f : 0.45f);
        }
    }

    Choice segmented(List<Option> options, String selected, ChoiceListener listener) {
        SegmentedLayout layout = new SegmentedLayout(context, 0, p.raise, dp(9), dp(3));
        layout.setBackground(rect(p.surface2, 12f));
        Choice choice = new Choice(layout, options, false);
        for (Option option : options) {
            boolean iconOnly = option.icon != null && option.label.isEmpty();
            Segment item = new Segment(context, dp(7));
            item.setText(option.label);
            item.setTextSize(14.5f);
            item.setTypeface(semi);
            item.setIncludeFontPadding(false);
            keepPhrases(item);
            item.setGravity(Gravity.CENTER);
            item.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            item.setPaddingRelative(dp(iconOnly ? 14 : 12), dp(9), dp(iconOnly ? 14 : 12), dp(9));
            item.setMinHeight(dp(48));
            item.setMinimumHeight(dp(48));
            item.setMinWidth(dp(48));
            item.setMinimumWidth(dp(48));
            item.setLineSpacing(dp(2), 1f);
            item.setContentDescription(option.description == null ? option.label : option.description);
            item.setFocusable(true);
            item.setClickable(true);
            item.setIcon(option.icon);
            item.setBackground(new InsetDrawable(pressable(rect(0x00000000, 9f), 9f), dp(3)));
            radioRole(item);
            item.setOnClickListener(view -> {
                if (option.value.equals(choice.selected)) return;
                choice.select(option.value);
                if (listener != null) listener.onChoice(option.value);
                changed();
            });
            choice.items.add(item);
            layout.addView(item);
        }
        choice.select(selected);
        return choice;
    }

    private void paintSegment(TextView item, Option option, boolean on) {
        int color = on ? p.text : p.text3;
        item.setTextColor(color);
        if (option.icon instanceof SvgIcon) ((SvgIcon) option.icon).setColor(color);
        item.invalidate();
    }

    /** One segment. Its icon and label stand together in the middle, however wide the segment is. */
    private static final class Segment extends TextView {
        private final int gap;
        private Drawable icon;

        Segment(Context context, int gap) {
            super(context);
            this.gap = gap;
        }

        void setIcon(Drawable drawable) {
            icon = drawable;
            if (icon != null && length() > 0) {
                setPaddingRelative(getPaddingStart() + icon.getIntrinsicWidth() + gap, getPaddingTop(), getPaddingEnd(), getPaddingBottom());
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (icon == null) return;
            int size = icon.getIntrinsicWidth();
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            float left = (getWidth() - size) / 2f;
            if (length() > 0 && getLayout() != null) {
                float label = 0f;
                for (int line = 0; line < getLayout().getLineCount(); line++) label = Math.max(label, getLayout().getLineWidth(line));
                float slack = Math.max(0f, getWidth() - getPaddingLeft() - getPaddingRight() - label) / 2f;
                left = rtl ? getWidth() - getPaddingRight() + gap - slack : getPaddingLeft() - gap - size + slack;
            }
            int top = (getHeight() - size) / 2;
            icon.setBounds(Math.round(left), top, Math.round(left) + size, top + size);
            icon.draw(canvas);
        }
    }

    /** Pictures of the options with their names underneath; the chosen one carries a ring. */
    Choice tiles(List<Option> options, String selected, int maxColumns, ChoiceListener listener) {
        ColumnsLayout grid = columns(maxColumns, 64f, 8f);
        Choice choice = new Choice(grid, options, true);
        for (Option option : options) {
            LinearLayout tile = vertical();
            tile.setPadding(dp(4), dp(4), dp(4), dp(8));
            tile.setMinimumHeight(dp(48));
            tile.setFocusable(true);
            tile.setClickable(true);
            tile.setBackground(pressable(rect(0x00000000, 16f), 16f));
            tile.setContentDescription(option.description == null ? option.label : option.label + ", " + option.description);
            radioRole(tile);
            android.widget.FrameLayout frame = new android.widget.FrameLayout(context);
            frame.setPadding(dp(4), dp(4), dp(4), dp(4));
            frame.addView(option.visual, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));
            tile.addView(frame, matchWrap());
            TextView title = text(option.label, 13f, p.text2, regular);
            title.setGravity(Gravity.CENTER_HORIZONTAL);
            title.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            title.setLineSpacing(dp(2), 1f);
            tile.addView(title, topMargin(matchWrap(), dp(5)));
            tile.setOnClickListener(view -> {
                if (option.value.equals(choice.selected)) return;
                choice.select(option.value);
                if (listener != null) listener.onChoice(option.value);
                changed();
            });
            choice.items.add(tile);
            grid.addView(tile);
        }
        choice.select(selected);
        return choice;
    }

    private void paintTile(View tile, Option option, boolean on) {
        ViewGroup parts = (ViewGroup) tile;
        parts.getChildAt(0).setBackground(on ? rect(0x00000000, 15f, p.accent, 2f) : null);
        TextView title = (TextView) parts.getChildAt(1);
        title.setTextColor(on ? p.text : p.text3);
        title.setTypeface(on ? semi : regular);
        if (option.visual instanceof ImageView && ((ImageView) option.visual).getDrawable() instanceof SvgIcon) {
            ((SvgIcon) ((ImageView) option.visual).getDrawable()).setColor(on ? p.text : p.text3);
        }
    }

    /** Several views that act as one button, which a screen reader could not tell. */
    static void buttonRole(View view) {
        buttonRole(view, null);
    }

    /** @param open for a button that unfolds something, whether it is unfolded; a screen reader says so in its own words */
    static void buttonRole(View view, java.util.function.BooleanSupplier open) {
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
                if (open == null) return;
                info.addAction(open.getAsBoolean() ? AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE
                        : AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND);
            }

            @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                if (open != null && (action == AccessibilityNodeInfo.ACTION_EXPAND || action == AccessibilityNodeInfo.ACTION_COLLAPSE)) {
                    return host.performClick();
                }
                return super.performAccessibilityAction(host, action, args);
            }
        });
    }

    static void radioRole(View view) {
        radioRole(view, view::isSelected);
    }

    /** @param chosen where the state comes from when something else manages the view's selection */
    static void radioRole(View view, java.util.function.BooleanSupplier chosen) {
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(RadioButton.class.getName());
                info.setCheckable(true);
                info.setChecked(chosen.getAsBoolean());
            }
        });
    }

    /** A checkable chip; its touch target stays 48dp while the drawn chip is smaller. */
    CheckBox chip(String label, Drawable leading) {
        CheckBox chip = new CheckBox(context);
        chip.setButtonDrawable((Drawable) null);
        chip.setText(label);
        chip.setTextSize(14.5f);
        chip.setTypeface(semi);
        chip.setGravity(Gravity.CENTER);
        chip.setSingleLine(false);
        chip.setIncludeFontPadding(false);
        keepPhrases(chip);
        chip.setPaddingRelative(dp(14), dp(9), dp(14), dp(9));
        chip.setMinHeight(dp(48));
        chip.setMinimumHeight(dp(48));
        chip.setMinWidth(dp(48));
        chip.setMinimumWidth(dp(48));
        if (leading != null) {
            chip.setCompoundDrawablePadding(dp(7));
            chip.setCompoundDrawablesRelativeWithIntrinsicBounds(leading, null, null, null);
        }
        paintChip(chip);
        return chip;
    }

    void paintChip(CheckBox chip) {
        StateListDrawable states = new StateListDrawable();
        states.setEnterFadeDuration(90);
        states.setExitFadeDuration(120);
        states.addState(new int[]{android.R.attr.state_checked}, rect(p.accentSoft, 11f));
        states.addState(new int[]{}, rect(p.surface2, 11f));
        // An InsetDrawable reports its insets as padding, so keep the chip's own padding.
        int start = chip.getPaddingStart();
        int top = chip.getPaddingTop();
        int end = chip.getPaddingEnd();
        int bottom = chip.getPaddingBottom();
        chip.setBackground(new InsetDrawable(pressable(states, 11f), 0, dp(5), 0, dp(5)));
        chip.setPaddingRelative(start, top, end, bottom);
        chip.setTextColor(states(p.text4, p.accentText, p.text2));
    }

    /** A small dot of a lyric layer colour, used by the layer chips and the typography rows. */
    Drawable layerMark(int color, float sizeDp) {
        GradientDrawable mark = oval(color, dp(sizeDp));
        return mark;
    }

    Drawable swatchMark(int color, float sizeDp) {
        GradientDrawable mark = oval(color, dp(sizeDp));
        mark.setStroke(Math.max(1, dp(1)), p.line3);
        return mark;
    }

    static final int VISUAL_ALBUM = 0;
    static final int VISUAL_BLUR = 1;
    static final int VISUAL_VIDEO = 2;
    static final int VISUAL_SOLID = 3;

    /** The small picture on a background-mode card (album cover, blurred gradient, video, solid). */
    View modeVisual(int type, int solidColor) {
        View view = new View(context);
        view.setBackground(modeDrawable(type, solidColor));
        view.setMinimumHeight(dp(58));
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    Drawable modeDrawable(int type, int solidColor) {
        if (type == VISUAL_SOLID) return rect(solidColor, TILE_RADIUS);
        if (type == VISUAL_VIDEO) return new VideoVisual(dp(TILE_RADIUS), dp(10));
        if (type == VISUAL_BLUR) {
            GradientDrawable base = rect(0xFF182026, TILE_RADIUS);
            GradientDrawable warm = rect(0x00000000, TILE_RADIUS);
            warm.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            warm.setColors(new int[]{0xCCC8925A, 0x00C8925A});
            warm.setGradientCenter(0.3f, 0.4f);
            warm.setGradientRadius(dp(72));
            GradientDrawable cool = rect(0x00000000, TILE_RADIUS);
            cool.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            cool.setColors(new int[]{0xD94D8480, 0x004D8480});
            cool.setGradientCenter(0.75f, 0.65f);
            cool.setGradientRadius(dp(72));
            return new android.graphics.drawable.LayerDrawable(new Drawable[]{base, warm, cool});
        }
        GradientDrawable album = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFC8925A, 0xFF8C8160, 0xFF4D7472, 0xFF1E2A31});
        album.setCornerRadius(dp(TILE_RADIUS));
        return album;
    }

    /** A tonearm glyph above a tonearm card's label. */
    ImageView armVisual(String iconName) {
        ImageView view = new ImageView(context);
        SvgIcon glyph = new SvgIcon(iconPath(iconName), p.text2, dp(30), 2.2f);
        view.setImageDrawable(glyph);
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setBackground(rect(p.surface2, TILE_RADIUS));
        view.setMinimumHeight(dp(58));
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    /** Dark film stripes with a play mark, the picture for the video background. */
    static final class VideoVisual extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF bounds = new RectF();
        private final float radius;
        private final float stripe;

        VideoVisual(float radius, float stripe) {
            this.radius = radius;
            this.stripe = Math.max(1f, stripe);
        }

        @Override public void draw(Canvas canvas) {
            Rect area = getBounds();
            bounds.set(area);
            clip.reset();
            clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
            int saved = canvas.save();
            canvas.clipPath(clip);
            for (float x = area.left; x < area.right; x += stripe) {
                paint.setColor(((int) ((x - area.left) / stripe)) % 2 == 0 ? 0xFF1B1F2B : 0xFF222838);
                canvas.drawRect(x, area.top, Math.min(area.right, x + stripe), area.bottom, paint);
            }
            float size = Math.min(area.width(), area.height()) * 0.32f;
            Path play = new Path();
            play.moveTo(area.exactCenterX() - size * 0.4f, area.exactCenterY() - size * 0.5f);
            play.lineTo(area.exactCenterX() + size * 0.55f, area.exactCenterY());
            play.lineTo(area.exactCenterX() - size * 0.4f, area.exactCenterY() + size * 0.5f);
            play.close();
            paint.setColor(0xD9FFFFFF);
            canvas.drawPath(play, paint);
            canvas.restoreToCount(saved);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ------------------------------------------------------------------ numbers

    interface RangeListener {
        void onValue(int value, boolean commit);
    }

    /**
     * A slider and a numeric field for one value, placed by {@link #rangeRow}. Values are integers;
     * {@code divisor} formats e.g. 35 as 0.35.
     */
    final class Range {
        final SeekBar seekBar;
        final EditText input;
        final TextView unitView;
        final LinearLayout chip;
        final int min;
        final int max;
        final int step;
        final int divisor;
        private final String label;
        private final String unit;
        RangeListener listener;
        private boolean updating;
        private boolean tracking;

        Range(int min, int max, int step, int divisor, String unit, String label, int standard) {
            this.min = min;
            this.max = max;
            this.step = Math.max(1, step);
            this.divisor = Math.max(1, divisor);
            this.label = label;
            this.unit = unit == null ? "" : unit;
            seekBar = new SeekBar(context);
            seekBar.setMax(Math.max(1, (max - min) / this.step));
            SettingsControls.apply(seekBar, p, standard < min || standard > max ? -1f : (standard - min) / (float) (max - min));
            seekBar.setPaddingRelative(0, 0, 0, 0);
            describe(min);
            seekBar.setMinimumHeight(dp(48));

            chip = horizontal();
            chip.setBackground(rect(0x00000000, 11f));
            input = new EditText(context);
            input.setBackground(null);
            input.setTextColor(p.accentText);
            input.setTextSize(15f);
            input.setTypeface(semi);
            input.setSingleLine(true);
            input.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            input.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
            input.setInputType(this.divisor > 1
                    ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                    : InputType.TYPE_CLASS_NUMBER);
            input.setImeOptions(EditorInfo.IME_ACTION_DONE);
            input.setSelectAllOnFocus(true);
            input.setContentDescription(label);
            input.setMinWidth(dp(48));
            input.setMinimumWidth(dp(48));
            input.setMinHeight(dp(48));
            input.setMinimumHeight(dp(48));
            boolean hasUnit = unit != null && !unit.isEmpty();
            input.setPaddingRelative(dp(10), 0, hasUnit ? dp(1) : 0, 0);
            chip.addView(input, wrap());
            unitView = text(hasUnit ? unit : "", 15f, p.accentText, semi);
            unitView.setVisibility(hasUnit ? View.VISIBLE : View.GONE);
            unitView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            chip.addView(unitView, wrap());

            seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    int value = Range.this.min + progress * Range.this.step;
                    describe(value);
                    if (updating) return;
                    if (!input.hasFocus()) input.setText(format(value));
                    if (!fromUser || listener == null) return;
                    listener.onValue(value, false);
                    // Keys and accessibility actions move the slider without a touch gesture.
                    if (!tracking) listener.onValue(value, true);
                    changed();
                }

                @Override public void onStartTrackingTouch(SeekBar bar) {
                    tracking = true;
                    if (input.hasFocus()) input.clearFocus();
                }

                @Override public void onStopTrackingTouch(SeekBar bar) {
                    tracking = false;
                    if (listener != null) listener.onValue(value(), true);
                    changed();
                }
            });
            input.setOnEditorActionListener((view, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_DONE
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_DOWN)) {
                    commitInput();
                }
                return false;
            });
            input.setOnFocusChangeListener((view, focused) -> {
                chip.setBackground(rect(focused ? p.surface2 : 0x00000000, 11f));
                chip.setPaddingRelative(0, 0, focused ? dp(10) : 0, 0);
                if (!focused) commitInput();
            });
            input.setText(format(min));
        }

        int value() {
            return min + seekBar.getProgress() * step;
        }

        /** Without this a screen reader reads how far along the track the thumb is, not the value. */
        private void describe(int value) {
            boolean state = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R;
            if (state) seekBar.setStateDescription(format(value) + unit);
            seekBar.setContentDescription(state ? label : label + ", " + format(value) + unit);
        }

        void setValue(int value) {
            int next = snap(value);
            updating = true;
            seekBar.setProgress((next - min) / step);
            if (!input.hasFocus()) input.setText(format(next));
            updating = false;
        }

        void setEnabled(boolean enabled) {
            seekBar.setEnabled(enabled);
            input.setEnabled(enabled);
            chip.setAlpha(enabled ? 1f : 0.45f);
        }

        String format(int value) {
            if (divisor == 1) return String.valueOf(value);
            String text = String.format(Locale.ROOT, "%.2f", value / (float) divisor);
            while (text.contains(".") && (text.endsWith("0") || text.endsWith("."))) {
                text = text.substring(0, text.length() - 1);
            }
            return text;
        }

        int snap(int value) {
            int clamped = Math.max(min, Math.min(max, value));
            return min + Math.round((clamped - min) / (float) step) * step;
        }

        private void commitInput() {
            String raw = input.getText().toString().trim().replace(',', '.');
            int target;
            try {
                target = Math.round(Float.parseFloat(raw) * divisor);
            } catch (NumberFormatException error) {
                input.setText(format(value()));
                return;
            }
            int next = snap(target);
            boolean differs = next != value();
            setValue(next);
            String formatted = format(next);
            if (!formatted.contentEquals(input.getText())) input.setText(formatted);
            if (differs && listener != null) {
                listener.onValue(next, false);
                listener.onValue(next, true);
                changed();
            }
        }
    }

    /** @param standard the value the app starts with, marked on the track; outside the range for none */
    Range range(int min, int max, int step, int divisor, String unit, String label, int standard) {
        return new Range(min, max, step, divisor, unit, label, standard);
    }

    /** A number with − and + buttons around an existing input. */
    LinearLayout stepper(EditText input, int min, int max, int step, String label) {
        LinearLayout box = horizontal();
        box.setBackground(rect(p.surface2, 14f));
        ImageButton minus = iconButton("minus", label + " -" + step, 18f);
        ImageButton plus = iconButton("plus", label + " +" + step, 18f);
        input.setBackground(null);
        input.setGravity(Gravity.CENTER);
        input.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        input.setTextSize(15.5f);
        input.setTypeface(semi);
        input.setTextColor(p.text);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setContentDescription(label);
        input.setMinWidth(dp(64));
        input.setMinimumWidth(dp(64));
        input.setMinHeight(dp(48));
        input.setMinimumHeight(dp(48));
        input.setPadding(dp(6), 0, dp(6), 0);
        minus.setOnClickListener(view -> bump(input, -step, min, max));
        plus.setOnClickListener(view -> bump(input, step, min, max));
        box.addView(minus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        box.addView(input, wrap());
        box.addView(plus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        return box;
    }

    private void bump(EditText input, int delta, int min, int max) {
        int current;
        try {
            current = Integer.parseInt(input.getText().toString().trim());
        } catch (NumberFormatException error) {
            current = min;
        }
        int next = Math.max(min, Math.min(max, current + delta));
        input.setText(String.valueOf(next));
        input.setSelection(input.length());
        changed();
    }

    // ------------------------------------------------------------------ navigation
    /** One menu of the settings home. {@code lead} is its icon, or the cover of the playing song. */
    LinearLayout homeItem(View lead, float leadDp, String title, String summary) {
        LinearLayout item = horizontal();
        item.setPaddingRelative(dp(ROW_INSET), dp(12), dp(ROW_INSET), dp(12));
        item.setMinimumHeight(dp(68));
        item.setFocusable(true);
        item.setClickable(true);
        buttonRole(item);
        item.setBackground(rowPress());
        lead.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(lead, new LinearLayout.LayoutParams(dp(leadDp), dp(leadDp)));
        LinearLayout texts = vertical();
        TextView titleView = text(title, 16.5f, p.text, regular);
        titleView.setLineSpacing(dp(2), 1f);
        texts.addView(titleView, matchWrap());
        TextView summaryView = text(summary, DETAIL_SP, p.text3, regular);
        summaryView.setSingleLine(true);
        summaryView.setEllipsize(TextUtils.TruncateAt.END);
        summaryView.setVisibility(summary == null || summary.isEmpty() ? View.GONE : View.VISIBLE);
        texts.addView(summaryView, topMargin(matchWrap(), dp(5)));
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textParams.setMarginStart(dp(18));
        item.addView(texts, textParams);
        return item;
    }

    ImageView homeIcon(String iconName) {
        ImageView view = new ImageView(context);
        view.setImageDrawable(icon(iconName, p.text2, 24f));
        view.setScaleType(ImageView.ScaleType.CENTER);
        return view;
    }

    LinearLayout searchResult(CharSequence title, String subtitle) {
        LinearLayout item = vertical();
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPaddingRelative(dp(ROW_INSET), dp(12), dp(ROW_INSET), dp(12));
        item.setMinimumHeight(dp(60));
        item.setFocusable(true);
        item.setClickable(true);
        buttonRole(item);
        item.setBackground(rowPress());
        TextView titleView = text(title, LABEL_SP, p.text, regular);
        titleView.setLineSpacing(dp(2), 1f);
        item.addView(titleView, matchWrap());
        if (!subtitle.isEmpty()) item.addView(rowDescription(subtitle), topMargin(matchWrap(), dp(4)));
        return item;
    }

    /**
     * What a search compares, letter by letter as long as the text itself. A Turkish capital dotted I has a
     * second character in lower case, which nobody types.
     */
    static String searchable(String text) {
        return text.toLowerCase(Locale.ROOT).replace("\u0307", "").replace('\u0131', 'i');
    }

    CharSequence highlight(String value, String query) {
        SpannableString text = new SpannableString(value);
        if (query == null || query.isEmpty()) return text;
        int start = searchable(value).indexOf(searchable(query));
        if (start >= 0) {
            int end = Math.min(value.length(), start + query.length());
            // Whole written letters: a vowel sign or an accent on its own would stand on a dotted circle.
            BreakIterator letters = BreakIterator.getCharacterInstance(locale);
            letters.setText(value);
            if (!letters.isBoundary(end)) end = letters.following(end);
            if (!letters.isBoundary(start)) start = letters.preceding(start);
            text.setSpan(new ForegroundColorSpan(p.accentText), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            // Letters that join, as in Arabic and Hindi, would come apart where the weight changes.
            if (!joins(value.codePointAt(start))) text.setSpan(new FontSpan(semi), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return text;
    }

    private static boolean joins(int letter) {
        Character.UnicodeScript script = Character.UnicodeScript.of(letter);
        return script == Character.UnicodeScript.ARABIC || script == Character.UnicodeScript.DEVANAGARI
                || script == Character.UnicodeScript.BENGALI;
    }

    // ------------------------------------------------------------------ layouts

    /**
     * Draws the surface under every visible row and clips the whole group to one rounded outline, so rows
     * only need the small inner corner and the first and last ones need no special case.
     */
    static final class GroupLayout extends LinearLayout {
        private final Paint surface = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float rowRadius;

        GroupLayout(Context context, int color, float radius, float rowRadius, int gap) {
            super(context);
            this.rowRadius = rowRadius;
            surface.setColor(color);
            setOrientation(VERTICAL);
            GradientDrawable divider = new GradientDrawable();
            divider.setColor(0x00000000);
            divider.setSize(1, gap);
            setDividerDrawable(divider);
            setShowDividers(SHOW_DIVIDER_MIDDLE);
            setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View view, android.graphics.Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                }
            });
            setClipToOutline(true);
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            for (int index = 0; index < getChildCount(); index++) {
                View row = getChildAt(index);
                if (row.getVisibility() != VISIBLE) continue;
                float shift = row.getTranslationY();
                canvas.drawRoundRect(row.getLeft(), row.getTop() + shift, row.getRight(), row.getBottom() + shift,
                        rowRadius, rowRadius, surface);
            }
            super.dispatchDraw(canvas);
        }
    }

    /** Buttons side by side at equal widths; they stand on top of each other when a label would have to wrap. */
    static final class ButtonRow extends ViewGroup {
        private final int gap;
        private int columns = 1;

        ButtonRow(Context context, int gap) {
            super(context);
            this.gap = gap;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            List<View> visible = visibleChildren(this);
            int count = Math.max(1, visible.size());
            int natural = 0;
            for (View child : visible) {
                child.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                natural = Math.max(natural, child.getMeasuredWidth());
            }
            int padding = getPaddingLeft() + getPaddingRight();
            int width = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED
                    ? natural * count + gap * (count - 1) + padding : MeasureSpec.getSize(widthSpec);
            int available = Math.max(0, width - padding);
            columns = natural <= (available - gap * (count - 1)) / count ? count : 1;
            int total = measureRows(visible, columns, Math.max(0, (available - gap * (columns - 1)) / columns), gap);
            setMeasuredDimension(width, resolveSize(total + getPaddingTop() + getPaddingBottom(), heightSpec));
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            layoutRows(this, visibleChildren(this), columns, gap);
        }
    }

    /** Lays children out in lines, wrapping like text; mirrors for right-to-left languages. */
    static final class FlowLayout extends ViewGroup {
        private final int horizontalGap;
        private final int verticalGap;

        FlowLayout(Context context, int horizontalGap, int verticalGap) {
            super(context);
            this.horizontalGap = horizontalGap;
            this.verticalGap = verticalGap;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int mode = MeasureSpec.getMode(widthSpec);
            int limit = mode == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE / 4
                    : Math.max(0, MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight());
            int lineWidth = 0;
            int lineHeight = 0;
            int total = 0;
            int widest = 0;
            boolean any = false;
            for (int index = 0; index < getChildCount(); index++) {
                View child = getChildAt(index);
                if (child.getVisibility() == GONE) continue;
                child.measure(MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                int width = child.getMeasuredWidth();
                if (lineWidth > 0 && lineWidth + horizontalGap + width > limit) {
                    total += lineHeight + verticalGap;
                    widest = Math.max(widest, lineWidth);
                    lineWidth = 0;
                    lineHeight = 0;
                }
                lineWidth += (lineWidth > 0 ? horizontalGap : 0) + width;
                lineHeight = Math.max(lineHeight, child.getMeasuredHeight());
                any = true;
            }
            if (any) {
                total += lineHeight;
                widest = Math.max(widest, lineWidth);
            }
            int width = mode == MeasureSpec.EXACTLY ? MeasureSpec.getSize(widthSpec)
                    : widest + getPaddingLeft() + getPaddingRight();
            if (mode == MeasureSpec.AT_MOST) width = Math.min(width, MeasureSpec.getSize(widthSpec));
            setMeasuredDimension(width, resolveSize(total + getPaddingTop() + getPaddingBottom(), heightSpec));
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int width = right - left;
            int limit = Math.max(0, width - getPaddingLeft() - getPaddingRight());
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int y = getPaddingTop();
            int index = 0;
            int count = getChildCount();
            while (index < count) {
                int end = index;
                int lineWidth = 0;
                int lineHeight = 0;
                for (; end < count; end++) {
                    View child = getChildAt(end);
                    if (child.getVisibility() == GONE) continue;
                    int childWidth = child.getMeasuredWidth();
                    if (lineWidth > 0 && lineWidth + horizontalGap + childWidth > limit) break;
                    lineWidth += (lineWidth > 0 ? horizontalGap : 0) + childWidth;
                    lineHeight = Math.max(lineHeight, child.getMeasuredHeight());
                }
                int x = 0;
                for (int position = index; position < end; position++) {
                    View child = getChildAt(position);
                    if (child.getVisibility() == GONE) continue;
                    int childWidth = child.getMeasuredWidth();
                    int childHeight = child.getMeasuredHeight();
                    int childLeft = rtl ? width - getPaddingRight() - x - childWidth : getPaddingLeft() + x;
                    int childTop = y + (lineHeight - childHeight) / 2;
                    child.layout(childLeft, childTop, childLeft + childWidth, childTop + childHeight);
                    x += childWidth + horizontalGap;
                }
                y += lineHeight + verticalGap;
                index = end == index ? end + 1 : end;
            }
        }
    }

    /** Equal-width columns that drop to fewer columns when a column would get too narrow. */
    static final class ColumnsLayout extends ViewGroup {
        private final int maxColumns;
        private final int minColumnWidth;
        private final int gap;
        private int columns = 1;

        ColumnsLayout(Context context, int maxColumns, int minColumnWidth, int gap) {
            super(context);
            this.maxColumns = Math.max(1, maxColumns);
            this.minColumnWidth = minColumnWidth;
            this.gap = gap;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            List<View> visible = visibleChildren(this);
            int width = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED
                    ? minColumnWidth * maxColumns + gap * (maxColumns - 1) + getPaddingLeft() + getPaddingRight()
                    : MeasureSpec.getSize(widthSpec);
            int available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
            columns = maxColumns;
            // Only counts that leave no half-empty row: 4 becomes 2, and 6 becomes 3.
            while (columns > 1 && ((available - gap * (columns - 1)) / columns < minColumnWidth || maxColumns % columns != 0)) columns--;
            int columnWidth = Math.max(0, (available - gap * (columns - 1)) / columns);
            int total = measureRows(visible, columns, columnWidth, gap);
            setMeasuredDimension(width, resolveSize(total + getPaddingTop() + getPaddingBottom(), heightSpec));
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            layoutRows(this, visibleChildren(this), columns, gap);
        }
    }

    /** Segmented options: one row when every label fits, otherwise two columns or a single column. */
    static final class SegmentedLayout extends ViewGroup {
        private final int gap;
        private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF from = new RectF();
        private final RectF shown = new RectF();
        private final RectF to = new RectF();
        private final float radius;
        private final float inset;
        private int columns = 1;
        private View selected;
        private android.animation.ValueAnimator slide;

        SegmentedLayout(Context context, int gap, int markColor, float radius, float inset) {
            super(context);
            this.gap = gap;
            this.radius = radius;
            this.inset = inset;
            mark.setColor(markColor);
            setWillNotDraw(false);
        }

        /** Moves the mark to the chosen segment; it slides only while the control is on screen. */
        void select(View item) {
            if (item == selected) return;
            boolean move = selected != null && SettingsMotion.enabled(this) && !isLayoutRequested();
            selected = item;
            if (slide != null) slide.cancel();
            slide = null;
            target(to);
            if (!move) {
                shown.set(to);
                invalidate();
                return;
            }
            from.set(shown);
            slide = android.animation.ValueAnimator.ofFloat(0f, 1f);
            slide.setDuration(SettingsMotion.EXPAND_MS);
            slide.setInterpolator(SettingsMotion.EMPHASIZED);
            slide.addUpdateListener(animation -> {
                float t = (Float) animation.getAnimatedValue();
                shown.set(from.left + (to.left - from.left) * t, from.top + (to.top - from.top) * t,
                        from.right + (to.right - from.right) * t, from.bottom + (to.bottom - from.bottom) * t);
                invalidate();
            });
            slide.start();
        }

        private void target(RectF bounds) {
            if (selected == null) bounds.setEmpty();
            else bounds.set(selected.getLeft() + inset, selected.getTop() + inset,
                    selected.getRight() - inset, selected.getBottom() - inset);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (!shown.isEmpty()) canvas.drawRoundRect(shown, radius, radius, mark);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            List<View> visible = visibleChildren(this);
            int count = Math.max(1, visible.size());
            int widest = 0;
            for (View child : visible) widest = Math.max(widest, minimumWidth(child));
            int natural = widest * count + gap * (count - 1) + getPaddingLeft() + getPaddingRight();
            // Beside a label the control is only as wide as its options need.
            int width = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED ? natural
                    : MeasureSpec.getMode(widthSpec) == MeasureSpec.AT_MOST ? Math.min(natural, MeasureSpec.getSize(widthSpec))
                    : MeasureSpec.getSize(widthSpec);
            int available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
            columns = count;
            if (!fits(visible, available, count)) {
                columns = count >= 4 && count % 2 == 0 && fits(visible, available, 2) ? 2 : 1;
            }
            int columnWidth = Math.max(0, (available - gap * (columns - 1)) / columns);
            int total = measureRows(visible, columns, columnWidth, gap);
            setMeasuredDimension(width, resolveSize(total + getPaddingTop() + getPaddingBottom(), heightSpec));
        }

        private boolean fits(List<View> visible, int available, int columnCount) {
            int share = (available - gap * (columnCount - 1)) / columnCount;
            for (View child : visible) {
                if (minimumWidth(child) > share) return false;
            }
            return true;
        }

        private static int minimumWidth(View view) {
            if (view instanceof TextView) {
                TextView text = (TextView) view;
                int widest = 0;
                for (String word : text.getText().toString().split("\\s+")) {
                    widest = Math.max(widest, (int) Math.ceil(text.getPaint().measureText(word)));
                }
                return Math.max(text.getMinimumWidth(), widest + text.getPaddingStart() + text.getPaddingEnd());
            }
            view.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            return view.getMeasuredWidth();
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            layoutRows(this, visibleChildren(this), columns, gap);
            if (slide == null || !slide.isRunning()) {
                target(to);
                shown.set(to);
            } else {
                target(to);
            }
        }
    }

    private static List<View> visibleChildren(ViewGroup group) {
        List<View> visible = new ArrayList<>();
        for (int index = 0; index < group.getChildCount(); index++) {
            View child = group.getChildAt(index);
            if (child.getVisibility() != View.GONE) visible.add(child);
        }
        return visible;
    }

    /** Measures rows of equal-width cells; cells in one row share the tallest cell's height. */
    private static int measureRows(List<View> visible, int columns, int columnWidth, int gap) {
        int total = 0;
        for (int start = 0; start < visible.size(); start += columns) {
            int end = Math.min(visible.size(), start + columns);
            int rowHeight = 0;
            for (int index = start; index < end; index++) {
                View child = visible.get(index);
                child.measure(View.MeasureSpec.makeMeasureSpec(columnWidth, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                rowHeight = Math.max(rowHeight, child.getMeasuredHeight());
            }
            for (int index = start; index < end; index++) {
                visible.get(index).measure(View.MeasureSpec.makeMeasureSpec(columnWidth, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(rowHeight, View.MeasureSpec.EXACTLY));
            }
            total += rowHeight + (start > 0 ? gap : 0);
        }
        return total;
    }

    private static void layoutRows(ViewGroup parent, List<View> visible, int columns, int gap) {
        boolean rtl = parent.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int width = parent.getWidth();
        int y = parent.getPaddingTop();
        for (int start = 0; start < visible.size(); start += columns) {
            int end = Math.min(visible.size(), start + columns);
            int x = 0;
            int rowHeight = 0;
            for (int index = start; index < end; index++) {
                View child = visible.get(index);
                int childWidth = child.getMeasuredWidth();
                int childHeight = child.getMeasuredHeight();
                int childLeft = rtl ? width - parent.getPaddingRight() - x - childWidth : parent.getPaddingLeft() + x;
                child.layout(childLeft, y, childLeft + childWidth, y + childHeight);
                x += childWidth + gap;
                rowHeight = Math.max(rowHeight, childHeight);
            }
            y += rowHeight + gap;
        }
    }

    /**
     * The first child takes the remaining width; the others keep their natural size beside it. When the
     * first child would get narrower than {@code minMain}, or too narrow for one of its words, the others
     * move below it, aligned to the end.
     */
    static final class AdaptiveRow extends ViewGroup {
        private final int minMain;
        private final int gap;
        private boolean stacked;

        AdaptiveRow(Context context, int minMain, int gap) {
            super(context);
            this.minMain = minMain;
            this.gap = gap;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            boolean unspecified = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED;
            int width = unspecified ? Integer.MAX_VALUE / 4 : MeasureSpec.getSize(widthSpec);
            int available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
            int trailingWidth = 0;
            int trailingHeight = 0;
            int trailingCount = 0;
            for (int index = 1; index < getChildCount(); index++) {
                View child = getChildAt(index);
                if (child.getVisibility() == GONE) continue;
                child.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                trailingWidth += (trailingCount > 0 ? gap : 0) + child.getMeasuredWidth();
                trailingHeight = Math.max(trailingHeight, child.getMeasuredHeight());
                trailingCount++;
            }
            View main = getChildCount() > 0 ? getChildAt(0) : null;
            int mainAvailable = available - (trailingCount > 0 ? trailingWidth + gap : 0);
            stacked = trailingCount > 0 && (mainAvailable < minMain || breaksWord(main, mainAvailable));
            int height;
            if (main == null || main.getVisibility() == GONE) {
                height = trailingHeight;
            } else if (!stacked) {
                main.measure(MeasureSpec.makeMeasureSpec(Math.max(0, mainAvailable), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                height = Math.max(main.getMeasuredHeight(), trailingHeight);
            } else {
                main.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                height = main.getMeasuredHeight() + gap + trailingHeight;
            }
            int measuredWidth = unspecified ? Math.min(width, (main == null ? 0 : main.getMeasuredWidth())
                    + trailingWidth + gap + getPaddingLeft() + getPaddingRight()) : width;
            int measuredHeight = Math.max(getSuggestedMinimumHeight(), height + getPaddingTop() + getPaddingBottom());
            setMeasuredDimension(measuredWidth, resolveSize(measuredHeight, heightSpec));
        }

        /** Whether a text in this view has a word, or a part before a hyphen, that is wider than its line. */
        private static boolean breaksWord(View view, int width) {
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int index = 0; index < group.getChildCount(); index++) {
                    if (breaksWord(group.getChildAt(index), width)) return true;
                }
                return false;
            }
            if (!(view instanceof TextView) || view.getVisibility() == GONE) return false;
            TextView text = (TextView) view;
            String value = text.getText().toString();
            if (text.getPaint().measureText(value) <= width) return false;
            java.text.BreakIterator breaks = java.text.BreakIterator.getLineInstance(text.getTextLocale());
            breaks.setText(value);
            int start = breaks.first();
            for (int end = breaks.next(); end != java.text.BreakIterator.DONE; start = end, end = breaks.next()) {
                if (text.getPaint().measureText(value.substring(start, end).trim()) > width) return true;
            }
            return false;
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int width = right - left;
            int innerTop = getPaddingTop();
            int innerHeight = bottom - top - getPaddingTop() - getPaddingBottom();
            View main = getChildCount() > 0 ? getChildAt(0) : null;
            int trailingTop;
            int trailingHeight = 0;
            int trailingWidth = 0;
            int trailingCount = 0;
            for (int index = 1; index < getChildCount(); index++) {
                View child = getChildAt(index);
                if (child.getVisibility() == GONE) continue;
                trailingWidth += (trailingCount > 0 ? gap : 0) + child.getMeasuredWidth();
                trailingHeight = Math.max(trailingHeight, child.getMeasuredHeight());
                trailingCount++;
            }
            int x;
            if (main != null && main.getVisibility() != GONE) {
                int mainWidth = main.getMeasuredWidth();
                int mainHeight = main.getMeasuredHeight();
                int mainTop = stacked ? innerTop : innerTop + (innerHeight - mainHeight) / 2;
                int mainLeft = rtl ? width - getPaddingRight() - mainWidth : getPaddingLeft();
                main.layout(mainLeft, mainTop, mainLeft + mainWidth, mainTop + mainHeight);
                if (stacked) {
                    trailingTop = mainTop + mainHeight + gap;
                    x = width - getPaddingLeft() - getPaddingRight() - trailingWidth;
                } else {
                    trailingTop = innerTop;
                    x = mainWidth + gap;
                }
            } else {
                trailingTop = innerTop;
                x = 0;
            }
            int rowHeight = stacked ? trailingHeight : innerHeight;
            for (int index = 1; index < getChildCount(); index++) {
                View child = getChildAt(index);
                if (child.getVisibility() == GONE) continue;
                int childWidth = child.getMeasuredWidth();
                int childHeight = child.getMeasuredHeight();
                int childLeft = rtl ? width - getPaddingRight() - x - childWidth : getPaddingLeft() + x;
                int childTop = trailingTop + (rowHeight - childHeight) / 2;
                child.layout(childLeft, childTop, childLeft + childWidth, childTop + childHeight);
                x += childWidth + gap;
            }
        }
    }

    // ------------------------------------------------------------------ drawables

    /** A stroked 24×24 icon from SVG path data, the same data the settings lab draws. */
    static final class SvgIcon extends Drawable {
        private static final Map<String, Path> CACHE = new HashMap<>();
        private final Path path;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;
        private boolean mirrored;

        SvgIcon(String data, int color, int size, float strokeWidth) {
            this.path = parsed(data);
            this.size = size;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(strokeWidth);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(color);
        }

        static synchronized Path parsed(String data) {
            Path cached = CACHE.get(data);
            if (cached == null) {
                cached = PathParser.parse(data);
                CACHE.put(data, cached);
            }
            return cached;
        }

        void setColor(int color) {
            if (paint.getColor() == color) return;
            paint.setColor(color);
            invalidateSelf();
        }

        void setStrokeWidth(float width) {
            paint.setStrokeWidth(width);
            invalidateSelf();
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) return;
            float scale = Math.min(bounds.width(), bounds.height()) / 24f;
            int saved = canvas.save();
            canvas.translate(bounds.exactCenterX(), bounds.exactCenterY());
            if (mirrored && getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) canvas.scale(-1f, 1f);
            canvas.scale(scale, scale);
            canvas.translate(-12f, -12f);
            canvas.drawPath(path, paint);
            canvas.restoreToCount(saved);
        }

        @Override public boolean onLayoutDirectionChanged(int layoutDirection) {
            invalidateSelf();
            return mirrored;
        }

        @Override public void setAutoMirrored(boolean value) {
            mirrored = value;
        }

        @Override public boolean isAutoMirrored() {
            return mirrored;
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** SVG path data (M L H V C S Q T A Z, absolute and relative) to an android.graphics.Path. */
    static final class PathParser {
        private final String data;
        private int index;

        private PathParser(String data) {
            this.data = data == null ? "" : data;
        }

        static Path parse(String data) {
            Path path = new Path();
            try {
                new PathParser(data).run(path);
            } catch (RuntimeException ignored) {
                // Keep what was parsed: an icon must never take the settings screen down.
            }
            return path;
        }

        private void run(Path path) {
            float x = 0f;
            float y = 0f;
            float startX = 0f;
            float startY = 0f;
            float controlX = 0f;
            float controlY = 0f;
            char command = 0;
            char previous = 0;
            while (true) {
                skipSeparators();
                if (index >= data.length()) return;
                char next = data.charAt(index);
                if (isCommand(next)) {
                    command = next;
                    index++;
                } else if (command == 0) {
                    return;
                }
                boolean relative = Character.isLowerCase(command);
                char type = Character.toUpperCase(command);
                float ox = relative ? x : 0f;
                float oy = relative ? y : 0f;
                switch (type) {
                    case 'M': {
                        x = number() + ox;
                        y = number() + oy;
                        path.moveTo(x, y);
                        startX = x;
                        startY = y;
                        command = relative ? 'l' : 'L';
                        break;
                    }
                    case 'L': {
                        x = number() + ox;
                        y = number() + oy;
                        path.lineTo(x, y);
                        break;
                    }
                    case 'H': {
                        x = number() + ox;
                        path.lineTo(x, y);
                        break;
                    }
                    case 'V': {
                        y = number() + oy;
                        path.lineTo(x, y);
                        break;
                    }
                    case 'C': {
                        float x1 = number() + ox;
                        float y1 = number() + oy;
                        float x2 = number() + ox;
                        float y2 = number() + oy;
                        x = number() + ox;
                        y = number() + oy;
                        path.cubicTo(x1, y1, x2, y2, x, y);
                        controlX = x2;
                        controlY = y2;
                        break;
                    }
                    case 'S': {
                        float x1 = previous == 'C' || previous == 'S' ? 2f * x - controlX : x;
                        float y1 = previous == 'C' || previous == 'S' ? 2f * y - controlY : y;
                        float x2 = number() + ox;
                        float y2 = number() + oy;
                        x = number() + ox;
                        y = number() + oy;
                        path.cubicTo(x1, y1, x2, y2, x, y);
                        controlX = x2;
                        controlY = y2;
                        break;
                    }
                    case 'Q': {
                        float x1 = number() + ox;
                        float y1 = number() + oy;
                        x = number() + ox;
                        y = number() + oy;
                        path.quadTo(x1, y1, x, y);
                        controlX = x1;
                        controlY = y1;
                        break;
                    }
                    case 'T': {
                        float x1 = previous == 'Q' || previous == 'T' ? 2f * x - controlX : x;
                        float y1 = previous == 'Q' || previous == 'T' ? 2f * y - controlY : y;
                        x = number() + ox;
                        y = number() + oy;
                        path.quadTo(x1, y1, x, y);
                        controlX = x1;
                        controlY = y1;
                        break;
                    }
                    case 'A': {
                        float rx = number();
                        float ry = number();
                        float rotation = number();
                        boolean large = flag();
                        boolean sweep = flag();
                        float endX = number() + ox;
                        float endY = number() + oy;
                        arc(path, x, y, rx, ry, rotation, large, sweep, endX, endY);
                        x = endX;
                        y = endY;
                        break;
                    }
                    case 'Z': {
                        path.close();
                        x = startX;
                        y = startY;
                        command = 0;
                        break;
                    }
                    default:
                        return;
                }
                previous = type;
            }
        }

        private static void arc(Path path, float x0, float y0, float rxIn, float ryIn, float angle,
                                boolean large, boolean sweep, float x, float y) {
            if (x0 == x && y0 == y) return;
            double rx = Math.abs(rxIn);
            double ry = Math.abs(ryIn);
            if (rx == 0 || ry == 0) {
                path.lineTo(x, y);
                return;
            }
            double phi = Math.toRadians(angle % 360f);
            double cos = Math.cos(phi);
            double sin = Math.sin(phi);
            double dx = (x0 - x) / 2.0;
            double dy = (y0 - y) / 2.0;
            double x1 = cos * dx + sin * dy;
            double y1 = -sin * dx + cos * dy;
            double lambda = (x1 * x1) / (rx * rx) + (y1 * y1) / (ry * ry);
            if (lambda > 1) {
                double scale = Math.sqrt(lambda);
                rx *= scale;
                ry *= scale;
            }
            double numerator = rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1;
            double denominator = rx * rx * y1 * y1 + ry * ry * x1 * x1;
            double coefficient = denominator == 0 ? 0 : Math.sqrt(Math.max(0, numerator / denominator));
            if (large == sweep) coefficient = -coefficient;
            double cx1 = coefficient * rx * y1 / ry;
            double cy1 = coefficient * -ry * x1 / rx;
            double cx = cos * cx1 - sin * cy1 + (x0 + x) / 2.0;
            double cy = sin * cx1 + cos * cy1 + (y0 + y) / 2.0;
            double start = vectorAngle(1, 0, (x1 - cx1) / rx, (y1 - cy1) / ry);
            double extent = vectorAngle((x1 - cx1) / rx, (y1 - cy1) / ry, (-x1 - cx1) / rx, (-y1 - cy1) / ry);
            if (!sweep && extent > 0) extent -= 2 * Math.PI;
            else if (sweep && extent < 0) extent += 2 * Math.PI;
            int segments = Math.max(1, (int) Math.ceil(Math.abs(extent) / (Math.PI / 2)));
            double delta = extent / segments;
            double handle = 4.0 / 3.0 * Math.tan(delta / 4);
            double fromX = x0;
            double fromY = y0;
            double theta = start;
            for (int segment = 0; segment < segments; segment++) {
                double cos1 = Math.cos(theta);
                double sin1 = Math.sin(theta);
                double theta2 = theta + delta;
                double cos2 = Math.cos(theta2);
                double sin2 = Math.sin(theta2);
                double toX = cos * rx * cos2 - sin * ry * sin2 + cx;
                double toY = sin * rx * cos2 + cos * ry * sin2 + cy;
                double d1x = -rx * sin1;
                double d1y = ry * cos1;
                double d2x = -rx * sin2;
                double d2y = ry * cos2;
                double c1x = fromX + handle * (cos * d1x - sin * d1y);
                double c1y = fromY + handle * (sin * d1x + cos * d1y);
                double c2x = toX - handle * (cos * d2x - sin * d2y);
                double c2y = toY - handle * (sin * d2x + cos * d2y);
                if (segment == segments - 1) {
                    toX = x;
                    toY = y;
                }
                path.cubicTo((float) c1x, (float) c1y, (float) c2x, (float) c2y, (float) toX, (float) toY);
                fromX = toX;
                fromY = toY;
                theta = theta2;
            }
        }

        private static double vectorAngle(double ux, double uy, double vx, double vy) {
            double dot = ux * vx + uy * vy;
            double length = Math.sqrt(ux * ux + uy * uy) * Math.sqrt(vx * vx + vy * vy);
            double value = Math.acos(Math.max(-1, Math.min(1, length == 0 ? 1 : dot / length)));
            return ux * vy - uy * vx < 0 ? -value : value;
        }

        private float number() {
            skipSeparators();
            int start = index;
            if (index < data.length() && (data.charAt(index) == '-' || data.charAt(index) == '+')) index++;
            boolean dot = false;
            boolean digits = false;
            while (index < data.length()) {
                char c = data.charAt(index);
                if (c >= '0' && c <= '9') {
                    digits = true;
                    index++;
                } else if (c == '.' && !dot) {
                    dot = true;
                    index++;
                } else if ((c == 'e' || c == 'E') && digits) {
                    int next = index + 1;
                    if (next < data.length() && (data.charAt(next) == '-' || data.charAt(next) == '+')) next++;
                    if (next < data.length() && Character.isDigit(data.charAt(next))) {
                        index = next;
                        while (index < data.length() && Character.isDigit(data.charAt(index))) index++;
                    }
                    break;
                } else {
                    break;
                }
            }
            if (!digits) throw new IllegalArgumentException("Number expected at " + start);
            return Float.parseFloat(data.substring(start, index));
        }

        private boolean flag() {
            skipSeparators();
            char c = data.charAt(index);
            if (c != '0' && c != '1') throw new IllegalArgumentException("Arc flag expected at " + index);
            index++;
            return c == '1';
        }

        private void skipSeparators() {
            while (index < data.length() && (Character.isWhitespace(data.charAt(index)) || data.charAt(index) == ',')) {
                index++;
            }
        }

        private static boolean isCommand(char c) {
            return "MmLlHhVvCcSsQqTtAaZz".indexOf(c) >= 0;
        }
    }

    // ------------------------------------------------------------------ icon set (settings lab js/core.js, data/schema.js)

    private static final Map<String, String> ICONS = new HashMap<>();
    private static final Map<String, Boolean> MIRRORED = new HashMap<>();

    static {
        ICONS.put("search", "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14Zm9 16-4.35-4.35");
        ICONS.put("close", "M6 6l12 12M18 6 6 18");
        ICONS.put("right", "m9 6 6 6-6 6");
        ICONS.put("left", "m15 6-6 6 6 6");
        ICONS.put("down", "m6 9 6 6 6-6");
        ICONS.put("up", "m6 15 6-6 6 6");
        ICONS.put("arrowLeft", "M19 12H5m6-6-6 6 6 6");
        ICONS.put("reset", "M4 12a8 8 0 1 0 2.4-5.7M4 4v4h4");
        ICONS.put("check", "m5 12.5 4.5 4.5L19 7.5");
        ICONS.put("eye", "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12ZM12 9.2a2.8 2.8 0 1 0 0 5.6 2.8 2.8 0 0 0 0-5.6Z");
        ICONS.put("eyeOff", "M3 3l18 18M10.6 5.6c.5-.1.9-.1 1.4-.1 6 0 9.5 6.5 9.5 6.5a15.6 15.6 0 0 1-2.9 3.7M6.3 6.6A15.4 15.4 0 0 0 2.5 12S6 18.5 12 18.5a9 9 0 0 0 4.4-1.1M10 10.1a2.8 2.8 0 0 0 3.9 3.9");
        ICONS.put("info", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Zm0 5v.01M11 11.5h1v5h1");
        ICONS.put("warn", "M12 9v4m0 3.5v.01M10.3 3.9 1.9 18a2 2 0 0 0 1.7 3h16.8a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0Z");
        ICONS.put("sun", "M12 3v1.5M12 19.5V21M4.6 4.6l1.1 1.1M18.3 18.3l1.1 1.1M3 12h1.5M19.5 12H21M4.6 19.4l1.1-1.1M18.3 5.7l1.1-1.1M12 7.5a4.5 4.5 0 1 0 0 9 4.5 4.5 0 0 0 0-9Z");
        ICONS.put("moon", "M20.5 13.2A8.5 8.5 0 1 1 10.8 3.5a6.6 6.6 0 0 0 9.7 9.7Z");
        ICONS.put("alignLeft", "M4 6h16M4 10h10M4 14h16M4 18h10");
        ICONS.put("alignCenter", "M4 6h16M7 10h10M4 14h16M7 18h10");
        ICONS.put("alignRight", "M4 6h16M10 10h10M4 14h16M10 18h10");
        ICONS.put("plus", "M12 5v14M5 12h14");
        ICONS.put("minus", "M5 12h14");
        ICONS.put("trash", "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3");
        ICONS.put("external", "M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5");
        ICONS.put("copy", "M9 9h10v10H9zM5 15V5h10");
        ICONS.put("landscape", "M3.5 7h17v10h-17z");
        ICONS.put("portrait", "M8 3.5h8v17H8z");
        ICONS.put("square", "M5.5 5.5h13v13h-13z");
        ICONS.put("grip", "M5 9.5h14M5 14.5h14");
        ICONS.put("karaoke", "M12 14a4 4 0 0 0 4-4V5a4 4 0 1 0-8 0v5a4 4 0 0 0 4 4Zm-7-4a7 7 0 0 0 14 0M12 17v4M9 21h6");
        ICONS.put("synced", "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20Zm0-15v5l3 2");
        ICONS.put("plain", "M5 6h14M5 12h14M5 18h9");
        ICONS.put("translate", "M4 5h8M8 3v2M6 5c0 4 2 7 6 9M11 5c-.4 3.4-2.2 6.2-5.5 8M14 21l3.5-9L21 21M15.5 18h4");
        ICONS.put("pronunciation", "M11 5 6 9H3v6h3l5 4V5ZM15.5 8.5a5 5 0 0 1 0 7M18.5 5.5a9 9 0 0 1 0 13");
        ICONS.put("menu.general", "M4 7h10M18 7h2M4 17h2M10 17h10M14 4v6M6 14v6");
        ICONS.put("menu.current_track", "M9 18V5.5l11-2V16M6.5 20.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5ZM17.5 18.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5Z");
        ICONS.put("menu.providers", "M4 6h12M4 11h8M4 16h5M14.7 19.8a2.3 2.3 0 1 0 0-4.6 2.3 2.3 0 0 0 0 4.6ZM17 17.5V9.5c.6 1.8 2 2.6 3.5 2.8");
        ICONS.put("menu.ai", "M4 5h8M8 3v2M6 5c0 4 2 7 6 9M11 5c-.4 3.4-2.2 6.2-5.5 8M14 21l3.5-9L21 21M15.5 18h4");
        ICONS.put("menu.appearance", "M12 3a9 9 0 0 0 0 18h1.4a2.1 2.1 0 0 0 0-4.2h-1a1.7 1.7 0 0 1 0-3.4H15a6 6 0 0 0 0-12h-3ZM7.5 9h.01M9.5 6h.01M15 6.5h.01M17 10h.01");
        ICONS.put("menu.lyrics", "M12 14a4 4 0 0 0 4-4V6a4 4 0 1 0-8 0v4a4 4 0 0 0 4 4Zm-7-4a7 7 0 0 0 14 0M12 17v4M9 21h6");
        ICONS.put("menu.player", "M5.5 4h13A1.5 1.5 0 0 1 20 5.5v13a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 18.5v-13A1.5 1.5 0 0 1 5.5 4ZM10 8.7v6.6l5.2-3.3-5.2-3.3Z");
        ICONS.put("menu.vinyl", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Zm0 6.6a2.4 2.4 0 1 0 0 4.8 2.4 2.4 0 0 0 0-4.8ZM6.6 12A5.4 5.4 0 0 1 12 6.6");
        ICONS.put("menu.system", "M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6ZM12 2.8l8 4.6v9.2l-8 4.6-8-4.6V7.4l8-4.6Z");
        ICONS.put("arm.s", "M18 4c1.5 4 .5 8-3 11l-4 4");
        ICONS.put("arm.straight", "M18 4 9 18");
        ICONS.put("arm.j", "M18 4v9c0 3-2 5-5 6");
        ICONS.put("arm.linear", "M4 6h16M12 6v10");
        MIRRORED.put("right", Boolean.TRUE);
        MIRRORED.put("left", Boolean.TRUE);
        MIRRORED.put("arrowLeft", Boolean.TRUE);
    }

    static String iconPath(String name) {
        String path = ICONS.get(name);
        return path == null ? name : path;
    }
}

