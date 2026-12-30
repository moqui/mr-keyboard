package org.futo.inputmethod.latin;

import org.futo.inputmethod.latin.utils.WordInputEventForPersonalization;
import java.util.ArrayList;

public class BinaryDictionary {
    public static native long openNative(String sourceDir, long dictOffset, long dictSize, boolean isUpdatable);
    public static native long createOnMemoryNative(long formatVersion, String locale, String[] k, String[] v);
    public static native void closeNative(long dict);
    public static native int getFormatVersionNative(long dict);
    public static native void getHeaderInfoNative(long dict, int[] outHeaderSize, int[] outFormatVersion,
            ArrayList<int[]> outAttributeKeys, ArrayList<int[]> outAttributeValues);
    public static native boolean flushNative(long dict, String filePath);
    public static native boolean needsToRunGCNative(long dict, boolean mindsBlockByGC);
    public static native boolean flushWithGCNative(long dict, String filePath);
    public static native void getSuggestionsNative(long dict, long proximityInfo,
            long traverseSession, int[] xCoordinates, int[] yCoordinates, int[] times,
            int[] pointerIds, int[] inputCodePoints, int inputSize, int[] suggestOptions,
            int[][] prevWordCodePointArrays, boolean[] isBeginningOfSentenceArray,
            int prevWordCount, int[] outputSuggestionCount, int[] outputCodePoints,
            int[] outputScores, int[] outputIndices, int[] outputTypes,
            int[] outputAutoCommitFirstWordConfidence,
            float[] inOutWeightOfLangModelVsSpatialModel);
    public static native void getNextValidCodePointsNative(long dict, long traverseSession,
            int[] inputCodePoints, int inputSize, int[] outValidCodePoints);
    public static native int getProbabilityNative(long dict, int[] word);
    public static native int getMaxProbabilityOfExactMatchesNative(long dict, int[] word);
    public static native int getNgramProbabilityNative(long dict, int[][] prevWordCodePointArrays,
            boolean[] isBeginningOfSentenceArray, int[] word);
    public static native void getWordPropertyNative(long dict, int[] word,
            boolean isBeginningOfSentence, int[] outCodePoints, boolean[] outFlags,
            int[] outProbabilityInfo, ArrayList<int[][]> outNgramPrevWordsArray,
            ArrayList<boolean[]> outNgramPrevWordIsBeginningOfSentenceArray,
            ArrayList<int[]> outNgramTargets, ArrayList<int[]> outNgramProbabilityInfo,
            ArrayList<int[]> outShortcutTargets, ArrayList<Integer> outShortcutProbabilities);
    public static native int getNextWordNative(long dict, int token, int[] outCodePoints,
            boolean[] outIsBeginningOfSentence);
    public static native boolean addUnigramEntryNative(long dict, int[] word, int probability,
            int[] shortcutTarget, int shortcutProbability, boolean isBeginningOfSentence,
            boolean isNotAWord, boolean isPossiblyOffensive, int timestamp);
    public static native boolean removeUnigramEntryNative(long dict, int[] word);
    public static native boolean addNgramEntryNative(long dict, int[][] prev, boolean[] bos, int[] word, int prob, int ts);
    public static native boolean removeNgramEntryNative(long dict, int[][] prev, boolean[] bos, int[] word);
    public static native boolean updateEntriesForWordWithNgramContextNative(long dict, int[][] prev, boolean[] bos, int[] word, boolean isValid, int count, int ts);
    public static native int updateEntriesForInputEventsNative(long dict, WordInputEventForPersonalization[] events, int start);
    public static native String getPropertyNative(long dict, String query);
    public static native boolean isCorruptedNative(long dict);
    public static native boolean migrateNative(long dict, String path, long ver);
    public static native long getITrieHandleNative(long dict, String letters, boolean allowBadWords);
}
