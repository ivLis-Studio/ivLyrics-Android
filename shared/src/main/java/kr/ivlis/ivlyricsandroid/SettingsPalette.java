package kr.ivlis.ivlyricsandroid;

/**
 * Colour tokens of the settings screen: borderless neutral surfaces, told apart by lightness alone, and
 * one blue that only marks state and current values. Both themes are chosen manually; there is no
 * automatic mode.
 */
final class SettingsPalette {
    static final String THEME_DARK = "dark";
    static final String THEME_LIGHT = "light";

    final boolean dark;
    final int bg;
    final int surface;
    final int surface2;
    final int surface3;
    final int surface4;
    final int raise;
    final int line;
    final int line2;
    final int line3;
    final int text;
    final int text2;
    final int text3;
    final int text4;
    final int accent;
    final int accentText;
    final int accentSoft;
    final int accentLine;
    final int accentInk;
    final int ink;
    final int inkText;
    final int ok;
    final int okSoft;
    final int warn;
    final int warnSoft;
    final int danger;
    final int dangerSoft;
    final int info;
    final int infoSoft;
    final int switchOff;
    final int ripple;
    final int layerOriginal;
    final int layerPhonetic;
    final int layerTranslation;

    static final SettingsPalette DARK = new SettingsPalette(true,
            0xFF0E0E10, 0xFF1B1B1F, 0xFF28282D, 0xFF323238, 0xFF44444B, 0xFF4A4A52,
            0x14FFFFFF, 0x1FFFFFFF, 0x33FFFFFF,
            0xFFF2F2F4, 0xFFBCBCC4, 0xFF97979F, 0xFF6A6A72,
            0xFF3B82F6, 0xFF86B4FF, 0x2E3B82F6, 0x993B82F6, 0xFFFFFFFF,
            0xFFF2F2F4, 0xFF0E0E10,
            0xFF4CC38A, 0x1F4CC38A, 0xFFE0AE4A, 0x1FE0AE4A, 0xFFFF6B63, 0x1FFF6B63,
            0xFF86B4FF, 0x1F3B82F6, 0xFF3E3E45, 0x1FFFFFFF,
            0xFFD4D4D8, 0xFFE9A23B, 0xFF3FBF8A);

    static final SettingsPalette LIGHT = new SettingsPalette(false,
            0xFFF2F3F5, 0xFFFFFFFF, 0xFFF0F1F4, 0xFFE6E7EB, 0xFFD5D7DD, 0xFFFFFFFF,
            0x14000000, 0x1F000000, 0x33000000,
            0xFF17181B, 0xFF4B4D54, 0xFF65686F, 0xFF9A9DA5,
            0xFF1F6FEB, 0xFF1A5FD0, 0x1A1F6FEB, 0x801F6FEB, 0xFFFFFFFF,
            0xFF17181B, 0xFFFFFFFF,
            0xFF1A7F37, 0x171A7F37, 0xFF9A6700, 0x1A9A6700, 0xFFCF222E, 0x14CF222E,
            0xFF1A5FD0, 0x141F6FEB, 0xFFCDD0D6, 0x14000000,
            0xFF3F3F46, 0xFFC27612, 0xFF15845A);

    private SettingsPalette(
            boolean dark,
            int bg, int surface, int surface2, int surface3, int surface4, int raise,
            int line, int line2, int line3,
            int text, int text2, int text3, int text4,
            int accent, int accentText, int accentSoft, int accentLine, int accentInk,
            int ink, int inkText,
            int ok, int okSoft, int warn, int warnSoft, int danger, int dangerSoft,
            int info, int infoSoft, int switchOff, int ripple,
            int layerOriginal, int layerPhonetic, int layerTranslation
    ) {
        this.dark = dark;
        this.bg = bg;
        this.surface = surface;
        this.surface2 = surface2;
        this.surface3 = surface3;
        this.surface4 = surface4;
        this.raise = raise;
        this.line = line;
        this.line2 = line2;
        this.line3 = line3;
        this.text = text;
        this.text2 = text2;
        this.text3 = text3;
        this.text4 = text4;
        this.accent = accent;
        this.accentText = accentText;
        this.accentSoft = accentSoft;
        this.accentLine = accentLine;
        this.accentInk = accentInk;
        this.ink = ink;
        this.inkText = inkText;
        this.ok = ok;
        this.okSoft = okSoft;
        this.warn = warn;
        this.warnSoft = warnSoft;
        this.danger = danger;
        this.dangerSoft = dangerSoft;
        this.info = info;
        this.infoSoft = infoSoft;
        this.switchOff = switchOff;
        this.ripple = ripple;
        this.layerOriginal = layerOriginal;
        this.layerPhonetic = layerPhonetic;
        this.layerTranslation = layerTranslation;
    }

    static SettingsPalette forTheme(String theme) {
        return THEME_LIGHT.equals(theme) ? LIGHT : DARK;
    }

    String theme() {
        return dark ? THEME_DARK : THEME_LIGHT;
    }
}
