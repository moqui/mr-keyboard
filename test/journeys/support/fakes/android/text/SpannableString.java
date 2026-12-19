package android.text;

public class SpannableString implements CharSequence {
    private final String text;
    public SpannableString(CharSequence text) { this.text = text.toString(); }
    public <T> T[] getSpans(int start, int end, Class<T> type) { @SuppressWarnings("unchecked") T[] none = (T[]) java.lang.reflect.Array.newInstance(type, 0); return none; }
    public int getSpanFlags(Object span) { return 0; }
    public void setSpan(Object span, int start, int end, int flags) {}
    @Override public int length() { return text.length(); }
    @Override public char charAt(int i) { return text.charAt(i); }
    @Override public CharSequence subSequence(int s, int e) { return text.subSequence(s, e); }
    @Override public String toString() { return text; }
}
