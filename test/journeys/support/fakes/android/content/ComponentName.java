package android.content;

public final class ComponentName {
    public final String className;
    public ComponentName(Context context, Class<?> type) { className = type.getName(); }
}
