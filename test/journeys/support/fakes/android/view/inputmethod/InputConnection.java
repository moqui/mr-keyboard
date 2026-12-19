package android.view.inputmethod;

public interface InputConnection {
    CharSequence getTextBeforeCursor(int n, int flags);
}
