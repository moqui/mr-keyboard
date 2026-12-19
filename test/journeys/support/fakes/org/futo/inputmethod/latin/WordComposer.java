package org.futo.inputmethod.latin;

public final class WordComposer {
    public boolean composing;
    public boolean isComposingWord() { return composing; }
    public boolean wasAutoCapitalized() { return false; }
    public boolean isMostlyCaps() { return false; }
    public void setComposingWord(int[] codePoints, Object coordinates) { composing = true; }
}
