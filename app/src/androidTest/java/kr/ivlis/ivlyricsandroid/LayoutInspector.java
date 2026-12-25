package kr.ivlis.ivlyricsandroid;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.icu.text.BreakIterator;
import android.os.Build;
import android.text.Layout;
import android.text.Spanned;
import android.text.style.CharacterStyle;
import android.text.style.ForegroundColorSpan;
import android.text.style.MetricAffectingSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.AbsListView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Lists what a listener could not read, touch or make sense of on a screen that is laid out. */
@android.annotation.TargetApi(30)
final class LayoutInspector {
    /** What a screen reader has a word for. */
    private static final List<String> ROLES = Arrays.asList(Button.class.getName(), ImageButton.class.getName(), Switch.class.getName(),
            CheckBox.class.getName(), RadioButton.class.getName(), SeekBar.class.getName(), EditText.class.getName());
    final List<String> problems = new ArrayList<>();
    /** Texts that are kept to one line on purpose. */
    final Set<View> oneLine = new HashSet<>();
    int texts;
    int controls;
    private final float density;
    private final Locale locale;
    /** Whether so few words fit in a line that long ones may take a hyphen. */
    private final boolean hyphens;

    LayoutInspector(SettingsUiHarnessActivity activity, String language) {
        android.content.res.Configuration window = activity.getResources().getConfiguration();
        density = activity.getResources().getDisplayMetrics().density;
        locale = Locale.forLanguageTag(language);
        hyphens = Math.min(window.screenWidthDp, window.screenHeightDp) < 340f * window.fontScale;
    }

    void inspect(String where, View root) {
        for (View view : UiDriver.shown(root)) {
            place(where, view);
            if (view instanceof TextView) text(where, (TextView) view);
            boolean control = view.isClickable() || view.isFocusable() && !(view instanceof ViewGroup) || view instanceof EditText;
            // A list is where its rows stand, and text that can be copied is still text.
            boolean copied = view instanceof TextView && !(view instanceof EditText) && ((TextView) view).isTextSelectable();
            if (control && !copied && !(view instanceof AbsListView)) control(where, view);
        }
    }

