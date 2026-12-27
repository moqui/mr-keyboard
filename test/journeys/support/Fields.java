package journeys;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import fake.Device;
import java.io.File;
import java.nio.file.Files;
import java.util.Locale;
import org.futo.inputmethod.event.InputTransaction;
import org.futo.inputmethod.latin.InputAttributes;
import org.futo.inputmethod.latin.settings.SettingsValues;

/** Test editor fields, read by the released InputAttributes. */
public final class Fields {
    public static final int TEXT = InputType.TYPE_CLASS_TEXT;
    public static final int PASSWORD = TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
    public static final int VISIBLE_PASSWORD = TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
    public static final int WEB_PASSWORD = TEXT | InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
    public static final int PIN = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD;
    public static final int EMAIL = TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
    public static final int WEB_EMAIL = TEXT | InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS;
    public static final int URL = TEXT | InputType.TYPE_TEXT_VARIATION_URI;

    public static EditorInfo editor(int inputType, int imeOptions, String packageName, String privateOptions) {
        EditorInfo e = new EditorInfo();
        e.inputType = inputType;
        e.imeOptions = imeOptions;
        e.packageName = packageName;
        e.privateImeOptions = privateOptions;
        return e;
    }

    public static InputAttributes field(int inputType) { return field(inputType, 0); }

    public static InputAttributes field(int inputType, int imeOptions) {
        return new InputAttributes(editor(inputType, imeOptions, "org.example.editor", null), false, "org.futo.inputmethod.latin");
    }

    /** A code editor field, as InputAttributes knows it by package. */
    public static InputAttributes codeField() {
        return new InputAttributes(editor(0, 0, "com.termux", null), false, "org.futo.inputmethod.latin");
    }

    public static SettingsValues settings(InputAttributes field) { return new SettingsValues(field, Locale.US, true); }

    public static InputTransaction transaction(SettingsValues s) { return new InputTransaction(s); }

    public static Device phone() throws Exception {
        File root = Files.createTempDirectory("journey-phone").toFile();
        return new Device(root);
    }

    /** Fails when the release no longer has the SettingsValues line that the fake repeats. */
    public static void releasedSettingsLine() throws Exception {
        String src = System.getProperty("journey.src");
        String text = new String(Files.readAllBytes(new File(src,
                "java/src/org/futo/inputmethod/latin/settings/SettingsValues.java").toPath()), "UTF-8");
        Journey.check(text.contains(SettingsValues.MIRRORED_LINE), "SettingsValues.java no longer has: " + SettingsValues.MIRRORED_LINE);
    }
}
