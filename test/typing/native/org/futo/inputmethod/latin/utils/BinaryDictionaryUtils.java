package org.futo.inputmethod.latin.utils;

public class BinaryDictionaryUtils {
    public static native boolean createEmptyDictFileNative(String filePath, long dictVersion,
            String locale, String[] attributeKeyStringArray, String[] attributeValueStringArray);
    public static native float calcNormalizedScoreNative(int[] before, int[] after, int score);
    public static native int setCurrentTimeForTestNative(int currentTime);
}
