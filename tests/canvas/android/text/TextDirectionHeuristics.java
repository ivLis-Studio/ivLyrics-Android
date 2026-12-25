package android.text;

public class TextDirectionHeuristics {
    public static final TextDirectionHeuristic FIRSTSTRONG_LTR = new TextDirectionHeuristic() {
        @Override public boolean isRtl(char[] array, int start, int count) { return isRtl(new String(array), start, count); }
        @Override public boolean isRtl(CharSequence text, int start, int count) {
            for (int index = start; index < start + count; index++) {
                byte direction = Character.getDirectionality(text.charAt(index));
                if (direction == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return false;
                if (direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT
                        || direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return true;
            }
            return false;
        }
    };
}
