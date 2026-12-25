package android.graphics;

/** Scale and translation are all these views use. */
public class Matrix {
    private float scaleX = 1f, scaleY = 1f, translateX, translateY;
    public void reset() { scaleX = scaleY = 1f; translateX = translateY = 0f; }
    public void set(Matrix value) {
        if (value == null) reset();
        else { scaleX = value.scaleX; scaleY = value.scaleY; translateX = value.translateX; translateY = value.translateY; }
    }
    public void setScale(float x, float y) { reset(); scaleX = x; scaleY = y; }
    public void setTranslate(float x, float y) { reset(); translateX = x; translateY = y; }
    public boolean postTranslate(float x, float y) { translateX += x; translateY += y; return true; }
    void describe(StringBuilder out) {
        if (scaleX != 1f || scaleY != 1f || translateX != 0f || translateY != 0f) {
            out.append(" matrix ").append(Shader.bits(scaleX, scaleY, translateX, translateY));
        }
    }
}
