package journeys;

import static journeys.Fields.*;
import static journeys.Journey.*;

import android.content.Context;
import fake.Device;
import java.util.Collections;
import java.util.Locale;
import org.futo.inputmethod.event.InputTransaction;
import org.futo.inputmethod.latin.LastComposedWord;
import org.futo.inputmethod.latin.inputlogic.InputLogicSlice;
import org.futo.inputmethod.latin.settings.SettingsValues;
import org.moqui.mobile.IssueReport;

/**
 * Story CorrectText: the released InputLogic undo, rejected-pair and learning methods (sliced from InputLogic.java
 * and RichInputConnection.java) run against a test editor. The suggestion engine is not in these steps.
 */
public final class CorrectText {
    public static final Step[] STEPS = {
        new Step("cct2w An exact swear word stays as typed; a typo of it can still be corrected", "cct2w"),
        new Step("cct3u Backspace right after teh → the puts back teh with the cursor after it", "cct3u"),
        new Step("cct3c After the editor rewrote the text before the cursor, Backspace deletes nothing and undo ends", "cct3cRewrite"),
        new Step("cct3c With a selection, Backspace after a correction deletes nothing", "cct3cSelection"),
        new Step("cct4r After undo of teh → the and a keyboard restart, the is not applied automatically for teh", "cct4rRemembered"),
        new Step("cct4r The undone pair blocks only itself: teh → ten and other words still autocorrect", "cct4rOnlyThatPair"),
        new Step("cct4l An undone pair is not remembered with personalization off, in an email field, or before unlock", "cct4l"),
        new Step("cct4f After 501 rejected pairs the first pair autocorrects again and the newest 500 stay blocked", "cct4f"),
        new Step("cct5l A word is learned in a text field; password, code, URL and email fields teach nothing", "cct5l"),
    };

    static InputLogicSlice keyboard(Device phone) { return new InputLogicSlice(new Context(phone)); }

    /** "I said teh" was autocorrected to "I said the " and nothing was typed after it. */
    static InputLogicSlice corrected(Device phone) {
        InputLogicSlice k = keyboard(phone);
        k.mConnection.text.append("I said the ");
        k.mLastComposedWord = new LastComposedWord("teh", "the", " ");
        return k;
    }

    static void cct2w() throws Exception {
        InputLogicSlice k = keyboard(phone());
        SettingsValues s = settings(field(TEXT));
        check(k.keepsTypedWord(s, "fuck", "duck"), "an exact swear word stays");
        check(!k.keepsTypedWord(s, "fuckign", "fucking"), "a typo of it can be corrected");
    }

    static void cct3u() throws Exception {
        Device phone = phone();
        InputLogicSlice k = corrected(phone);
        k.backspaceUndo(transaction(settings(field(TEXT))));
        same("I said teh", k.mConnection.text.toString(), "editor text");
        same(k.mConnection.text.length(), k.mConnection.cursor(), "cursor after teh");
    }

    static void cct3cRewrite() throws Exception {
        InputLogicSlice k = corrected(phone());
        k.mConnection.text.replace(0, k.mConnection.text.length(), "I said The ");
        LastComposedWord undo = k.mLastComposedWord;
        k.backspaceUndo(transaction(settings(field(TEXT))));
        same("I said The ", k.mConnection.text.toString(), "editor text");
        check(!undo.canRevertCommit(), "the next Backspace is a normal one");
        same(Collections.singletonList("S03"), IssueReport.traces, "diagnostic");
    }

    static void cct3cSelection() throws Exception {
        InputLogicSlice k = corrected(phone());
        k.mConnection.selectionStart = 2;
        k.mConnection.selectionEnd = k.mConnection.text.length();
        k.backspaceUndo(transaction(settings(field(TEXT))));
        same("I said the ", k.mConnection.text.toString(), "editor text");
        check(!k.mLastComposedWord.canRevertCommit(), "undo is over");
    }

    static void cct4rRemembered() throws Exception {
        Device phone = phone();
        SettingsValues s = settings(field(TEXT));
        corrected(phone).backspaceUndo(transaction(s));
        InputLogicSlice restarted = keyboard(phone);
        check(restarted.keepsTypedWord(s, "teh", "the"), "teh → the is not applied again");
    }

    static void cct4rOnlyThatPair() throws Exception {
        Device phone = phone();
        SettingsValues s = settings(field(TEXT));
        corrected(phone).backspaceUndo(transaction(s));
        InputLogicSlice k = keyboard(phone);
        check(!k.keepsTypedWord(s, "teh", "ten"), "teh → ten can autocorrect");
        check(!k.keepsTypedWord(s, "hte", "the"), "hte → the can autocorrect");
        check(!k.keepsTypedWord(new SettingsValues(field(TEXT), Locale.FRANCE, true), "teh", "the"), "other languages are not blocked");
    }

    static void cct4l() throws Exception {
        Device off = phone();
        corrected(off).backspaceUndo(transaction(new SettingsValues(field(TEXT), Locale.US, false)));
        Device email = phone();
        corrected(email).backspaceUndo(transaction(settings(field(EMAIL))));
        Device locked = phone();
        locked.unlocked = false;
        corrected(locked).backspaceUndo(transaction(settings(field(TEXT))));
        for (Device d : new Device[] {off, email, locked})
            same(Collections.emptyMap(), d.prefs("rejected_corrections").getAll(), "remembered pairs");
    }

    static void cct4f() throws Exception {
        Device phone = phone();
        InputLogicSlice k = keyboard(phone);
        SettingsValues s = settings(field(TEXT));
        for (int i = 0; i <= 500; i++) k.reject(s, "word" + i, "ward" + i);
        same(500, phone.prefs("rejected_corrections").getAll().size(), "remembered pairs");
        check(!k.keepsTypedWord(s, "word0", "ward0"), "the oldest pair autocorrects again");
        for (int i = 1; i <= 500; i++) check(k.keepsTypedWord(s, "word" + i, "ward" + i), "pair " + i + " stays blocked");
    }

    static void cct5l() throws Exception {
        releasedSettingsLine();
        InputLogicSlice k = keyboard(phone());
        for (int i = 0; i < 5; i++) k.commitWord(settings(field(TEXT)), "zorbly");
        same(5, k.learned.size(), "learned in a text field");
        k.learned.clear();
        for (org.futo.inputmethod.latin.InputAttributes f : new org.futo.inputmethod.latin.InputAttributes[] {
                field(PASSWORD), codeField(), field(URL), field(EMAIL), field(WEB_EMAIL)})
            k.commitWord(settings(f), "zorbly");
        same(Collections.emptyList(), k.learned, "learned in password, code, URL and email fields");
    }
}
