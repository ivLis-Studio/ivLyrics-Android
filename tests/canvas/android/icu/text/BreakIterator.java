package android.icu.text;

import java.util.Locale;

/** The JDK's boundaries stand in for ICU's; both versions of a view see the same ones. */
public class BreakIterator {
    public static final int DONE = java.text.BreakIterator.DONE;
    private final java.text.BreakIterator iterator;
    private BreakIterator(java.text.BreakIterator iterator) { this.iterator = iterator; }
    public static BreakIterator getCharacterInstance(Locale locale) { return new BreakIterator(java.text.BreakIterator.getCharacterInstance(locale)); }
    public static BreakIterator getWordInstance(Locale locale) { return new BreakIterator(java.text.BreakIterator.getWordInstance(locale)); }
    public void setText(String text) { iterator.setText(text); }
    public int first() { return iterator.first(); }
    public int next() { return iterator.next(); }
}
