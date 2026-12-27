package org.futo.inputmethod.latin;

/** The fields of the released LastComposedWord that revertCommit reads. */
public final class LastComposedWord {
    public static final LastComposedWord NOT_A_COMPOSED_WORD = new LastComposedWord("", "", "");
    public final String mTypedWord;
    public final CharSequence mCommittedWord;
    public String mSeparatorString;
    private boolean mActive = true;
    public LastComposedWord(String typed, CharSequence committed, String separator) {
        mTypedWord = typed; mCommittedWord = committed; mSeparatorString = separator;
    }
    public void deactivate() { mActive = false; }
    public boolean canRevertCommit() { return mActive && mCommittedWord.length() > 0 && !mTypedWord.equals(mCommittedWord.toString()); }
}
