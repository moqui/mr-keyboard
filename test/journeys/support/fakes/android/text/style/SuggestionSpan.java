package android.text.style;

public class SuggestionSpan {
    private final String[] suggestions;
    public SuggestionSpan(android.content.Context c, java.util.Locale l, String[] s, int flags, Class<?> target) { suggestions = s; }
    public String[] getSuggestions() { return suggestions; }
}
