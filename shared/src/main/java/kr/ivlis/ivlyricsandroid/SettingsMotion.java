package kr.ivlis.ivlyricsandroid;

import android.animation.TimeInterpolator;
import android.transition.ChangeBounds;
import android.transition.Fade;
import android.transition.TransitionManager;
import android.transition.TransitionSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

/**
 * Durations and curves of the settings screen. With system animations off every helper goes straight to
 * the end state.
 */
final class SettingsMotion {
    static final long STATE_MS = 180L;
    static final long EXPAND_MS = 260L;
    static final long PAGE_MS = 300L;
    private static final long PAGE_FADE_MS = 110L;
    static final long SHEET_IN_MS = 340L;
    static final long SHEET_OUT_MS = 200L;
    /** Starts fast and settles slowly: things that arrive or move. */
    static final TimeInterpolator EMPHASIZED = new PathInterpolator(0.2f, 0f, 0f, 1f);
    /** Speeds up on the way out: things that leave the screen. */
    static final TimeInterpolator LEAVE = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);

    private SettingsMotion() {}

    static boolean enabled(View view) {
        return view != null && view.isLaidOut() && view.isShown() && MotionPreferences.animationsEnabled(view.getContext());
    }

    /** Animates the next layout below {@code scene}: rows fade in or out while the others move to their new place. */
    static void layoutChange(ViewGroup scene) {
        if (!enabled(scene)) return;
        TransitionSet change = new TransitionSet();
        change.setOrdering(TransitionSet.ORDERING_TOGETHER);
        change.addTransition(new Fade(Fade.OUT).setDuration(90L));
        change.addTransition(new ChangeBounds().setDuration(EXPAND_MS).setInterpolator(EMPHASIZED));
        change.addTransition(new Fade(Fade.IN).setDuration(170L).setStartDelay(70L));
        TransitionManager.beginDelayedTransition(scene, change);
    }
    /**
     * Swaps two pages that share one place. The new page slides in the short way, forward into a menu and
     * backward out of it, over the old one, which stands still and is gone as soon as it is covered. Only
     * the new page needs a layer.
     */
    static void swapPages(View outgoing, View incoming, boolean forward, int background) {
        settle(outgoing);
        settle(incoming);
        incoming.setVisibility(View.VISIBLE);
        if (outgoing == null || outgoing == incoming) return;
        if (!enabled(outgoing)) {
            outgoing.setVisibility(View.GONE);
            return;
        }
        incoming.setBackgroundColor(background);
        incoming.setOutlineProvider(null);
        incoming.setTranslationZ(1f);
        slideIn(incoming, forward, () -> outgoing.setVisibility(View.GONE));
    }

    /** Brings in a page whose content has already replaced the old one. */
    static void enterPage(View page, boolean forward) {
        settle(page);
        if (enabled(page)) slideIn(page, forward, null);
    }
    private static void slideIn(View page, boolean forward, Runnable covered) {
        float density = page.getResources().getDisplayMetrics().density;
        boolean rtl = page.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        page.setAlpha(0f);
        page.setTranslationX(48f * density * (forward == rtl ? -1f : 1f));
        // Not withLayer(): that waits here until the page has been drawn into its layer.
        page.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        // Two animations of one view: it is opaque long before it has come to rest.
        page.animate().alpha(1f).setDuration(PAGE_FADE_MS).setStartDelay(0L).setInterpolator(null)
                .withEndAction(covered).start();
        page.animate().translationX(0f).setDuration(PAGE_MS).setInterpolator(EMPHASIZED)
                .withEndAction(() -> settle(page)).start();
    }

    /** Ends a page's running swap at rest, visible or not as it is. */
    static void settle(View page) {
        if (page == null) return;
        page.animate().cancel();
        page.setLayerType(View.LAYER_TYPE_NONE, null);
        page.setBackground(null);
        page.setTranslationZ(0f);
        page.setAlpha(1f);
        page.setTranslationX(0f);
    }
}
