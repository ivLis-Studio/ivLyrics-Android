package kr.ivlis.ivlyricsandroid;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.SeekBar;
import android.widget.Switch;

/** Drawn parts of the settings switches and sliders. The platform widgets keep input, focus and accessibility. */
final class SettingsControls {
    private static final float SWITCH_HEIGHT = 28f;
    private static final float SLIDER_HEIGHT = 40f;
    private static final float SLIDER_THUMB = 4f;

    private SettingsControls() {}

    static void apply(Switch view, SettingsPalette palette) {
        float density = view.getResources().getDisplayMetrics().density;
        // The tint lists of the platform style would recolour the drawables below.
        view.setThumbTintList(null);
        view.setTrackTintList(null);
        view.setThumbDrawable(new SwitchThumb(palette, density));
        view.setTrackDrawable(new SwitchTrack(palette, density));
        // Switch is at least two thumbs wide, so the track is exactly 2:1.
        view.setSwitchMinWidth(Math.round(SWITCH_HEIGHT * 2f * density));
    }

    static void apply(SeekBar view, SettingsPalette palette, float defaultFraction) {
        float density = view.getResources().getDisplayMetrics().density;
        view.setProgressTintList(null);
        view.setProgressBackgroundTintList(null);
        view.setThumbTintList(null);
        view.setProgressDrawable(new SliderTrack(palette, density, defaultFraction));
        view.setThumb(new SliderThumb(palette, density));
        // Thumb and track share one geometry: the thumb stays inside the track's ends.
        view.setThumbOffset(0);
        view.setSplitTrack(false);
        view.setBackground(null);
    }