    /** Touches and drawing end at the edge of a parent. */
    private void place(String where, View view) {
        if (!(view.getParent() instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) view.getParent();
        if (view.getWidth() == 0 && view.getHeight() == 0) return;
        if (!(parent instanceof HorizontalScrollView) && (view.getLeft() < 0 || view.getRight() > parent.getWidth())) {
            problem(where, view, "sticks out sideways: " + view.getLeft() + ".." + view.getRight() + " of " + parent.getWidth());
        }
        if (!(parent instanceof ScrollView) && !(parent instanceof AbsListView)
                && (view.getTop() < 0 || view.getBottom() > parent.getHeight())) {
            problem(where, view, "sticks out: " + view.getTop() + ".." + view.getBottom() + " of " + parent.getHeight());
        }
    }

    private void text(String where, TextView view) {
        Layout layout = view.getLayout();
        CharSequence text = view.getText();
        if (text.length() == 0 || view instanceof EditText) return;
        texts++;
        if (layout == null) {
            problem(where, view, "has no layout");
            return;
        }
        int room = view.getHeight() - view.getCompoundPaddingTop() - view.getCompoundPaddingBottom();
        if (layout.getHeight() > room + 1) problem(where, view, "is cut below: " + layout.getHeight() + " in " + room);
        if (oneLine.contains(view)) return;
        int width = view.getWidth() - view.getCompoundPaddingLeft() - view.getCompoundPaddingRight();
        for (int line = 0; line < layout.getLineCount(); line++) {
            if (layout.getEllipsisCount(line) > 0) problem(where, view, "ends in an ellipsis");
            // A line may be a little wider than it was planned: letters join, and a hyphen may follow.
            if (layout.getLineMax(line) > width + 3f * density) problem(where, view, "line " + line + " is " + layout.getLineMax(line) + " wide in " + width);
        }
        if (text instanceof Spanned) {
            BreakIterator letters = BreakIterator.getCharacterInstance(locale);
            letters.setText(text.toString());
            for (CharacterStyle span : ((Spanned) text).getSpans(0, text.length(), CharacterStyle.class)) {
                for (int edge : new int[]{((Spanned) text).getSpanStart(span), ((Spanned) text).getSpanEnd(span)}) {
                    if (edge <= 0 || edge >= text.length()) continue;
                    if (!letters.isBoundary(edge)) problem(where, view, "marks part of a letter after " + text.subSequence(0, edge));
                    if (span instanceof MetricAffectingSpan && joins(Character.codePointBefore(text, edge)) && joins(Character.codePointAt(text, edge))) {
                        problem(where, view, "takes joined letters apart after " + text.subSequence(0, edge));
                    }
                }
            }
        }
        BreakIterator breaks = BreakIterator.getLineInstance(locale);
        breaks.setText(text.toString());
        for (int line = 0; line < layout.getLineCount() - 1; line++) {
            int end = layout.getLineEnd(line);
            if (end <= 0 || end >= text.length()) continue;
            int before = Character.codePointBefore(text, end), after = Character.codePointAt(text, end);
            boolean torn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && hangul(before) && hangul(after)
                    || !breaks.isBoundary(end) && !(hyphens && Character.isUnicodeIdentifierPart(before) && !hangul(before));
            if (torn) problem(where, view, "tears a word: " + text.subSequence(layout.getLineStart(line), end) + "|"
                    + text.subSequence(end, layout.getLineEnd(line + 1)));
        }
    }

    private static boolean joins(int letter) {
        Character.UnicodeScript script = Character.UnicodeScript.of(letter);
        return script == Character.UnicodeScript.ARABIC || script == Character.UnicodeScript.DEVANAGARI || script == Character.UnicodeScript.BENGALI;
    }

    private static boolean hangul(int letter) {
        return Character.UnicodeScript.of(letter) == Character.UnicodeScript.HANGUL;
    }

    private void control(String where, View view) {
        controls++;
        if (view.isEnabled() && (view.isClickable() || view instanceof EditText)
                && (view.getWidth() < Math.round(48 * density) || view.getHeight() < Math.round(48 * density))) {
            problem(where, view, "is " + Math.round(view.getWidth() / density) + "x" + Math.round(view.getHeight() / density) + "dp to touch");
        }
        if (!named(view)) problem(where, view, "has no name for a screen reader");
        String role = String.valueOf(view.createAccessibilityNodeInfo().getClassName());
        if (!ROLES.contains(role)) problem(where, view, "is read out as " + role);
    }

    private static boolean named(View view) {
        AccessibilityNodeInfo node = view.createAccessibilityNodeInfo();
        if (says(node.getContentDescription()) || says(node.getHintText())) return true;
        if (view instanceof EditText) return UiDriver.find(view.getRootView(), label -> label.getLabelFor() == view.getId()) != null;
        if (says(node.getText())) return true;
        if (view instanceof ViewGroup) {
            for (View inside : UiDriver.shown(view)) {
                if (inside != view && !inside.isClickable() && says(UiDriver.label(inside))) return true;
            }
        }
        return false;
    }

    private static boolean says(CharSequence text) { return text != null && !text.toString().trim().isEmpty(); }

    /** Compares each text that can be used with what is drawn behind it. */
    void contrast(String where, ViewGroup root, int background) {
        Bitmap picture = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        picture.eraseColor(background);
        root.draw(new Canvas(picture));
        for (View view : UiDriver.shown(root)) {
            if (!(view instanceof TextView) || !view.isEnabled()) continue;
            TextView text = (TextView) view;
            boolean hint = text.length() == 0 && says(text.getHint());
            if (text.getLayout() == null || text.length() == 0 && !hint) continue;
            Rect box = visible(view, root);
            if (box.isEmpty()) continue;
            int behind = mostFrequent(picture, box);
            float alpha = 1f;
            for (View each = view; each != root && each.getParent() instanceof View; each = (View) each.getParent()) alpha *= each.getAlpha();
            // What is dimmed cannot be used now.
            if (alpha < 0.5f) continue;
            boolean large = text.getTextSize() >= 24f * density
                    || text.getTextSize() >= 18.6f * density && text.getTypeface() != null && text.getTypeface().getWeight() >= 700;
            List<Integer> colors = new ArrayList<>();
            colors.add(hint ? text.getCurrentHintTextColor() : text.getCurrentTextColor());
            if (text.getText() instanceof Spanned) {
                for (ForegroundColorSpan span : ((Spanned) text.getText()).getSpans(0, text.length(), ForegroundColorSpan.class)) colors.add(span.getForegroundColor());
            }
            for (int color : colors) {
                double ratio = ratio(over(color, alpha, behind), behind);
                if (ratio < (large ? 3.0 : 4.5)) {
                    problem(where, view, String.format(Locale.ROOT, "has a contrast of %.2f (#%08X on #%08X)", ratio, color, behind));
                }
            }
        }
        picture.recycle();
    }

    /** The part of a view that is drawn, in the coordinates of the picture. What is scrolled away is not. */
    private static Rect visible(View view, View root) {
        Rect box = new Rect(0, 0, view.getWidth(), view.getHeight());
        for (View each = view; each != root; each = (View) each.getParent()) {
            View parent = (View) each.getParent();
            box.offset(each.getLeft() - parent.getScrollX(), each.getTop() - parent.getScrollY());
            if (!box.intersect(0, 0, parent.getWidth(), parent.getHeight())) return new Rect();
        }
        return box;
    }

    private static int mostFrequent(Bitmap picture, Rect box) {
        int[] row = new int[box.width()];
        Map<Integer, Integer> counts = new HashMap<>();
        for (int y = box.top; y < box.bottom; y += 2) {
            picture.getPixels(row, 0, row.length, box.left, y, row.length, 1);
            for (int x = 0; x < row.length; x += 2) counts.merge(row[x], 1, Integer::sum);
        }
        int best = 0, most = -1;
        for (Map.Entry<Integer, Integer> each : counts.entrySet()) {
            if (each.getValue() > most) {
                most = each.getValue();
                best = each.getKey();
            }
        }
        return best;
    }

    private static int over(int color, float alpha, int behind) {
        float share = Color.alpha(color) / 255f * alpha;
        return Color.rgb(Math.round(Color.red(color) * share + Color.red(behind) * (1 - share)),
                Math.round(Color.green(color) * share + Color.green(behind) * (1 - share)),
                Math.round(Color.blue(color) * share + Color.blue(behind) * (1 - share)));
    }

    private static double ratio(int one, int other) {
        double a = Color.luminance(one), b = Color.luminance(other);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private void problem(String where, View view, String what) {
        String label = UiDriver.label(view).replace('\n', ' ');
        if (label.isEmpty() && view instanceof ViewGroup) {
            for (View inside : UiDriver.shown(view)) if (label.isEmpty()) label = UiDriver.label(inside).replace('\n', ' ');
        }
        String type = view.getClass().getName().replaceAll(".*[.]", "");
        problems.add(where + ": " + type + " \"" + (label.length() > 70 ? label.substring(0, 70) + "…" : label) + "\" " + what);
    }
}
