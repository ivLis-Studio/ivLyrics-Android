package kr.ivlis.ivlyricsandroid;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Bars where paragraphs will be. They breathe slowly while they are on screen, unless motion is off. */
final class SkeletonText extends View {
    /** Widths of the lines as a share of the page; 0 starts a new paragraph. */
    private static final float[] LINES = {0.46f, 0f, 1f, 0.94f, 0.98f, 0.62f, 0f, 0f, 0.38f, 0f, 0.97f, 1f, 0.9f, 0.96f, 0.4f};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float line;
    private final float gap;
    private ValueAnimator pulse;

    SkeletonText(Context context, SettingsKit kit) {
        super(context);
        paint.setColor(kit.p.surface3);
        line = kit.dp(12);
        gap = kit.dp(13);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        float height = 0f;
        for (float width : LINES) height += width == 0f ? gap : line + gap;
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), resolveSize(Math.round(height), heightSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float y = 0f;
        for (float share : LINES) {
            if (share == 0f) {
                y += gap;
                continue;
            }
            float width = getWidth() * share;
            float left = rtl ? getWidth() - width : 0f;
            canvas.drawRoundRect(left, y, left + width, y + line, line / 2f, line / 2f, paint);
            y += line + gap;
        }
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (!visible || !MotionPreferences.animationsEnabled(getContext())) {
            if (pulse != null) pulse.cancel();
            pulse = null;
            setAlpha(1f);
            return;
        }
        if (pulse != null) return;
        pulse = ValueAnimator.ofFloat(1f, 0.45f);
        pulse.setDuration(900L);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.addUpdateListener(animation -> setAlpha((float) animation.getAnimatedValue()));
        pulse.start();
    }

    @Override public boolean hasOverlappingRendering() {
        return false;
    }
}
