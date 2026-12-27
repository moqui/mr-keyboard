package android.text;

public final class TextUtils {
    public static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; }
    public static boolean equals(CharSequence a, CharSequence b) { return a == null ? b == null : b != null && a.toString().equals(b.toString()); }
}
