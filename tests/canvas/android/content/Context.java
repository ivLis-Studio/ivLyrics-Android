package android.content;

public class Context {
    public static final String ACCESSIBILITY_SERVICE = "accessibility";
    public final android.content.res.Resources resources = new android.content.res.Resources();
    private final android.content.pm.ApplicationInfo info = new android.content.pm.ApplicationInfo();
    public android.content.res.Resources getResources() { return resources; }
    public android.content.res.AssetManager getAssets() { return null; }
    public Object getSystemService(String name) { return null; }
    public String getPackageName() { return "fixture"; }
    public android.content.pm.ApplicationInfo getApplicationInfo() { return info; }
    public ContentResolver getContentResolver() { return null; }
}
