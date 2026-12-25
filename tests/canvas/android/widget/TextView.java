package android.widget;

import android.content.Context;
import android.text.TextPaint;
import android.view.Gravity;
import android.view.View;

public class TextView extends View {
    private final TextPaint paint = new TextPaint();
    private CharSequence text = "";
    private int color = 0xFFFFFFFF, gravity = Gravity.TOP | Gravity.START;
    public TextView(Context context) { super(context); setText(""); }
    public TextView(Context context, android.util.AttributeSet attributes) { this(context); }
    public TextPaint getPaint() { return paint; }
    public CharSequence getText() { return text; }
    public void setText(CharSequence value) {
        int before = text.length();
        text = value;
        onTextChanged(value, 0, before, value.length());
        invalidate();
    }
    protected void onTextChanged(CharSequence value, int start, int before, int after) { }
    public void setTextColor(int value) { color = value; invalidate(); }
    public int getCurrentTextColor() { return color; }
    public void setGravity(int value) { gravity = value; invalidate(); }
    public int getGravity() { return gravity; }
    public void setSingleLine(boolean value) { }
    public void setEllipsize(android.text.TextUtils.TruncateAt value) { }
    public void setIncludeFontPadding(boolean value) { }
}
