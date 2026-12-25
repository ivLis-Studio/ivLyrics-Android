package android.view;

public class MotionEvent {
    public static final int ACTION_DOWN = 0, ACTION_UP = 1, ACTION_MOVE = 2, ACTION_CANCEL = 3, ACTION_HOVER_EXIT = 10;
    private final int action;
    private final float y;
    final long time = android.os.SystemClock.now;
    public MotionEvent(int action, float y) { this.action = action; this.y = y; }
    public int getActionMasked() { return action; }
    public float getX() { return 400f; }
    public float getY() { return y; }
}
