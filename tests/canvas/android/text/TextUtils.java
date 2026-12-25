package android.text;

public class TextUtils {
    public enum TruncateAt { START, MIDDLE, END, MARQUEE }
    public static String join(CharSequence delimiter, Iterable<?> values) {
        StringBuilder out = new StringBuilder();
        boolean first = true;
        for (Object value : values) { if (!first) out.append(delimiter); out.append(value); first = false; }
        return out.toString();
    }
    public static boolean equals(CharSequence left, CharSequence right) {
        return left == right || (left != null && right != null && left.toString().equals(right.toString()));
    }
}
