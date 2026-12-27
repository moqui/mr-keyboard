package journeys;

import static journeys.Fields.*;
import static journeys.Journey.*;

import android.text.InputType;
import org.futo.inputmethod.latin.InputAttributes;
import org.futo.inputmethod.latin.uix.utils.FieldInput;

/** Story Dictate: which fields accept dictation and how the released FieldInput formats it. */
public final class Dictate {
    public static final Step[] STEPS = {
        new Step("cdv1p Password, PIN and no-microphone fields open no voice window", "cdv1p"),
        new Step("cdv4i hello in a number field is refused; address, number, time and phone speech is formatted", "cdv4i"),
    };

    static void cdv1p() {
        for (int type : new int[] {PASSWORD, VISIBLE_PASSWORD, WEB_PASSWORD, PIN})
            check(!FieldInput.INSTANCE.allowsVoice(type), "no dictation in 0x" + Integer.toHexString(type));
        InputAttributes noMic = new InputAttributes(editor(TEXT, 0, "org.example.editor",
                "org.futo.inputmethod.latin.noMicrophoneKey"), false, "org.futo.inputmethod.latin");
        check(noMic.hasNoMicrophoneKeyOption(), "noMicrophoneKey hides the microphone");
        check(!field(TEXT).hasNoMicrophoneKeyOption(), "a plain field keeps it");
    }

    static void cdv4i() {
        int number = InputType.TYPE_CLASS_NUMBER;
        same("", FieldInput.INSTANCE.format(number, "hello"), "hello in a number field");
        same("alex@example.com", FieldInput.INSTANCE.format(EMAIL, "alex at example dot com"), "email");
        same("-1.5", FieldInput.INSTANCE.format(number | InputType.TYPE_NUMBER_FLAG_SIGNED | InputType.TYPE_NUMBER_FLAG_DECIMAL,
                "minus one point five"), "signed decimal");
        same("12:45", FieldInput.INSTANCE.format(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_TIME,
                "twelve colon forty five"), "time");
        same("5511", FieldInput.INSTANCE.format(InputType.TYPE_CLASS_PHONE, "five five double one"), "phone");
    }
}
