package kr.ivlis.ivlyricsandroid;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.widget.ImageView;

/** An album cover that fades in over the one it replaces and lets go of that one afterwards. */
final class CoverDrawable extends Drawable {
    private static final long FADE_MS = 240L;
    /** A song's cover often follows its title. The old one stays that long, so that the two fade into each other. */
    static final long WAIT_MS = 600L;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF frame = new RectF();
    private final Runnable redraw = this::invalidateSelf;
    /** Null while a song has no cover: the old one fades out to the placeholder behind this. */
    private final Bitmap cover;
    private Bitmap previous;
    /** What was left of the old cover when this one replaced it. */
    private final float previousOpacity;
    private final long waitUntil;
    private long startedAt;
    private int alpha = 255;

    private CoverDrawable(Bitmap cover, Bitmap previous, float previousOpacity, long waitUntil) {
        this.cover = cover;
        this.previous = previous;
        this.previousOpacity = previousOpacity;
        this.waitUntil = waitUntil;
    }

    /**
     * Shows a cover, or none. A view that is not on screen changes at once, as does one without animations.
     *
     * @param awaited whether the song that has no cover yet may still get one
     */
    static void show(ImageView view, Bitmap cover, boolean awaited) {
        CoverDrawable shown = view.getDrawable() instanceof CoverDrawable ? (CoverDrawable) view.getDrawable() : null;
        if (shown != null && shown.cover == cover) return;
        Bitmap old = shown == null ? null : shown.cover != null ? shown.cover : shown.previous;
        boolean fade = old != cover && view.isShown() && view.isLaidOut()
                && MotionPreferences.animationsEnabled(view.getContext());
        if (fade) {
            view.setImageDrawable(new CoverDrawable(cover, old, shown == null || shown.cover != null ? 1f : shown.previousLeft(),
                    cover == null && awaited ? SystemClock.uptimeMillis() + WAIT_MS : 0L));
        } else {
            view.setImageDrawable(cover == null ? null : new CoverDrawable(cover, cover, 1f, 0L));
        }
    }

    @Override public void draw(Canvas canvas) {
        if (previous == cover) {
            drawFitted(canvas, cover, alpha);
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now < waitUntil) {
            drawFitted(canvas, previous, alpha);
            unscheduleSelf(redraw);
            scheduleSelf(redraw, waitUntil);
            return;
        }
        if (startedAt == 0L) startedAt = now;
        float progress = Math.min(1f, (now - startedAt) / (float) FADE_MS);
        // The old cover stays under a new one, or the page would show through both in the middle of the fade.
        if (previous != null) drawFitted(canvas, previous, Math.round(alpha * (cover == null ? previousLeft() : previousOpacity)));
        if (cover != null) drawFitted(canvas, cover, Math.round(alpha * progress));
        if (progress >= 1f) previous = cover;
        invalidateSelf();
    }

    /** How much of the old cover is still there while it fades out to no cover. */
    private float previousLeft() {
        if (startedAt == 0L) return previousOpacity;
        return previousOpacity * Math.max(0f, 1f - (SystemClock.uptimeMillis() - startedAt) / (float) FADE_MS);
    }

    private void drawFitted(Canvas canvas, Bitmap bitmap, int opacity) {
        if (bitmap == null || bitmap.isRecycled()) return;
        Rect bounds = getBounds();
        float scale = Math.min(bounds.width() / (float) bitmap.getWidth(), bounds.height() / (float) bitmap.getHeight());
        float width = bitmap.getWidth() * scale;
        float height = bitmap.getHeight() * scale;
        frame.set(bounds.exactCenterX() - width / 2f, bounds.exactCenterY() - height / 2f,
                bounds.exactCenterX() + width / 2f, bounds.exactCenterY() + height / 2f);
        paint.setAlpha(opacity);
        canvas.drawBitmap(bitmap, null, frame, paint);
    }

    // No size of its own: the image view gives it the whole frame, and each cover is fitted into that.
    @Override public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    /** What stands in a cover's place while there is none: a quiet surface with a note. */
    static Drawable placeholder(Context context, int color, float radius) {
        Path note = SettingsKit.SvgIcon.parsed(SettingsKit.iconPath("menu.current_track"));
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF area = new RectF();

            @Override public void draw(Canvas canvas) {
                area.set(getBounds());
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(color);
                canvas.drawRoundRect(area, radius, radius, paint);
                float size = Math.min(area.width(), area.height()) * 0.24f;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStrokeWidth(1.4f);
                paint.setColor(0x33FFFFFF);
                canvas.save();
                canvas.translate(area.centerX() - size / 2f, area.centerY() - size / 2f);
                canvas.scale(size / 24f, size / 24f);
                canvas.drawPath(note, paint);
                canvas.restore();
            }

            @Override public void setAlpha(int alpha) { }

            @Override public void setColorFilter(ColorFilter filter) { }

            @Override public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
    }
}
