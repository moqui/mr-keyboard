package org.futo.inputmethod.event;

import org.futo.inputmethod.latin.settings.SettingsValues;

public class InputTransaction {
    public final SettingsValues mSettingsValues;
    public boolean updateSuggestions;
    public InputTransaction(SettingsValues settings) { mSettingsValues = settings; }
    public void setRequiresUpdateSuggestions() { updateSuggestions = true; }
}
