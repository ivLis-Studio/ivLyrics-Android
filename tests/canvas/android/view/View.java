package android.view;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import java.util.ArrayList;
import java.util.List;

/** One attached view on a display whose frames and main-thread queue the test steps by hand. */
public class View {
    public static final int VISIBLE = 0, INVISIBLE = 4, GONE = 8, NO_ID = -1;
    public static final int IMPORTANT_FOR_ACCESSIBILITY_YES = 1;
    public static final int LAYOUT_DIRECTION_LTR = 0, LAYOUT_DIRECTION_RTL = 1;
    private final Context context;
    private final List<Object[]> queue = new ArrayList<>();
    private int width, height, paddingLeft, paddingTop, paddingRight, paddingBottom, layoutDirection;
    private boolean dirty = true, dirtyNextFrame;
    private long drawingTime;
    public long draws;
    public boolean announced;

    public View(Context context) { this.context = context; }
    public View(Context context, android.util.AttributeSet attributes) { this(context); }
    public Context getContext() { return context; }
    public Resources getResources() { return context.getResources(); }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public void setPadding(int left, int top, int right, int bottom) { paddingLeft = left; paddingTop = top; paddingRight = right; paddingBottom = bottom; dirty = true; }
    public int getPaddingLeft() { return paddingLeft; }
    public int getPaddingTop() { return paddingTop; }
    public int getPaddingRight() { return paddingRight; }
    public int getPaddingBottom() { return paddingBottom; }
    public void setLayoutDirection(int value) { layoutDirection = value; dirty = true; }
    public int getLayoutDirection() { return layoutDirection; }
    public ViewParent getParent() { return null; }
    public long getDrawingTime() { return drawingTime; }
    public void getLocationOnScreen(int[] location) { location[0] = location[1] = 0; }
    public void invalidate() { dirty = true; }
    public void postInvalidateOnAnimation() { dirtyNextFrame = true; }
    public void postInvalidateDelayed(long delay) { postDelayed(this::invalidate, delay); }
    public void requestLayout() { dirty = true; }
    public boolean post(Runnable action) { return postDelayed(action, 0L); }
    public boolean postDelayed(Runnable action, long delay) { queue.add(new Object[]{action, android.os.SystemClock.now + delay}); return true; }
    public boolean removeCallbacks(Runnable action) { queue.removeIf(entry -> entry[0] == action); return true; }
    public void setImportantForAccessibility(int mode) { }
    public void setWillNotDraw(boolean value) { }
    public void setClickable(boolean value) { }
    public void setFocusable(boolean value) { }
    public void setFocusableInTouchMode(boolean value) { }
    public void setDefaultFocusHighlightEnabled(boolean value) { }
    public boolean performClick() { return true; }
    public boolean onTouchEvent(MotionEvent event) { return true; }
    public boolean onKeyDown(int code, KeyEvent event) { return false; }
    public boolean dispatchHoverEvent(MotionEvent event) { return false; }
    public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider() { return null; }
    public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) { }
    protected void onAttachedToWindow() { }
    protected void onDetachedFromWindow() { }
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) { }
    protected void onMeasure(int widthSpec, int heightSpec) { }
    protected void onDraw(Canvas canvas) { }

    public void attach() { onAttachedToWindow(); }
    public void size(int nextWidth, int nextHeight) {
        int oldWidth = width, oldHeight = height;
        width = nextWidth;
        height = nextHeight;
        dirty = true;
        onSizeChanged(nextWidth, nextHeight, oldWidth, oldHeight);
    }
    /** Runs what the main thread owes by now, in order. */
    public void runQueue() {
        while (true) {
            Object[] next = null;
            for (Object[] entry : queue) {
                if ((Long) entry[1] <= android.os.SystemClock.now && (next == null || (Long) entry[1] < (Long) next[1])) next = entry;
            }
            if (next == null) return;
            queue.remove(next);
            ((Runnable) next[0]).run();
        }
    }
    /** One display frame: whether the view had anything to draw. */
    public boolean frame(Canvas canvas, long time) {
        dirty |= dirtyNextFrame;
        dirtyNextFrame = false;
        if (!dirty) return false;
        dirty = false;
        drawingTime = time;
        draws++;
        onDraw(canvas);
        return true;
    }
    /** An invalidation asked for since the last frame. */
    public boolean wantsFrame() { return dirty || dirtyNextFrame; }
}
