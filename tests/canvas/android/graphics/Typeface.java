package android.graphics;

public class Typeface {
    public static final int NORMAL = 0, BOLD = 1;
    public static final Typeface DEFAULT = new Typeface("default", 1f), SERIF = new Typeface("serif", 1.04f), MONOSPACE = new Typeface("mono", 1.1f);
    final String name;
    final float widthFactor;
    private Typeface(String name, float widthFactor) { this.name = name; this.widthFactor = widthFactor; }
    public static Typeface createFromAsset(android.content.res.AssetManager assets, String path) {
        return new Typeface(path, path.contains("Regular") ? 1f : path.contains("SemiBold") ? 1.03f : 1.06f);
    }
    public static Typeface create(String family, int style) { return new Typeface(family + style, 1f); }
    public static Typeface create(Typeface family, int style) { return family; }
    public static Typeface create(Typeface family, int weight, boolean italic) { return family; }
}
