package starshack.script.model;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

public class Bridge {
    private static final Object NULL_VALUE = new Object();
    private static final int MAX_ENTRIES = 1024;
    private static final int MAX_KEY_LENGTH = 256;
    private static final Map<String, Object> map = new ConcurrentHashMap<>();

    private static String validateKey(String key) {
        if (key == null || key.isEmpty() || key.length() > MAX_KEY_LENGTH) {
            throw new IllegalArgumentException("Bridge keys must contain 1 to 256 characters.");
        }
        return key;
    }

    private static void ensureCapacity(String key) {
        if (!map.containsKey(key) && map.size() >= MAX_ENTRIES) {
            throw new IllegalStateException("Bridge entry limit reached (1024).");
        }
    }

    public void add(String key, Object value) {
        key = validateKey(key);
        synchronized (map) {
            ensureCapacity(key);
            map.put(key, value == null ? NULL_VALUE : value);
        }
    }

    public void add(String key) {
        key = validateKey(key);
        synchronized (map) {
            ensureCapacity(key);
            map.put(key, NULL_VALUE);
        }
    }

    public void remove(String key) {
        synchronized (map) {
            map.remove(validateKey(key));
        }
    }

    public boolean has(String key) {
        return map.containsKey(validateKey(key));
    }

    public Object get(String key) {
        Object value = map.get(validateKey(key));
        return value == NULL_VALUE ? null : value;
    }

    public void clear() {
        synchronized (map) {
            map.clear();
        }
    }
}
