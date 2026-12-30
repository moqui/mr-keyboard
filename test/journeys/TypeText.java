package journeys;

import static journeys.Fields.*;
import static journeys.Journey.*;

import android.content.Context;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import java.util.Collections;
import org.futo.inputmethod.latin.InputAttributes;
import org.futo.inputmethod.latin.inputlogic.InputLogicSlice;
import org.futo.inputmethod.latin.uix.utils.FieldInput;

/** Story TypeText: field types read by the released InputAttributes, FieldInput and the InputLogic learning gate. */
public final class TypeText {
    public static final Step[] STEPS = {
        new Step("ctt6n Number fields: minus only when signed, the decimal key only when decimal", "ctt6n"),
        new Step("ctt6e Email fields add no automatic space, URL fields do, and neither autocorrects", "ctt6e"),
        new Step("ctt7p Password and PIN fields show no suggestions and learn no word", "ctt7pNoLearning"),
        new Step("ctt7p The microphone does nothing in password and PIN fields", "ctt7pNoVoice"),
        new Step("ctt7n A field with IME_FLAG_NO_PERSONALIZED_LEARNING learns nothing after ten entries", "ctt7n"),
    };

    static final int[] SECRET = {PASSWORD, VISIBLE_PASSWORD, WEB_PASSWORD, PIN};

    static void ctt6n() {
        int integer = InputType.TYPE_CLASS_NUMBER;
        int signed = integer | InputType.TYPE_NUMBER_FLAG_SIGNED;
        int decimal = integer | InputType.TYPE_NUMBER_FLAG_DECIMAL;
        check(!FieldInput.INSTANCE.signed(integer) && !FieldInput.INSTANCE.decimal(integer), "integer field: no minus, no decimal");
        check(FieldInput.INSTANCE.signed(signed) && !FieldInput.INSTANCE.decimal(signed), "signed field: minus only");
        check(!FieldInput.INSTANCE.signed(decimal) && FieldInput.INSTANCE.decimal(decimal), "decimal field: decimal only");
        check(!FieldInput.INSTANCE.signed(PIN | InputType.TYPE_NUMBER_FLAG_SIGNED), "a PIN gets no minus key");
    }

    static void ctt6e() {
        for (int type : new int[] {EMAIL, WEB_EMAIL, URL}) {
            InputAttributes f = field(type);
            check(f.mShouldInsertSpacesAutomatically == (type == URL), "automatic space only in URL: 0x" + Integer.toHexString(type));
            check(f.mInputTypeNoAutoCorrect, "no autocorrection in 0x" + Integer.toHexString(type));
        }
        check(field(TEXT).mShouldInsertSpacesAutomatically && !field(TEXT).mInputTypeNoAutoCorrect, "a text field still has both");
    }

    static void ctt7pNoLearning() throws Exception {
        releasedSettingsLine();
        InputLogicSlice k = new InputLogicSlice(new Context(phone()));
        for (int type : SECRET) {
            InputAttributes f = field(type);
            check(!f.mShouldShowSuggestions, "no suggestions in 0x" + Integer.toHexString(type));
            check(f.mNoLearning, "no learning in 0x" + Integer.toHexString(type));
            k.commitWord(settings(f), "hunter2");
        }
        same(Collections.emptyList(), k.learned, "learned words");
    }

    static void ctt7pNoVoice() {
        for (int type : SECRET) check(!FieldInput.INSTANCE.allowsVoice(type), "no dictation in 0x" + Integer.toHexString(type));
        check(FieldInput.INSTANCE.allowsVoice(TEXT), "a text field allows dictation");
    }

    static void ctt7n() throws Exception {
        releasedSettingsLine();
        InputLogicSlice k = new InputLogicSlice(new Context(phone()));
        InputAttributes f = field(TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        check(f.mNoLearning, "the flag turns learning off");
        for (int i = 0; i < 10; i++) k.commitWord(settings(f), "quixotical");
        same(Collections.emptyList(), k.learned, "learned words");
    }
}
