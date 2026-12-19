package android.content;

import java.util.Map;

public interface SharedPreferences {
    Map<String, ?> getAll();
    boolean contains(String key);
    long getLong(String key, long fallback);
    Editor edit();
    interface Editor {
        Editor putLong(String key, long value);
        Editor remove(String key);
        Editor clear();
        void apply();
    }
}
