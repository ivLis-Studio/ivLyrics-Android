package android.graphics;

/** Built like the platform's: the arguments are copied, and nothing is worked out until it is drawn. */
public class LinearGradient extends Shader {
    private final float x0, y0, x1, y1;
    private final int[] colors;
    private final float[] positions;
    public LinearGradient(float x0, float y0, float x1, float y1, int[] colors, float[] positions, TileMode mode) {
        this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
        this.colors = colors.clone();
        this.positions = positions == null ? null : positions.clone();
    }
    public LinearGradient(float x0, float y0, float x1, float y1, int from, int to, TileMode mode) {
        this(x0, y0, x1, y1, new int[]{from, to}, null, mode);
    }
    @Override void describe(StringBuilder out) {
        out.append("linear ").append(bits(x0, y0, x1, y1));
        for (int color : colors) out.append(Integer.toHexString(color)).append(',');
        if (positions != null) out.append(bits(positions));
        super.describe(out);
    }
}
