package org.futo.inputmethod.latin.settings;

import java.util.Locale;
import org.futo.inputmethod.latin.InputAttributes;

/**
 * The few settings the sliced InputLogic methods read. mAutoCorrectionEnabledPerTextFieldSettings repeats the
 * released line of SettingsValues.java; the journeys check that this line is still in the release (MIRRORED_LINE).
 */
public class SettingsValues {
    public static final String MIRRORED_LINE = "mAutoCorrectionEnabledPerTextFieldSettings = !mInputAttributes.mInputTypeNoAutoCorrect;";
    public final InputAttributes mInputAttributes;
    public final Locale mLocale;
    public final boolean mAutoCorrectionEnabledPerTextFieldSettings;
    public final boolean mBlockPotentiallyOffensive = true;
    public final int mAltSpacesMode = 1;
    public final SpacingAndPunctuations mSpacingAndPunctuations = new SpacingAndPunctuations();
    private final boolean mUsePersonalizedDicts;
    public SettingsValues(InputAttributes inputAttributes, Locale locale, boolean personalized) {
        mInputAttributes = inputAttributes;
        mLocale = locale;
        mUsePersonalizedDicts = personalized;
        mAutoCorrectionEnabledPerTextFieldSettings = !mInputAttributes.mInputTypeNoAutoCorrect;
    }
    public boolean isPersonalizationEnabled() { return mUsePersonalizedDicts; }
}
