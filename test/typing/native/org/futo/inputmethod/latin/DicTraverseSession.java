package org.futo.inputmethod.latin;

public class DicTraverseSession {
    public static native long setDicTraverseSessionNative(String locale, long dictSize);
    public static native void initDicTraverseSessionNative(long traverseSession, long dictionary,
            int[] previousWord, int previousWordLength);
    public static native void releaseDicTraverseSessionNative(long traverseSession);
}
