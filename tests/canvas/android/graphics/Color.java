package android.graphics;

public class Color {
    public static final int BLACK = 0xFF000000, WHITE = 0xFFFFFFFF, TRANSPARENT = 0;
    public static int alpha(int color) { return color >>> 24; }
    public static int red(int color) { return (color >> 16) & 0xFF; }
    public static int green(int color) { return (color >> 8) & 0xFF; }
    public static int blue(int color) { return color & 0xFF; }
    public static int argb(int alpha, int red, int green, int blue) { return (alpha << 24) | (red << 16) | (green << 8) | blue; }
    public static int rgb(int red, int green, int blue) { return argb(255, red, green, blue); }
    public static int parseColor(String value) {
        if (value.charAt(0) != '#' || (value.length() != 7 && value.length() != 9)) throw new IllegalArgumentException("Unknown color");
        long color = Long.parseLong(value.substring(1), 16);
        return (int) (value.length() == 7 ? color | 0xFF000000L : color);
    }
}