    static int mix(int from, int to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int alpha = Math.round((from >>> 24) + ((to >>> 24) - (from >>> 24)) * t);
        int red = Math.round((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * t);
        int green = Math.round((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * t);
        int blue = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    /** Eases between view states, but only while its view is on screen. */
    private abstract static class StateDrawable extends Drawable {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final SettingsPalette palette;
        final float density;
        float checked;
        float pressed;
        boolean enabled = true;
        private int alpha = 255;
        private float checkedTarget;
        private float pressedTarget;
        private ValueAnimator animator;

        StateDrawable(SettingsPalette palette, float density) {
            this.palette = palette;
            this.density = density;
        }

        @Override public boolean isStateful() { return true; }

        @Override protected boolean onStateChange(int[] states) {
            boolean nextEnabled = false;
            float nextChecked = 0f;
            float nextPressed = 0f;
            for (int state : states) {
                if (state == android.R.attr.state_enabled) nextEnabled = true;
                else if (state == android.R.attr.state_checked) nextChecked = 1f;
                else if (state == android.R.attr.state_pressed) nextPressed = 1f;
            }
            if (nextEnabled == enabled && nextChecked == checkedTarget && nextPressed == pressedTarget) return false;
            enabled = nextEnabled;
            checkedTarget = nextChecked;
            pressedTarget = nextPressed;
            if (animator != null) animator.cancel();
            animator = null;
            Object owner = getCallback();
            if (!(owner instanceof View) || !SettingsMotion.enabled((View) owner)) {
                checked = nextChecked;
                pressed = nextPressed;
                return true;
            }
            float checkedFrom = checked;
            float pressedFrom = pressed;
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(SettingsMotion.STATE_MS);
            animator.setInterpolator(SettingsMotion.EMPHASIZED);
            animator.addUpdateListener(animation -> {
                float t = (Float) animation.getAnimatedValue();
                checked = checkedFrom + (checkedTarget - checkedFrom) * t;
                pressed = pressedFrom + (pressedTarget - pressedFrom) * t;
                invalidateSelf();
            });
            animator.start();
            return true;
        }

        @Override public void jumpToCurrentState() {
            if (animator != null) animator.cancel();
            animator = null;
            checked = checkedTarget;
            pressed = pressedTarget;
            invalidateSelf();
        }

        /** Disabled controls keep their shape and position and only fade. */
        int shade(int color) {
            int opacity = Math.round((color >>> 24) * (enabled ? 1f : 0.38f) * alpha / 255f);
            return color & 0x00FFFFFF | opacity << 24;
        }

        float dp(float value) { return value * density; }

        @Override public void setAlpha(int value) { alpha = value; invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class SwitchTrack extends StateDrawable {
        private final RectF shape = new RectF();

        SwitchTrack(SettingsPalette palette, float density) { super(palette, density); }

        @Override public void draw(Canvas canvas) {
            shape.set(getBounds());
            paint.setColor(shade(mix(palette.switchOff, palette.accent, checked)));
            canvas.drawRoundRect(shape, shape.height() / 2f, shape.height() / 2f, paint);
        }

        @Override public int getIntrinsicHeight() { return Math.round(dp(SWITCH_HEIGHT)); }
        @Override public int getIntrinsicWidth() { return Math.round(dp(SWITCH_HEIGHT * 2f)); }
    }

    /** Small while off, full size while on, slightly larger under the finger. */
    private static final class SwitchThumb extends StateDrawable {
        SwitchThumb(SettingsPalette palette, float density) { super(palette, density); }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float radius = dp(8f + 3f * checked + (1.5f - 0.5f * checked) * pressed);
            paint.setColor(shade(mix(palette.dark ? 0xFFB4B4BC : 0xFFFFFFFF, palette.accentInk, checked)));
            canvas.drawCircle(bounds.exactCenterX(), bounds.exactCenterY(), radius, paint);
        }

        @Override public int getIntrinsicHeight() { return Math.round(dp(SWITCH_HEIGHT)); }
        @Override public int getIntrinsicWidth() { return Math.round(dp(SWITCH_HEIGHT)); }
    }

    /** A thick track that opens around the thumb. A dot marks the default value when there is one. */
    private static final class SliderTrack extends StateDrawable {
        private final float defaultFraction;
        private final RectF part = new RectF();
        private final Path path = new Path();
        private final float[] radii = new float[8];

        SliderTrack(SettingsPalette palette, float density, float defaultFraction) {
            super(palette, density);
            this.defaultFraction = defaultFraction;
        }

        @Override protected boolean onLevelChange(int level) { return true; }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float thumb = dp(SLIDER_THUMB);
            float gap = dp(5f);
            float half = dp(6f);
            float center = bounds.exactCenterY();
            float travel = bounds.width() - thumb;
            float x = bounds.left + thumb / 2f + travel * getLevel() / 10000f;
            paint.setColor(shade(palette.accent));
            bar(canvas, bounds.left, x - thumb / 2f - gap, center, half, true);
            paint.setColor(shade(palette.surface4));
            bar(canvas, x + thumb / 2f + gap, bounds.right, center, half, false);
            if (defaultFraction >= 0f && defaultFraction <= 1f) {
                float mark = bounds.left + thumb / 2f + travel * defaultFraction;
                if (Math.abs(mark - x) > thumb / 2f + gap + dp(2f)) {
                    paint.setColor(shade(mark < x ? SettingsKit.withAlpha(palette.accentInk, 0xB3) : palette.text3));
                    canvas.drawCircle(mark, center, dp(1.75f), paint);
                }
            }
        }

        private void bar(Canvas canvas, float left, float right, float center, float half, boolean start) {
            if (right - left < dp(1f)) return;
            float outer = Math.min(half, (right - left) / 2f);
            float inner = Math.min(dp(2f), outer);
            for (int corner = 0; corner < 4; corner++) {
                // Corners run top-left, top-right, bottom-right, bottom-left.
                boolean leftCorner = corner == 0 || corner == 3;
                radii[corner * 2] = radii[corner * 2 + 1] = leftCorner == start ? outer : inner;
            }
            part.set(left, center - half, right, center + half);
            path.rewind();
            path.addRoundRect(part, radii, Path.Direction.CW);
            canvas.drawPath(path, paint);
        }

        @Override public int getIntrinsicHeight() { return Math.round(dp(SLIDER_HEIGHT)); }
    }

    private static final class SliderThumb extends StateDrawable {
        private final RectF shape = new RectF();

        SliderThumb(SettingsPalette palette, float density) { super(palette, density); }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float half = dp(12f + 3f * pressed);
            float radius = dp(SLIDER_THUMB) / 2f;
            shape.set(bounds.exactCenterX() - radius, bounds.exactCenterY() - half,
                    bounds.exactCenterX() + radius, bounds.exactCenterY() + half);
            paint.setColor(shade(palette.accent));
            canvas.drawRoundRect(shape, radius, radius, paint);
        }

        @Override public int getIntrinsicHeight() { return Math.round(dp(SLIDER_HEIGHT)); }
        @Override public int getIntrinsicWidth() { return Math.round(dp(SLIDER_THUMB)); }
    }
}
