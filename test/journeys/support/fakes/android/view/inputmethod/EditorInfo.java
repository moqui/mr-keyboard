package android.view.inputmethod;

public class EditorInfo {
    public static final int IME_MASK_ACTION = 0xff;
    public static final int IME_ACTION_NONE = 1;
    public static final int IME_FLAG_NO_ENTER_ACTION = 0x40000000;
    public static final int IME_FLAG_NO_PERSONALIZED_LEARNING = 0x1000000;
    public int inputType, imeOptions, actionId;
    public CharSequence actionLabel;
    public String privateImeOptions, packageName;
}
