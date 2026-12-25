package android.graphics;

public class Path {
    private final StringBuilder operations = new StringBuilder();
    public void reset() { operations.setLength(0); }
    public void moveTo(float x, float y) { operations.append("M").append(Shader.bits(x, y)); }
    public void lineTo(float x, float y) { operations.append("L").append(Shader.bits(x, y)); }
    public void cubicTo(float x1, float y1, float x2, float y2, float x3, float y3) { operations.append("C").append(Shader.bits(x1, y1, x2, y2, x3, y3)); }
    public void close() { operations.append("Z"); }
    @Override public String toString() { return operations.toString(); }
}
