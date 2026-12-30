package org.futo.inputmethod.keyboard;

public class ProximityInfo {
    public static native long setProximityInfoNative(
        int displayWidth, int displayHeight, int gridWidth, int gridHeight,
        int mostCommonkeyWidth, int mostCommonkeyHeight, int[] proximityChars, int keyCount,
        int[] keyXCoordinates, int[] keyYCoordinates, int[] keyWidths,
        int[] keyHeights, int[] keyCharCodes, float[] sweetSpotCenterXs,
        float[] sweetSpotCenterYs, float[] sweetSpotRadii);
    public static native void releaseProximityInfoNative(long proximityInfo);
}
