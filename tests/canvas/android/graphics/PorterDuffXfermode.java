package android.graphics;

public class PorterDuffXfermode extends Xfermode {
    private final PorterDuff.Mode mode;
    public PorterDuffXfermode(PorterDuff.Mode mode) { this.mode = mode; }
    @Override public String toString() { return mode.name(); }
}
