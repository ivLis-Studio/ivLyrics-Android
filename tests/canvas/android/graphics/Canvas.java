package android.graphics;

/**
 * Writes every call with its exact float bits and the paint's complete state. Without a target it
 * only counts, so a measured frame allocates nothing here.
 */
public class Canvas {
    public StringBuilder target;
    public long calls, layers;
    public float textX;
    private int depth = 1;

    private boolean begin(String name, float... values) {
        calls++;
        if (target == null) return false;
        target.append(name).append(' ');
        for (float value : values) target.append(Float.floatToIntBits(value)).append(',');
        return true;
    }
    private void end(Paint paint) { if (paint != null) paint.describe(target); target.append('\n'); }
    public int save() { calls++; if (target != null) target.append("save\n"); return depth++; }
    public int saveLayer(RectF bounds, Paint paint) { return saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, paint); }
    public int saveLayer(float left, float top, float right, float bottom, Paint paint) {
        layers++;
        calls++;
        if (target != null) { begin("layer", left, top, right, bottom); end(paint); }
        return depth++;
    }
    public void restoreToCount(int count) { calls++; depth = count; if (target != null) target.append("restore ").append(count).append('\n'); }
    public void translate(float x, float y) { calls++; if (target != null) { begin("translate", x, y); end(null); } }
    public void scale(float x, float y) { calls++; if (target != null) { begin("scale", x, y); end(null); } }
    public void scale(float x, float y, float px, float py) { calls++; if (target != null) { begin("scale", x, y, px, py); end(null); } }
    public void rotate(float degrees) { calls++; if (target != null) { begin("rotate", degrees); end(null); } }
    public void rotate(float degrees, float px, float py) { calls++; if (target != null) { begin("rotate", degrees, px, py); end(null); } }
    public boolean clipRect(float left, float top, float right, float bottom) { calls++; if (target != null) { begin("clip", left, top, right, bottom); end(null); } return true; }
    public void drawRect(float left, float top, float right, float bottom, Paint paint) { calls++; if (target != null) { begin("rect", left, top, right, bottom); end(paint); } }
    public void drawRoundRect(float left, float top, float right, float bottom, float rx, float ry, Paint paint) {
        calls++;
        if (target != null) { begin("round", left, top, right, bottom, rx, ry); end(paint); }
    }
    public void drawOval(RectF oval, Paint paint) { calls++; if (target != null) { begin("oval", oval.left, oval.top, oval.right, oval.bottom); end(paint); } }
    public void drawPath(Path path, Paint paint) { calls++; if (target != null) { target.append("path ").append(path); end(paint); } }
    public void drawText(String text, float x, float y, Paint paint) {
        calls++;
        textX = x;
        if (target != null) { target.append("text \"").append(text).append("\" "); begin("at", x, y); end(paint); }
    }
}
