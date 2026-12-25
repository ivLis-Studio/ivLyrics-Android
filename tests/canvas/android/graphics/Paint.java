package android.graphics;

/** Records state only. Text widths come from fixed per-code-point advances, so both versions measure alike. */
public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1, FILTER_BITMAP_FLAG = 2, DITHER_FLAG = 4, SUBPIXEL_TEXT_FLAG = 128;
    public enum Style { FILL, STROKE, FILL_AND_STROKE }
    public enum Cap { BUTT, ROUND, SQUARE }
    public enum Join { MITER, ROUND, BEVEL }
    public enum Align { LEFT, CENTER, RIGHT }
    public static class FontMetrics { public float top, ascent, descent, bottom, leading; }
    public static long measures;
    private int color = 0xFF000000;
    private float textSize = 12f, strokeWidth, shadowRadius, shadowX, shadowY;
    private int shadowColor;
    private Shader shader;
    private Xfermode xfermode;
    private Typeface typeface;
    private Style style = Style.FILL;
    private Cap cap = Cap.BUTT;
    private Join join = Join.MITER;
    private Align align = Align.LEFT;

    public Paint() { }
    public Paint(int flags) { }
    public void setColor(int value) { color = value; }
    public int getColor() { return color; }
    public void setAlpha(int value) { color = (color & 0x00FFFFFF) | (value << 24); }
    public int getAlpha() { return color >>> 24; }
    public void setTextSize(float value) { textSize = value; }
    public float getTextSize() { return textSize; }
    public Typeface setTypeface(Typeface value) { typeface = value; return value; }
    public Typeface getTypeface() { return typeface; }
    public Shader setShader(Shader value) { shader = value; return value; }
    public Shader getShader() { return shader; }
    public Xfermode setXfermode(Xfermode value) { xfermode = value; return value; }
    public void setStyle(Style value) { style = value; }
    public void setStrokeWidth(float value) { strokeWidth = value; }
    public void setStrokeCap(Cap value) { cap = value; }
    public void setStrokeJoin(Join value) { join = value; }
    public void setTextAlign(Align value) { align = value; }
    public void setSubpixelText(boolean value) { }
    public void setShadowLayer(float radius, float dx, float dy, int value) { shadowRadius = radius; shadowX = dx; shadowY = dy; shadowColor = value; }
    public void clearShadowLayer() { shadowRadius = shadowX = shadowY = 0f; shadowColor = 0; }

    public float measureText(String text) { return measureText(text, 0, text.length()); }
    public float measureText(String text, int start, int end) {
        measures++;
        float units = 0f;
        for (int offset = start; offset < end;) {
            int point = text.codePointAt(offset);
            units += point < 0x250 ? .5f + (point % 7) * .03f : point == 0x200D ? 0f : .92f + (point % 5) * .02f;
            offset += Character.charCount(point);
        }
        return units * textSize * (typeface == null ? 1f : typeface.widthFactor);
    }
    public FontMetrics getFontMetrics() { FontMetrics metrics = new FontMetrics(); getFontMetrics(metrics); return metrics; }
    public float getFontMetrics(FontMetrics metrics) {
        metrics.ascent = -textSize * .93f;
        metrics.descent = textSize * .24f;
        metrics.top = metrics.ascent;
        metrics.bottom = metrics.descent;
        return metrics.descent - metrics.ascent;
    }

    void describe(StringBuilder out) {
        out.append('{').append(Integer.toHexString(color)).append(' ').append(Float.floatToIntBits(textSize))
                .append(' ').append(typeface == null ? "-" : typeface.name)
                .append(' ').append(style.ordinal()).append(cap.ordinal()).append(join.ordinal()).append(align.ordinal())
                .append(' ').append(Float.floatToIntBits(strokeWidth));
        if (shadowColor != 0 || shadowRadius != 0f) {
            out.append(" shadow ").append(Float.floatToIntBits(shadowRadius)).append(',').append(Float.floatToIntBits(shadowX))
                    .append(',').append(Float.floatToIntBits(shadowY)).append(',').append(Integer.toHexString(shadowColor));
        }
        if (shader != null) shader.describe(out.append(' '));
        if (xfermode != null) out.append(" xfer ").append(xfermode);
        out.append('}');
    }
}
