package fake;

import android.content.SharedPreferences;
import java.util.*;

/** SharedPreferences backed by a map. The map stays when the keyboard restarts, as the file does on a phone. */
public final class FakePrefs implements SharedPreferences {
    public final Map<String, Object> values = new LinkedHashMap<>();
    public int writes;
    @Override public synchronized Map<String, ?> getAll() { return new LinkedHashMap<>(values); }
    @Override public synchronized boolean contains(String key) { return values.containsKey(key); }
    @Override public synchronized long getLong(String key, long fallback) { Object v = values.get(key); return v instanceof Long ? (Long) v : fallback; }
    @Override public Editor edit() {
        return new Editor() {
            final Map<String, Object> put = new LinkedHashMap<>();
            final Set<String> removed = new HashSet<>();
            boolean clear;
            @Override public Editor putLong(String key, long value) { put.put(key, value); return this; }
            @Override public Editor remove(String key) { removed.add(key); return this; }
            @Override public Editor clear() { clear = true; return this; }
            @Override public void apply() {
                synchronized (FakePrefs.this) {
                    writes++;
                    if (clear) values.clear();
                    for (String key : removed) values.remove(key);
                    values.putAll(put);
                }
            }
        };
    }
}
