package android.widget;

/** A constant deceleration to rest; only its determinism matters here. */
public class OverScroller {
    private long start, duration;
    private int from, to, current;
    private boolean finished = true;
    public OverScroller(android.content.Context context) { }
    public void abortAnimation() { finished = true; current = to; }
    public boolean isFinished() { return finished; }
    public int getCurrY() { return current; }
    public void fling(int x, int y, int velocityX, int velocityY, int minX, int maxX, int minY, int maxY) {
        from = current = y;
        duration = Math.max(1L, Math.abs(velocityY) / 6L);
        to = Math.max(minY, Math.min(maxY, y + velocityY / 5));
        start = android.os.SystemClock.now;
        finished = false;
    }
    public boolean computeScrollOffset() {
        if (finished) return false;
        long elapsed = android.os.SystemClock.now - start;
        if (elapsed >= duration) { current = to; finished = true; return true; }
        float left = 1f - elapsed / (float) duration;
        current = Math.round(to + (from - to) * left * left);
        return true;
    }
}
