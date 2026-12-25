package kr.ivlis.ivlyricsandroid;

import android.annotation.SuppressLint;
import android.graphics.Rect;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

/**
 * Moves the rows of a list to a new place by their handles, one at a time. The other rows make room while a
 * row is dragged, the page scrolls when the finger nears an edge, and the list only changes once the row has
 * come to rest.
 */
@SuppressLint("ClickableViewAccessibility")
final class SettingsReorder {
    interface Listener {
        void onMove(int from, int to);
    }

    private final ViewGroup list;
    private final SettingsKit kit;
    private final Listener listener;
    private final Runnable edgeScroll = this::scrollAtEdge;
    private final List<Runnable> waiting = new ArrayList<>();
    /** The row on its way, until it has come to rest. */
    private View row;
    private View handle;
    private ScrollView page;
    private boolean held;
    private float fingerY;
    private float grabY;
    private int grabTop;
    private int startScroll;
    private int from;
    private int to;

    SettingsReorder(ViewGroup list, SettingsKit kit, Listener listener) {
        this.list = list;
        this.kit = kit;
        this.listener = listener;
    }

    void attach(View row, View handle) {
        handle.setOnTouchListener((view, event) -> onTouch(row, view, event));
    }

    /** Runs an action that changes the list, but only after a row on its way has come to rest. */
    void whenAtRest(Runnable action) {
        if (row == null) action.run();
        else waiting.add(action);
    }

    /** Puts a row on its way back, because its list is about to change. */
    void cancel() {
        if (row == null) return;
        settle();
        // What waited for the row still happens, after the change that is under way.
        for (Runnable action : waiting) list.post(action);
        waiting.clear();
    }

    private boolean onTouch(View touched, View handle, MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (row != null || touched.getParent() != list || list.getChildCount() < 2) return false;
            grab(touched, handle, event.getRawY());
            return true;
        }
        if (!held || touched != row) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                fingerY = event.getRawY();
                follow();
                row.removeCallbacks(edgeScroll);
                scrollAtEdge();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                drop(event.getActionMasked() == MotionEvent.ACTION_UP);
                break;
            default:
                break;
        }
        return true;
    }

    private void grab(View touched, View handle, float y) {
        row = touched;
        this.handle = handle;
        held = true;
        fingerY = grabY = y;
        grabTop = row.getTop();
        from = to = list.indexOfChild(row);
        page = scrollParent();
        startScroll = page == null ? 0 : page.getScrollY();
        list.requestDisallowInterceptTouchEvent(true);
        handle.setPressed(true);
        handle.performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? HapticFeedbackConstants.GESTURE_START : HapticFeedbackConstants.LONG_PRESS);
        row.setBackground(kit.rect(kit.p.surface2, 12f));
        // It may still be fading in from the other list.
        row.animate().cancel();
        row.setAlpha(1f);
        row.animate().translationZ(kit.dp(6)).setDuration(SettingsMotion.STATE_MS).start();
    }

    private void follow() {
        // Rows above may still be moving into their place; this one stays under the finger.
        float shift = fingerY - grabY + (page == null ? 0 : page.getScrollY() - startScroll) + grabTop - row.getTop();
        // The row stays inside its list.
        View first = list.getChildAt(0);
        View last = list.getChildAt(list.getChildCount() - 1);
        shift = Math.max(first.getTop() - row.getTop(), Math.min(last.getBottom() - row.getBottom(), shift));
        row.setTranslationY(shift);
        // Another row makes room once half of it is covered. At the ends of the list the row cannot go further.
        float top = row.getTop() + shift;
        float bottom = row.getBottom() + shift;
        int next = from;
        for (int index = 0; index < list.getChildCount(); index++) {
            View other = list.getChildAt(index);
            float middle = (other.getTop() + other.getBottom()) / 2f;
            if (index < from && top < middle) {
                next = index;
                break;
            }
            if (index > from && bottom > middle) next = index;
        }
        if (next == to) return;
        to = next;
        row.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        int step = step();
        for (int index = 0; index < list.getChildCount(); index++) {
            if (index == from) continue;
            float place = index > from && index <= to ? -step : index < from && index >= to ? step : 0f;
            list.getChildAt(index).animate().translationY(place).setDuration(SettingsMotion.STATE_MS)
                    .setInterpolator(SettingsMotion.EMPHASIZED).setUpdateListener(animation -> list.invalidate()).start();
        }
    }

    /** How far the others move: this row's height and the gap beside it. */
    private int step() {
        View neighbour = list.getChildAt(from > 0 ? from - 1 : 1);
        int gap = from > 0 ? row.getTop() - neighbour.getBottom() : neighbour.getTop() - row.getBottom();
        return row.getHeight() + gap;
    }

    private void drop(boolean keep) {
        letGo();
        int target = keep ? to : from;
        float place = 0f;
        if (target > from) place = list.getChildAt(target).getBottom() - row.getBottom();
        else if (target < from) place = list.getChildAt(target).getTop() - row.getTop();
        if (!keep) {
            for (int index = 0; index < list.getChildCount(); index++) {
                if (index != from) list.getChildAt(index).animate().translationY(0f).setDuration(SettingsMotion.STATE_MS).start();
            }
        }
        row.animate().translationY(place).translationZ(0f).setDuration(SettingsMotion.enabled(row) ? SettingsMotion.STATE_MS : 0L)
                .setInterpolator(SettingsMotion.EMPHASIZED).setUpdateListener(animation -> list.invalidate())
                .withEndAction(() -> rest(target)).start();
    }

    private void rest(int target) {
        View moved = row;
        settle();
        if (target != from) {
            // The rows already stand where they belong: make it so without another movement.
            ViewGroup.LayoutParams params = moved.getLayoutParams();
            list.removeViewAt(from);
            list.addView(moved, target, params);
            listener.onMove(from, target);
        }
        List<Runnable> actions = new ArrayList<>(waiting);
        waiting.clear();
        for (Runnable action : actions) action.run();
    }

    /** Every row stands in its place again, as if nothing had been dragged. */
    private void settle() {
        letGo();
        for (int index = 0; index < list.getChildCount(); index++) {
            View child = list.getChildAt(index);
            child.animate().cancel();
            child.animate().setUpdateListener(null);
            child.setTranslationY(0f);
            child.setAlpha(1f);
        }
        row.setTranslationZ(0f);
        row.setBackground(null);
        row = null;
    }

    private void letGo() {
        if (!held) return;
        held = false;
        handle.setPressed(false);
        row.removeCallbacks(edgeScroll);
    }

    private ScrollView scrollParent() {
        for (ViewParent parent = list.getParent(); parent instanceof View; parent = parent.getParent()) {
            if (parent instanceof ScrollView) return (ScrollView) parent;
        }
        return null;
    }

    private void scrollAtEdge() {
        if (!held || page == null) return;
        Rect visible = new Rect();
        if (!page.getGlobalVisibleRect(visible)) return;
        int[] origin = new int[2];
        page.getLocationOnScreen(origin);
        float y = fingerY - origin[1];
        int edge = kit.dp(72);
        float speed = y < edge ? (y - edge) / edge : y > page.getHeight() - edge ? (y - page.getHeight() + edge) / edge : 0f;
        if (speed == 0f) return;
        int before = page.getScrollY();
        page.scrollBy(0, Math.round(Math.max(-1f, Math.min(1f, speed)) * kit.dp(9)));
        if (page.getScrollY() == before) return;
        follow();
        row.postOnAnimation(edgeScroll);
    }
}
