package android.os;

public class SystemClock {
    public static long now = 100_000L;
    public static long uptimeMillis() { return now; }
    public static long elapsedRealtime() { return now; }
}
