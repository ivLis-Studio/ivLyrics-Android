package android.view;

public class VelocityTracker {
    private MotionEvent first, last;
    private float velocity;
    public static VelocityTracker obtain() { return new VelocityTracker(); }
    public void addMovement(MotionEvent event) { if (first == null || last != null && event.time - first.time > 100L) first = last == null ? event : last; last = event; }
    public void computeCurrentVelocity(int units, float maximum) {
        velocity = last == null || last.time == first.time ? 0f
                : Math.max(-maximum, Math.min(maximum, (last.getY() - first.getY()) * units / (last.time - first.time)));
    }
    public float getYVelocity() { return velocity; }
    public void recycle() { }
}
