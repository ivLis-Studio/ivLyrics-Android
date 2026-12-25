package android.util;

public class Log {
    public static final int DEBUG = 3;
    public static boolean isLoggable(String tag, int level) { return false; }
    public static int d(String tag, String message) { return 0; }
    public static int i(String tag, String message) { return 0; }
    public static int w(String tag, String message) { return 0; }
    public static int w(String tag, String message, Throwable error) { return 0; }
}
