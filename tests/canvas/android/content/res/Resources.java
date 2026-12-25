package android.content.res;

public class Resources {
    private final android.util.DisplayMetrics metrics = new android.util.DisplayMetrics();
    public Resources() { metrics.density = 2.75f; metrics.scaledDensity = 2.75f; }
    public android.util.DisplayMetrics getDisplayMetrics() { return metrics; }
}
