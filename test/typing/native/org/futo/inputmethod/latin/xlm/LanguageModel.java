package org.futo.inputmethod.latin.xlm;

public class LanguageModel {
    public native long openNative(String sourceDir);
    public native void closeNative(long state);
    public native void getSuggestionsNative(
        long state, long proximityInfoHandle, String context, String partialWord,
        int inputMode, int[] inComposeX, int[] inComposeY, float thresholdSetting,
        String[] bannedWords, String[] outStrings, float[] outProbs);
    public native void rescoreSuggestionsNative(
        long state, String context, String[] inWords, int[] inScores, int[] outScores);
}
