package android.view;

public class Gravity {
    public static final int LEFT = 3, RIGHT = 5, TOP = 48, BOTTOM = 80, CENTER_HORIZONTAL = 1, CENTER_VERTICAL = 16, CENTER = 17;
    public static final int HORIZONTAL_GRAVITY_MASK = 7, RELATIVE_LAYOUT_DIRECTION = 0x00800000;
    public static final int START = RELATIVE_LAYOUT_DIRECTION | LEFT, END = RELATIVE_LAYOUT_DIRECTION | RIGHT;
    public static int getAbsoluteGravity(int gravity, int layoutDirection) {
        if ((gravity & RELATIVE_LAYOUT_DIRECTION) == 0) return gravity;
        int side = gravity & HORIZONTAL_GRAVITY_MASK, rest = gravity & ~(RELATIVE_LAYOUT_DIRECTION | HORIZONTAL_GRAVITY_MASK);
        if (layoutDirection == View.LAYOUT_DIRECTION_RTL && (side == LEFT || side == RIGHT)) side = LEFT + RIGHT - side;
        return rest | side;
    }
}
