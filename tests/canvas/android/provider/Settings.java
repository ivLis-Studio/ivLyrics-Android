package android.provider;

public class Settings {
    public static class Global {
        public static final String ANIMATOR_DURATION_SCALE = "animator_duration_scale";
        public static float getFloat(android.content.ContentResolver resolver, String name, float fallback) {
            return android.animation.ValueAnimator.enabled ? 1f : 0f;
        }
    }
}
