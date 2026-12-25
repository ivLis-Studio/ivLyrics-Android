package android.view;

public class ViewConfiguration {
    private static final ViewConfiguration INSTANCE = new ViewConfiguration();
    public static ViewConfiguration get(android.content.Context context) { return INSTANCE; }
    public int getScaledTouchSlop() { return 22; }
    public int getScaledMinimumFlingVelocity() { return 137; }
    public int getScaledMaximumFlingVelocity() { return 22000; }
}
