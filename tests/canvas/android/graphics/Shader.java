package android.graphics;

public class Shader {
    public enum TileMode { CLAMP, REPEAT, MIRROR, DECAL }
    public static long created;
    protected String description = "";
    private final Matrix matrix = new Matrix();
    protected Shader() { created++; }
    public void setLocalMatrix(Matrix value) { matrix.set(value); }
    void describe(StringBuilder out) { out.append(description); matrix.describe(out); }
    static String bits(float... values) {
        StringBuilder out = new StringBuilder();
        for (float value : values) out.append(Float.floatToIntBits(value)).append(',');
        return out.toString();
    }
}
